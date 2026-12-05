package com.travja.tactus.practice

import com.travja.tactus.audio.SilenceProgram
import kotlinx.serialization.Serializable

/**
 * Silent-measure trainer: the click plays for [playMeasures], then drops out for
 * [silentMeasures] while you keep time, then comes back so you can hear whether you drifted.
 */
@Serializable
data class SilentSettings(
    val enabled: Boolean = false,
    val playMeasures: Int = 2,
    val silentMeasures: Int = 2,
) {
    fun normalized() = copy(
        playMeasures = playMeasures.coerceIn(1, MAX_MEASURES),
        silentMeasures = silentMeasures.coerceIn(1, MAX_MEASURES),
    )

    fun toProgram(): SilenceProgram? = if (enabled) normalized().let { SilenceProgram(it.playMeasures, it.silentMeasures) } else null

    companion object {
        const val MAX_MEASURES = 16
    }
}
