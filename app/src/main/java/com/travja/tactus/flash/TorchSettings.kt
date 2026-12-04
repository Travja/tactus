package com.travja.tactus.flash

import kotlinx.serialization.Serializable
import kotlin.math.min

/**
 * Camera flash (torch) settings.
 *
 * @param strength 0..1 brightness, on phones that support dimming the torch.
 * @param offsetMs timing offset; positive fires later. Separate from the screen's offset
 *   because the LED lags differently.
 */
@Serializable
data class TorchSettings(
    val mode: FlashMode = FlashMode.OFF,
    val strength: Float = 1f,
    val offsetMs: Int = 0,
) {
    companion object {
        /** Modes offered for the torch; every-pulse is too fast for the LED. */
        val MODES = listOf(FlashMode.OFF, FlashMode.MEASURE, FlashMode.BEAT)
        const val MAX_OFFSET_MS = 200
    }
}

/** When to switch the torch, worked out from the audio clock. Pure, so it can be tested. */
object TorchTiming {
    /** Typical time from asking for the torch to the LED lighting. */
    const val LATENCY_MS = 50L
    const val MAX_ON_NANOS = 70_000_000L
    /** LEDs and camera services misbehave if toggled too fast. */
    const val MIN_GAP_NANOS = 60_000_000L
    /** A flash this late is skipped rather than shown out of time. */
    const val LATE_LIMIT_NANOS = 40_000_000L

    sealed interface Action {
        data class Wait(val nanos: Long) : Action
        data class Fire(val onNanos: Long) : Action
        data object Skip : Action
    }

    /**
     * @param now current time (System.nanoTime).
     * @param playNanos when the pulse will be heard.
     * @param pulseNanos how long the pulse lasts.
     * @param lastOffNanos when the torch last switched off.
     */
    fun decide(now: Long, playNanos: Long, pulseNanos: Long, offsetMs: Int, lastOffNanos: Long): Action {
        val fireAt = playNanos - (LATENCY_MS - offsetMs) * 1_000_000L
        val wait = fireAt - now
        return when {
            wait > 2_000_000L -> Action.Wait(min(wait, 20_000_000L)) // re-check often in case things change
            wait < -LATE_LIMIT_NANOS -> Action.Skip
            now - lastOffNanos < MIN_GAP_NANOS -> Action.Skip
            else -> Action.Fire(min(MAX_ON_NANOS, (pulseNanos * 0.45).toLong()))
        }
    }
}
