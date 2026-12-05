package com.travja.tactus.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTimestamp
import android.media.AudioTrack
import android.os.Process
import com.travja.tactus.sound.SampleCache
import com.travja.tactus.sound.SoundLayer
import com.travja.tactus.sound.SoundSet
import com.travja.tactus.sound.SoundSettings

/**
 * Plays the [Sequencer]'s output through a low-latency [AudioTrack] on a dedicated
 * high-priority thread, and keeps a short history of scheduled pulses so the UI
 * (and later the screen and camera flash) can tell which pulse is audible right now.
 */
class MetronomeEngine(context: Context) {
    private val audioManager = context.getSystemService(AudioManager::class.java)

    val sampleRate: Int =
        audioManager.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull() ?: 48_000
    private val framesPerBurst: Int =
        audioManager.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER)?.toIntOrNull() ?: 256

    private val samples = SampleCache(sampleRate)
    // Decide pulses 0.2 s early so the camera flash can be fired ahead of its lag.
    private val sequencer = Sequencer(
        sampleRate, SoundSet.build(SoundSettings(), sampleRate, samples), lookaheadFrames = sampleRate / 5,
    )
    private var previewTrack: AudioTrack? = null
    private val history = PulseHistory(capacity = 128)

    private var track: AudioTrack? = null
    private var thread: Thread? = null
    @Volatile private var running = false
    @Volatile private var framesWritten = 0L
    private var bufferFrames = 0

    private val timestamp = AudioTimestamp()

    var bpm: Double
        get() = sequencer.bpm
        set(value) { sequencer.bpm = value }

    var pattern: Pattern
        get() = sequencer.pattern
        set(value) { sequencer.pattern = value }

    val isRunning: Boolean get() = running

    fun setSounds(settings: SoundSettings) {
        sequencer.sounds = SoundSet.build(settings, sampleRate, samples)
    }

    /** Silent-measure trainer, or null. Can change while playing. */
    var silence: SilenceProgram?
        get() = sequencer.silence
        set(value) { sequencer.silence = value }

    /** Practice program used from the next [start], or null for normal looping. */
    var practice: PracticeProgram?
        get() = sequencer.practice
        set(value) { sequencer.practice = value }

    /** Play one layer's sound once, whether or not the metronome is running. */
    fun preview(settings: SoundSettings, layer: SoundLayer) {
        val voice = SoundSet.build(settings, sampleRate, samples).forLayer(layer) ?: return
        if (running) {
            sequencer.pendingPreview = voice
            return
        }
        previewTrack?.release()
        val data = FloatArray(voice.data.size) { voice.data[it] * voice.gain }
        previewTrack = AudioTrack.Builder()
            .setAudioAttributes(attributes())
            .setAudioFormat(format())
            .setBufferSizeInBytes(data.size * 4)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
            .apply {
                write(data, 0, data.size, AudioTrack.WRITE_BLOCKING)
                play()
            }
    }

    private fun attributes() = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

    private fun format() = AudioFormat.Builder()
        .setSampleRate(sampleRate)
        .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
        .build()

    init {
        sequencer.onPulse = history::add
    }

    fun start() {
        if (running) return
        previewTrack?.release()
        previewTrack = null
        val minBytes = AudioTrack.getMinBufferSize(
            sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT,
        )
        val t = AudioTrack.Builder()
            .setAudioAttributes(attributes())
            .setAudioFormat(format())
            .setBufferSizeInBytes(minBytes)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            .build()
        bufferFrames = t.bufferSizeInFrames

        sequencer.reset()
        history.clear()
        framesWritten = 0
        track = t
        running = true
        t.play()

        thread = Thread({ renderLoop(t) }, "TactusAudio").apply { start() }
    }

    /** Free everything; call when the engine will not be used again. */
    fun release() {
        stop()
        previewTrack?.release()
        previewTrack = null
    }

    fun stop() {
        if (!running) return
        running = false
        thread?.join(500)
        thread = null
        track?.run {
            pause()
            flush()
            release()
        }
        track = null
        history.clear()
    }

    private fun renderLoop(t: AudioTrack) {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        val buf = FloatArray(framesPerBurst)
        while (running) {
            sequencer.render(buf, buf.size)
            var off = 0
            while (off < buf.size && running) {
                val n = t.write(buf, off, buf.size - off, AudioTrack.WRITE_BLOCKING)
                if (n < 0) return
                off += n
            }
            framesWritten += off
        }
    }

    /**
     * Best estimate of the frame coming out of the speaker right now, using the
     * hardware timestamp when available. Call from a single thread (the UI thread).
     */
    fun playbackFrame(nowNanos: Long = System.nanoTime()): Long {
        val t = track ?: return 0
        return if (t.getTimestamp(timestamp)) {
            timestamp.framePosition + (nowNanos - timestamp.nanoTime) * sampleRate / 1_000_000_000L
        } else {
            // No timestamp yet (just started): assume the buffer is full.
            (framesWritten - bufferFrames).coerceAtLeast(0)
        }
    }

    private val torchTimestamp = AudioTimestamp()

    /**
     * When [frame] will come out of the speaker, in System.nanoTime terms, or null if not
     * playing. Safe to call from one thread other than the UI thread (the torch thread).
     */
    fun nanosAtFrame(frame: Long): Long? {
        val t = track ?: return null
        if (!running) return null
        return if (t.getTimestamp(torchTimestamp)) {
            torchTimestamp.nanoTime + (frame - torchTimestamp.framePosition) * 1_000_000_000L / sampleRate
        } else {
            val playing = (framesWritten - bufferFrames).coerceAtLeast(0)
            System.nanoTime() + (frame - playing) * 1_000_000_000L / sampleRate
        }
    }

    /** The earliest decided pulse matching [filter] after [frame]. */
    fun nextPulseAfter(frame: Long, filter: (Pulse) -> Boolean): PulseEvent? =
        if (running) history.firstAfter(frame, filter) else null

    /** The latest pulse matching [filter] that started at or before [frame]. */
    fun pulseAt(frame: Long, filter: (Pulse) -> Boolean = { true }): PulseEvent? =
        if (running) history.latestAtOrBefore(frame, filter) else null
}

/** Small thread-safe ring buffer of recently scheduled pulses. */
internal class PulseHistory(private val capacity: Int) {
    private val events = ArrayDeque<PulseEvent>(capacity)

    @Synchronized fun add(e: PulseEvent) {
        if (events.size == capacity) events.removeFirst()
        events.addLast(e)
    }

    @Synchronized fun clear() = events.clear()

    @Synchronized fun firstAfter(frame: Long, filter: (Pulse) -> Boolean): PulseEvent? =
        events.firstOrNull { it.frame > frame && filter(it.pulse) }

    @Synchronized fun latestAtOrBefore(frame: Long, filter: (Pulse) -> Boolean = { true }): PulseEvent? =
        events.lastOrNull { it.frame <= frame && filter(it.pulse) }
}
