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
    @Test fun writeDemo() {
        val rate = 48_000
        val eighth = rate / 4 // 120 bpm
        val pulsesPerSound = 8
        val out = FloatArray(SoundType.entries.size * (pulsesPerSound + 4) * eighth)
        var pos = 0
        for (type in SoundType.entries) {
            for (k in 0 until pulsesPerSound) {
                val (pitch, gain) = when {
                    k == 0 -> Pitch.HIGH to 1f
                    k % 2 == 0 -> Pitch.MID to 0.72f
                    else -> Pitch.MID to 0.36f
                }
                val s = Synth.render(type, pitch, rate)
                for (i in s.indices) if (pos + i < out.size) out[pos + i] += s[i] * gain
                pos += eighth
            }
            pos += 4 * eighth // gap between sounds
        }
        val dir = File("build/outputs/sounds").apply { mkdirs() }
        writeWav(File(dir, "demo.wav"), out, rate)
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
