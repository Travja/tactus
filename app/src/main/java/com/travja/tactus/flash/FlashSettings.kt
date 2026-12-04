package com.travja.tactus.flash

import com.travja.tactus.audio.Accent
import com.travja.tactus.audio.Pulse
import kotlinx.serialization.Serializable
import kotlin.math.min

enum class FlashMode(val label: String) {
    OFF("Off"),
    MEASURE("Measure"),
    BEAT("Beats"),
    ALL("All pulses"),
}

enum class FlashStyle(val label: String) {
    FULL("Full screen"),
    BORDER("Border"),
}

/**
 * @param brightness 0..1 opacity of the flash at its peak.
 * @param offsetMs visual timing offset; positive shows visuals later, negative earlier.
 *   Applies to both the flash and the pulse grid highlight.
 * @param lengthMs how long each flash lasts (shortened automatically at fast tempos).
 */
@Serializable
data class FlashSettings(
    val mode: FlashMode = FlashMode.OFF,
    val style: FlashStyle = FlashStyle.FULL,
    val brightness: Float = 0.7f,
    val offsetMs: Int = 0,
    val lengthMs: Int = 200,
) {
    companion object {
        const val MAX_OFFSET_MS = 200
        const val MIN_LENGTH_MS = 60
        const val MAX_LENGTH_MS = 500
    }
}

object FlashLogic {
    /** A flash never lasts more than this share of its pulse, so consecutive flashes stay distinct. */
    const val MAX_SHARE_OF_PULSE = 0.7

    /** Share of the flash spent at full brightness before it fades. */
    private const val HOLD = 0.4

    fun matches(mode: FlashMode, pulse: Pulse): Boolean = pulse.accent != Accent.MUTE && when {
        mode == FlashMode.OFF -> false
        pulse.isCountIn -> true // practice count-ins always flash, so you can see the new tempo
        else -> when (mode) {
            FlashMode.OFF -> false
            FlashMode.MEASURE -> pulse.isMeasureStart
            FlashMode.BEAT -> pulse.isBeatStart
            FlashMode.ALL -> true
        }
    }

    /**
     * Flash strength 0..1, [elapsed] seconds after a pulse lasting [pulseSeconds] began, for a
     * flash of [lengthSeconds]. Holds at full brightness, then eases out.
     */
    fun strength(elapsed: Double, pulseSeconds: Double, lengthSeconds: Double): Float {
        val length = min(lengthSeconds, MAX_SHARE_OF_PULSE * pulseSeconds)
        if (elapsed < 0 || elapsed >= length) return 0f
        val hold = HOLD * length
        if (elapsed < hold) return 1f
        val x = 1 - (elapsed - hold) / (length - hold)
        return (x * x).toFloat()
    }
}
