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
 */
@Serializable
data class FlashSettings(
    val mode: FlashMode = FlashMode.OFF,
    val style: FlashStyle = FlashStyle.FULL,
    val brightness: Float = 0.7f,
    val offsetMs: Int = 0,
) {
    companion object {
        const val MAX_OFFSET_MS = 200
    }
}

object FlashLogic {
    /** Longest a flash lasts; shorter when pulses are fast so flashes stay distinct. */
    const val MAX_FLASH_SECONDS = 0.09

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

    /** Flash strength 0..1, [elapsed] seconds after a pulse lasting [pulseSeconds] began. */
    fun strength(elapsed: Double, pulseSeconds: Double): Float {
        val length = min(MAX_FLASH_SECONDS, 0.5 * pulseSeconds)
        if (elapsed < 0 || elapsed >= length) return 0f
        return (1 - elapsed / length).toFloat()
    }
}
