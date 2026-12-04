package com.travja.tactus.audio

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/** Pre-rendered click sounds, one per accent level. */
class SoundBank(private val sampleRate: Int) {
    private val strong = click(freq = 1600.0, gain = 1.0f)
    private val normal = click(freq = 1000.0, gain = 0.7f)
    private val soft = click(freq = 1000.0, gain = 0.3f)

    fun forAccent(accent: Accent): FloatArray? = when (accent) {
        Accent.STRONG -> strong
        Accent.NORMAL -> normal
        Accent.SOFT -> soft
        Accent.MUTE -> null
    }

    /** A short sine "tick": 1 ms fade-in (avoids a pop), then a fast exponential decay. */
    private fun click(freq: Double, gain: Float, lengthMs: Double = 35.0): FloatArray {
        val n = (sampleRate * lengthMs / 1000).toInt()
        val attack = sampleRate / 1000.0
        val decay = sampleRate * 0.008
        return FloatArray(n) { i ->
            val env = min(1.0, i / attack) * exp(-i / decay)
            (sin(2 * PI * freq * i / sampleRate) * env * gain).toFloat()
        }
    }
}
