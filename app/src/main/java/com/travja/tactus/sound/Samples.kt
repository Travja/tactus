package com.travja.tactus.sound

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.floor

/**
 * Recorded sounds bundled as Java resources under /sounds (16-bit mono WAV), so they load
 * the same way in the app and in JVM unit tests.
 */
object Samples {
    private class Wav(val rate: Int, val data: FloatArray)

    private val cache = ConcurrentHashMap<String, Wav>()

    /**
     * The sample [name] at output rate [sampleRate], pitched by [pitch] (1 = as recorded;
     * higher plays it faster and shorter, like a smaller bell).
     */
    fun play(name: String, sampleRate: Double, pitch: Double): FloatArray {
        val wav = cache.getOrPut(name) { load(name) }
        val step = pitch * wav.rate / sampleRate // source frames per output frame
        val n = ((wav.data.size - 3) / step).toInt()
        return FloatArray(n) { i -> cubic(wav.data, i * step) }
    }

    /** Catmull-Rom interpolation: smooth enough that re-pitching doesn't add grit. */
    private fun cubic(d: FloatArray, pos: Double): Float {
        val i = floor(pos).toInt()
        val t = (pos - i).toFloat()
        val p0 = d[(i - 1).coerceAtLeast(0)]
        val p1 = d[i]
        val p2 = d[i + 1]
        val p3 = d[i + 2]
        return p1 + 0.5f * t * (p2 - p0 + t * (2 * p0 - 5 * p1 + 4 * p2 - p3 + t * (3 * (p1 - p2) + p3 - p0)))
    }

    private fun load(name: String): Wav {
        val bytes = Samples::class.java.getResourceAsStream("/sounds/$name")?.use { it.readBytes() }
            ?: error("Missing sound resource $name")
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        require(String(bytes, 0, 4) == "RIFF" && String(bytes, 8, 4) == "WAVE") { "$name is not a WAV file" }
        var pos = 12
        var rate = 0
        var channels = 0
        var bits = 0
        while (pos + 8 <= bytes.size) {
            val id = String(bytes, pos, 4)
            val size = buf.getInt(pos + 4)
            val body = pos + 8
            when (id) {
                "fmt " -> {
                    channels = buf.getShort(body + 2).toInt()
                    rate = buf.getInt(body + 4)
                    bits = buf.getShort(body + 14).toInt()
                }
                "data" -> {
                    require(channels == 1 && bits == 16) { "$name must be 16-bit mono" }
                    val frames = minOf(size, bytes.size - body) / 2
                    return Wav(rate, FloatArray(frames) { buf.getShort(body + it * 2) / 32768f })
                }
            }
            pos = body + size + (size and 1)
        }
        error("$name has no audio data")
    }
}
