package com.travja.tactus.sound

import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Writes app/build/outputs/sounds/demo.wav: each sound as a measure of 4/4 eighths
 * (accent at high pitch, beats at mid, off-beats soft), to audition sounds without a phone.
 */
class SoundDemo {
    private val rate = 48_000
    private val dir = File("build/outputs/sounds").apply { mkdirs() }

    /** Mix a measure of 4/4 eighths using [sounds]' accent, normal and soft layers. */
    private fun measure(out: FloatArray, start: Int, sounds: SoundSettings, type: SoundType? = null, bars: Int = 1): Int {
        val eighth = rate / 4 // 120 bpm
        var pos = start
        repeat(bars * 8) { k ->
            val layer = when {
                k % 8 == 0 -> sounds.accent
                k % 2 == 0 -> sounds.normal
                else -> sounds.soft
            }
            val s = Synth.render(type ?: layer.type, layer.pitch, rate)
            for (i in s.indices) if (pos + i < out.size) out[pos + i] += s[i] * layer.gain
            pos += eighth
        }
        return pos
    }

    @Test fun writeDemo() {
        val eighth = rate / 4
        val out = FloatArray(SoundType.entries.size * 12 * eighth)
        var pos = 0
        for (type in SoundType.entries) pos = measure(out, pos, SoundSettings(), type) + 4 * eighth
        writeWav(File(dir, "demo.wav"), out, rate)
    }

    /** Cowbell on its own: quarter notes at 100 BPM, accented downbeat, two bars. */
    @Test fun writeCowbell() {
        val quarter = (rate * 0.6).toInt()
        val out = FloatArray(quarter * 9)
        for (k in 0 until 8) {
            val pitch = if (k % 4 == 0) Pitch.HIGH else Pitch.MID
            val gain = if (k % 4 == 0) 1f else 0.81f
            val s = Synth.render(SoundType.COWBELL, pitch, rate)
            for (i in s.indices) if (k * quarter + i < out.size) out[k * quarter + i] += s[i] * gain
        }
        writeWav(File(dir, "cowbell.wav"), out, rate)
    }

    /** Two bars of 4/4 eighths with the old default levels, a pause, then two with the new ones. */
    @Test fun writeBeatContrast() {
        val eighth = rate / 4
        val old = SoundSettings(
            normal = LayerSound(SoundType.CLICK, Pitch.MID, 0.85f),
            soft = LayerSound(SoundType.CLICK, Pitch.MID, 0.6f),
        )
        val out = FloatArray(eighth * 40)
        val next = measure(out, 0, old, bars = 2) + 8 * eighth
        measure(out, next, SoundSettings(), bars = 2)
        writeWav(File(dir, "beats-old-then-new.wav"), out, rate)
    }

    private fun writeWav(file: File, samples: FloatArray, rate: Int) {
        val data = ByteBuffer.allocate(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        samples.forEach { data.putShort((it.coerceIn(-1f, 1f) * 32767).toInt().toShort()) }
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt(36 + data.capacity()); put("WAVE".toByteArray())
            put("fmt ".toByteArray()); putInt(16); putShort(1); putShort(1); putInt(rate); putInt(rate * 2)
            putShort(2); putShort(16)
            put("data".toByteArray()); putInt(data.capacity())
        }
        file.writeBytes(header.array() + data.array())
    }
}
