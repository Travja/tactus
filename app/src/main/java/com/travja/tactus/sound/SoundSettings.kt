package com.travja.tactus.sound

import com.travja.tactus.audio.Accent
import kotlinx.serialization.Serializable

enum class SoundType(val label: String) {
    CLICK("Click"),
    BEEP("Beep"),
    WOODBLOCK("Woodblock"),
    COWBELL("Cowbell"),
    CLAVE("Clave"),
    HIHAT("Hi-hat"),
    RIMSHOT("Rimshot"),
    TICK("Tick"),
}

enum class Pitch(val label: String, val factor: Double) {
    LOW("Low", 0.75),
    MID("Mid", 1.0),
    HIGH("High", 1.335), // about a fourth up
}

@Serializable
/** The sound for one accent level. [volume] is 0..1 (perceptual; squared before use). */
data class LayerSound(
    val type: SoundType,
    val pitch: Pitch,
    val volume: Float,
) {
    val gain: Float get() = volume * volume
}

/** The independently configurable sounds: one per audible accent level, plus the practice count-in. */
enum class SoundLayer(val title: String, val description: String) {
    ACCENT("Accent", "Downbeats, and any pulse you set to strong"),
    NORMAL("Normal", "Beats"),
    SOFT("Soft", "Subdivisions"),
    COUNT_IN("Count-in", "Practice mode's count before each run");

    companion object {
        fun of(a: Accent): SoundLayer? = when (a) {
            Accent.STRONG -> ACCENT
            Accent.NORMAL -> NORMAL
            Accent.SOFT -> SOFT
            Accent.MUTE -> null
        }
    }
}

@Serializable
data class SoundSettings(
    val accent: LayerSound = LayerSound(SoundType.CLICK, Pitch.HIGH, 1.0f),
    // Three clearly different levels: accent high, beats mid and nearly as loud,
    // subdivisions lower and much quieter so the beat stands out from them.
    val normal: LayerSound = LayerSound(SoundType.CLICK, Pitch.MID, 0.9f),
    val soft: LayerSound = LayerSound(SoundType.CLICK, Pitch.LOW, 0.5f),
    val countIn: LayerSound = LayerSound(SoundType.BEEP, Pitch.HIGH, 0.9f),
) {
    operator fun get(layer: SoundLayer): LayerSound = when (layer) {
        SoundLayer.ACCENT -> accent
        SoundLayer.NORMAL -> normal
        SoundLayer.SOFT -> soft
        SoundLayer.COUNT_IN -> countIn
    }

    /** Settings saved with the first version's defaults, moved to the current ones. */
    fun upgraded(): SoundSettings = copy(
        normal = if (normal == OLD_NORMAL) SoundSettings().normal else normal,
        soft = if (soft == OLD_SOFT) SoundSettings().soft else soft,
    )

    fun with(layer: SoundLayer, sound: LayerSound): SoundSettings = when (layer) {
        SoundLayer.ACCENT -> copy(accent = sound)
        SoundLayer.NORMAL -> copy(normal = sound)
        SoundLayer.SOFT -> copy(soft = sound)
        SoundLayer.COUNT_IN -> copy(countIn = sound)
    }

    private companion object {
        val OLD_NORMAL = LayerSound(SoundType.CLICK, Pitch.MID, 0.85f)
        val OLD_SOFT = LayerSound(SoundType.CLICK, Pitch.MID, 0.6f)
    }
}
