package com.travja.tactus.haptics

import com.travja.tactus.flash.FlashMode
import kotlinx.serialization.Serializable

/**
 * Vibrating on the beat, for when the click is hard to hear.
 *
 * @param strength 0..1, on phones whose vibration motor supports it.
 */
@Serializable
data class VibrationSettings(
    val mode: FlashMode = FlashMode.OFF,
    val strength: Float = 1f,
) {
    companion object {
        /** Every subdivision is too fast for a vibration motor to feel distinct. */
        val MODES = listOf(FlashMode.OFF, FlashMode.MEASURE, FlashMode.BEAT)
    }
}

/** How each buzz feels. Pure, so it can be tested. */
object VibrationTiming {
    /** Typical time from asking for a vibration to feeling it. */
    const val LATENCY_MS = 15L
    /** A buzz this late is skipped rather than felt out of time. */
    const val LATE_LIMIT_NANOS = 30_000_000L

    data class Buzz(val millis: Long, val amplitude: Float)

    /**
     * Downbeats (and count-ins) get a longer, full-strength buzz; other beats a lighter one,
     * so you can feel where the measure starts. Never longer than 40% of the pulse, so
     * buzzes stay separate at fast tempos.
     */
    fun buzz(isMeasureStart: Boolean, isCountIn: Boolean, pulseSeconds: Double, strength: Float): Buzz {
        val strong = isMeasureStart || isCountIn
        val wanted = if (strong) 50L else 30L
        val millis = minOf(wanted, (pulseSeconds * 400).toLong()).coerceAtLeast(10L)
        val amplitude = (if (strong) 1f else 0.55f) * strength.coerceIn(0.1f, 1f)
        return Buzz(millis, amplitude)
    }
}
