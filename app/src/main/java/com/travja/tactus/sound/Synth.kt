package com.travja.tactus.sound

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Synthesizes the metronome's sounds, normalized to roughly equal loudness. */
object Synth {
    private const val PEAK = 0.9f
    private const val TAU = 2 * PI

    fun render(type: SoundType, pitch: Pitch, sampleRate: Int): FloatArray {
        val p = pitch.factor
        val sr = sampleRate.toDouble()
        val out = when (type) {
            SoundType.CLICK -> tone(sr, 0.04) { t ->
                sin(TAU * 1500 * p * t) * exp(-t / 0.006)
            }
            SoundType.BEEP -> tone(sr, 0.07) { t ->
                sin(TAU * 880 * p * t) * gate(t, length = 0.07, fade = 0.005)
            }
            SoundType.WOODBLOCK -> tone(sr, 0.09) { t ->
                (sin(TAU * 720 * p * t) + 0.5 * sin(TAU * 1880 * p * t) * exp(-t / 0.006)) * exp(-t / 0.022)
            }
            SoundType.COWBELL -> tone(sr, 0.3) { t ->
                // Two detuned square-ish tones (first three odd harmonics), classic drum-machine style.
                val body = squareish(TAU * 540 * p * t) + squareish(TAU * 800 * p * t)
                body * (0.6 * exp(-t / 0.012) + 0.4 * exp(-t / 0.09))
            }
            SoundType.CLAVE -> tone(sr, 0.06) { t ->
                sin(TAU * 2450 * p * t) * exp(-t / 0.011)
            }
            SoundType.HIHAT -> hihat(sr, p)
            SoundType.RIMSHOT -> withNoise(sr, 0.05, noiseLevel = 0.35, noiseDecay = 0.003, seed = 7) { t ->
                (0.6 * sin(TAU * 455 * p * t) + sin(TAU * 1667 * p * t)) * exp(-t / 0.009)
            }
            SoundType.TICK -> withNoise(sr, 0.025, noiseLevel = 0.8, noiseDecay = 0.0015, seed = 3) { t ->
                0.6 * sin(TAU * 3200 * p * t) * exp(-t / 0.004)
            }
        }
        fadeIn(out, (sr * 0.0005).toInt())
        normalize(out, PEAK * loudnessTrim(type))
        return out
    }

    private inline fun tone(sr: Double, seconds: Double, f: (Double) -> Double): FloatArray =
        FloatArray((sr * seconds).toInt()) { i -> f(i / sr).toFloat() }

    private inline fun withNoise(
        sr: Double, seconds: Double, noiseLevel: Double, noiseDecay: Double, seed: Int, f: (Double) -> Double,
    ): FloatArray {
        val rnd = Random(seed)
        return tone(sr, seconds) { t -> f(t) + noiseLevel * (rnd.nextDouble() * 2 - 1) * exp(-t / noiseDecay) }
    }

    private fun squareish(x: Double) = sin(x) + sin(3 * x) / 3 + sin(5 * x) / 5

    /** Flat tone with short fades at both ends. */
    private fun gate(t: Double, length: Double, fade: Double) = min(1.0, min(t, length - t) / fade).coerceAtLeast(0.0)

    /** Closed hi-hat: high-passed noise with a fast decay. Higher pitch = brighter. */
    private fun hihat(sr: Double, p: Double): FloatArray {
        val rnd = Random(42)
        val n = (sr * 0.06).toInt()
        val out = FloatArray(n)
        val a = (0.55 + 0.25 * p).coerceAtMost(0.95) // high-pass coefficient
        var prevX = 0.0
        var y1 = 0.0
        var y2 = 0.0
        var prevY1 = 0.0
        for (i in 0 until n) {
            val x = rnd.nextDouble() * 2 - 1
            y1 = a * (y1 + x - prevX)          // two cascaded one-pole high-pass filters
            y2 = a * (y2 + y1 - prevY1)
            prevX = x
            prevY1 = y1
            out[i] = (y2 * exp(-(i / sr) / 0.013)).toFloat()
        }
        return out
    }

    private fun fadeIn(data: FloatArray, n: Int) {
        for (i in 0 until min(n, data.size)) data[i] *= i.toFloat() / n
    }

    /**
     * Sounds that ring longer sound louder at the same peak level; turn them down so
     * switching sounds does not change the perceived volume much.
     */
    fun loudnessTrim(type: SoundType): Float = when (type) {
        SoundType.BEEP -> 0.55f
        SoundType.COWBELL -> 0.7f
        else -> 1f
    }

    private fun normalize(data: FloatArray, target: Float) {
        val peak = data.maxOf { abs(it) }
        if (peak > 0f) {
            val k = target / peak
            for (i in data.indices) data[i] *= k
        }
    }
}
