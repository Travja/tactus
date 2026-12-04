package com.travja.tactus.audio

import kotlin.math.ceil
import kotlin.math.min

/**
 * Generates the metronome's audio, sample by sample.
 *
 * Timing is measured in output frames, never wall-clock time, so the click cannot drift:
 * each pulse lands on the exact frame where it is due. Pure Kotlin, no Android code,
 * so it can be unit-tested on the JVM.
 *
 * [render] is called from the audio thread. [bpm] and [pattern] may be set from any thread.
 * A tempo change takes effect at the next pulse. A pattern change takes effect at the next
 * pulse if only accents changed, otherwise at the start of the next beat, continuing from
 * the same beat of the new pattern, so the count never jumps mid-beat.
 */
class Sequencer(
    private val sampleRate: Int,
    private val sounds: SoundBank,
) {
    @Volatile var bpm: Double = 120.0
        set(value) {
            require(value > 0) { "bpm must be positive" }
            field = value
        }

    @Volatile var pattern: Pattern = Pattern.simple(4)

    /** Called on the audio thread for every pulse, including muted ones. Keep it cheap. */
    var onPulse: ((PulseEvent) -> Unit)? = null

    private var activePattern: Pattern = pattern
    private var pulseIndex = 0
    private var framePos = 0L          // absolute frame of the next sample render() writes
    private var nextPulseFrame = 0.0   // fractional, so rounding never accumulates

    private val voices = Array(MAX_VOICES) { Voice() }

    /** Start over from the first pulse of the measure at frame 0. */
    fun reset() {
        activePattern = pattern
        pulseIndex = 0
        framePos = 0
        nextPulseFrame = 0.0
        voices.forEach { it.data = null }
    }

    fun render(out: FloatArray, frames: Int) {
        var i = 0
        while (i < frames) {
            // Tolerate floating-point error from summing fractional frames.
            val pulseAt = ceil(nextPulseFrame - EPSILON).toLong()
            if (pulseAt <= framePos) {
                triggerPulse(framePos)
                continue
            }
            val end = min(frames.toLong(), i + (pulseAt - framePos)).toInt()
            mix(out, i, end)
            framePos += end - i
            i = end
        }
    }

    private fun triggerPulse(frame: Long) {
        val pending = pattern
        if (pending !== activePattern) switchPattern(pending)
        val pulse = activePattern.pulses[pulseIndex]
        sounds.forAccent(pulse.accent)?.let(::startVoice)
        onPulse?.invoke(PulseEvent(pulseIndex, pulse, frame))

        nextPulseFrame += pulse.duration * framesPerBeat()
        pulseIndex = (pulseIndex + 1) % activePattern.pulses.size
    }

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

    private fun framesPerBeat(): Double = sampleRate * 60.0 / bpm

    private fun startVoice(data: FloatArray) {
        // Reuse a free voice, or steal the one that has played longest.
        val voice = voices.firstOrNull { it.data == null } ?: voices.maxBy { it.pos }
        voice.data = data
        voice.pos = 0
    }

    private fun mix(out: FloatArray, from: Int, to: Int) {
        out.fill(0f, from, to)
        for (v in voices) {
            val data = v.data ?: continue
            val n = min(to - from, data.size - v.pos)
            for (k in 0 until n) out[from + k] += data[v.pos + k]
            v.pos += n
            if (v.pos >= data.size) v.data = null
        }
    }

    private class Voice {
        var data: FloatArray? = null
        var pos = 0
    }

    private companion object {
        const val MAX_VOICES = 8
        const val EPSILON = 1e-6
    }
}
