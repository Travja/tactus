package com.travja.tactus.audio

import com.travja.tactus.sound.SoundSet
import kotlin.math.ceil
import kotlin.math.min

/**
 * Generates the metronome's audio, sample by sample.
 *
 * Timing is measured in output frames, never wall-clock time, so the click cannot drift:
 * each pulse lands on the exact frame where it is due. Pure Kotlin, no Android code,
 * so it can be unit-tested on the JVM.
 *
 * [render] is called from the audio thread. [bpm], [pattern] and [sounds] may be set from
 * any thread. A tempo change takes effect at the next pulse. A pattern change takes effect
 * at the next pulse if only accents changed, otherwise at the start of the next beat,
 * continuing from the same beat of the new pattern, so the count never jumps mid-beat.
 *
 * With a [practice] program (read at [reset]), the sequencer plays a count-in, then the
 * phrase, repeating and stepping the tempo up toward the goal, and [bpm] is ignored.
 *
 * With [silence], some measures play silently: their pulses are still counted and reported
 * (flagged silent and muted) but make no sound. The trainer starts counting, beginning
 * with audible measures, when it is turned on and after every practice count-in.
 *
 * Pulses are decided [lookaheadFrames] before they play (and reported to [onPulse] then),
 * so things that react slowly, like the camera flash, can be started early. Changes to
 * tempo or pattern therefore apply up to that much later.
 */
class Sequencer(
    private val sampleRate: Int,
    sounds: SoundSet,
    private val lookaheadFrames: Int = 0,
) {
    @Volatile var bpm: Double = 120.0
        set(value) {
            require(value > 0) { "bpm must be positive" }
            field = value
        }

    @Volatile var pattern: Pattern = Pattern.simple(4)

    /** Sounds for each accent level. Swap in a new set from any thread. */
    @Volatile var sounds: SoundSet = sounds

    /** A one-off sound to play as soon as possible (e.g. previewing a sound while running). */
    @Volatile var pendingPreview: SoundSet.Voice? = null

    /** Practice program to run from the next [reset], or null for normal looping. */
    @Volatile var practice: PracticeProgram? = null

    /** Silent-measure trainer, or null. Changes apply from the next measure. */
    @Volatile var silence: SilenceProgram? = null

    /** Called on the audio thread for every pulse, including muted ones. Keep it cheap. */
    var onPulse: ((PulseEvent) -> Unit)? = null

    private var activePattern: Pattern = pattern
    private var pulseIndex = 0
    private var framePos = 0L          // absolute frame of the next sample render() writes
    private var nextPulseFrame = 0.0   // fractional, so rounding never accumulates

    // Practice state
    private var program: PracticeProgram? = null
    private var practiceBpm = 0.0
    private var run = 0                // 0-based run at the current tempo
    private var measure = 0            // 0-based measure of the phrase
    private var countsLeft = 0         // count-in clicks still to play before the phrase
    private var goalReached = false

    // Silent-measure state
    private var appliedSilence: SilenceProgram? = null
    private var silenceMeasure = 0     // measures since the trainer (re)started
    private var measureSilent = false

    private val voices = Array(MAX_VOICES) { Voice() }

    // Decided-but-not-yet-played sounds, in frame order (ring buffer, no allocation).
    private val queuedFrames = LongArray(QUEUE_SIZE)
    private val queuedVoices = arrayOfNulls<SoundSet.Voice>(QUEUE_SIZE)
    private var queueHead = 0
    private var queueSize = 0

    /** Start over from the first pulse of the measure (or the first count-in) at frame 0. */
    fun reset() {
        activePattern = pattern
        pulseIndex = 0
        framePos = 0
        nextPulseFrame = 0.0
        voices.forEach { it.data = null }
        pendingPreview = null
        queueHead = 0
        queueSize = 0
        queuedVoices.fill(null)

        appliedSilence = silence
        silenceMeasure = 0
        measureSilent = false

        program = practice
        program?.let {
            practiceBpm = it.startBpm
            run = 0
            measure = 0
            countsLeft = it.countInBeats
            goalReached = false
        }
    }

    fun render(out: FloatArray, frames: Int) {
        pendingPreview?.let {
            pendingPreview = null
            startVoice(it)
        }
        // Decide every pulse due before the end of this block plus the lookahead.
        val horizon = framePos + frames + lookaheadFrames
        while (true) {
            // Tolerate floating-point error from summing fractional frames.
            val pulseAt = ceil(nextPulseFrame - EPSILON).toLong()
            if (pulseAt >= horizon || queueSize == QUEUE_SIZE) break
            triggerPulse(pulseAt)
        }
        // Render, starting each decided sound on its exact frame.
        var i = 0
        while (i < frames) {
            val next = if (queueSize > 0) queuedFrames[queueHead] else Long.MAX_VALUE
            if (next <= framePos) {
                queuedVoices[queueHead]?.let(::startVoice)
                queuedVoices[queueHead] = null
                queueHead = (queueHead + 1) % QUEUE_SIZE
                queueSize--
                continue
            }
            val end = min(frames.toLong(), i + (next - framePos)).toInt()
            mix(out, i, end)
            framePos += end - i
            i = end
        }
    }

    private fun enqueue(frame: Long, voice: SoundSet.Voice?) {
        if (voice == null) return
        val idx = (queueHead + queueSize) % QUEUE_SIZE
        queuedFrames[idx] = frame
        queuedVoices[idx] = voice
        queueSize++
    }

    private fun currentBpm(): Double = if (program != null) practiceBpm else bpm

    private fun framesPerBeat(): Double = sampleRate * 60.0 / currentBpm()

    private fun triggerPulse(frame: Long) {
        val prog = program
        if (prog != null && countsLeft > 0) {
            triggerCountIn(prog, frame)
            return
        }

        val pending = pattern
        if (pending !== activePattern) switchPattern(pending)
        if (pulseIndex == 0) startMeasure()
        val pulse = activePattern.pulses[pulseIndex]
        val silent = measureSilent && silence != null // turning the trainer off unmutes at once
        if (!silent) enqueue(frame, sounds.forAccent(pulse.accent))
        val reported = if (silent) pulse.copy(accent = Accent.MUTE) else pulse
        onPulse?.invoke(PulseEvent(pulseIndex, reported, frame, currentBpm(), prog?.let { position(countIn = 0) }, silent))

        nextPulseFrame += pulse.duration * framesPerBeat()
        pulseIndex = (pulseIndex + 1) % activePattern.pulses.size
        if (prog != null && pulseIndex == 0) endOfMeasure(prog)
    }

    private fun startMeasure() {
        val sp = silence
        if (sp != appliedSilence) {
            appliedSilence = sp
            silenceMeasure = 0
        }
        measureSilent = sp?.isSilent(silenceMeasure) == true
        silenceMeasure++
    }

    private fun triggerCountIn(prog: PracticeProgram, frame: Long) {
        val count = prog.countInBeats - countsLeft + 1
        enqueue(frame, sounds.countIn)
        val pulse = Pulse(1.0, Accent.NORMAL, isBeatStart = true, isMeasureStart = count == 1, isCountIn = true)
        onPulse?.invoke(PulseEvent(-1, pulse, frame, practiceBpm, position(countIn = count)))
        nextPulseFrame += framesPerBeat() // a count is one tempo beat
        countsLeft--
        if (countsLeft == 0) {
            activePattern = pattern
            pulseIndex = 0
            silenceMeasure = 0 // every run starts with audible measures
        }
    }

    private fun endOfMeasure(prog: PracticeProgram) {
        if (++measure < prog.phraseMeasures) return
        measure = 0
        if (++run >= prog.runsPerTempo) {
            run = 0
            if (practiceBpm >= prog.goalBpm) goalReached = true
            else practiceBpm = min(prog.goalBpm, practiceBpm + prog.stepBpm)
        }
        countsLeft = prog.countInBeats
    }

    private fun position(countIn: Int) = PracticePosition(
        bpm = practiceBpm,
        run = run + 1,
        measure = if (countIn > 0) 0 else measure + 1,
        countIn = countIn,
        goalReached = goalReached,
    )

    private fun switchPattern(next: Pattern) {
        val old = activePattern
        if (sameStructure(old, next)) {
            activePattern = next
            return
        }
        val upcoming = old.pulses[pulseIndex]
        if (!upcoming.isBeatStart) return // finish the current beat first
        activePattern = next
        val beat = upcoming.beatIndex
        val idx = next.pulses.indexOfFirst { it.isBeatStart && it.beatIndex == beat }
        pulseIndex = if (idx >= 0) idx else 0
    }

    private fun sameStructure(a: Pattern, b: Pattern): Boolean {
        if (a.pulses.size != b.pulses.size) return false
        for (i in a.pulses.indices) {
            val p = a.pulses[i]
            val q = b.pulses[i]
            if (p.duration != q.duration || p.beatIndex != q.beatIndex || p.isBeatStart != q.isBeatStart) {
                return false
            }
        }
        return true
    }

    private fun startVoice(sound: SoundSet.Voice) {
        // Reuse a free voice, or steal the one that has played longest.
        val voice = voices.firstOrNull { it.data == null } ?: voices.maxBy { it.pos }
        voice.data = sound.data
        voice.gain = sound.gain
        voice.pos = 0
    }

    private fun mix(out: FloatArray, from: Int, to: Int) {
        out.fill(0f, from, to)
        for (v in voices) {
            val data = v.data ?: continue
            val n = min(to - from, data.size - v.pos)
            val g = v.gain
            for (k in 0 until n) out[from + k] += data[v.pos + k] * g
            v.pos += n
            if (v.pos >= data.size) v.data = null
        }
        // Overlapping sounds can sum past full scale; clip rather than wrap.
        for (k in from until to) out[k] = out[k].coerceIn(-1f, 1f)
    }

    private class Voice {
        var data: FloatArray? = null
        var gain = 1f
        var pos = 0
    }

    private companion object {
        const val MAX_VOICES = 8
        const val EPSILON = 1e-6
        const val QUEUE_SIZE = 256
    }
}
