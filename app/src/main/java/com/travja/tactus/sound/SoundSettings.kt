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

/** One sound per audible accent level. Muted pulses make no sound. */
@Serializable
data class SoundSettings(
    val accent: LayerSound = LayerSound(SoundType.CLICK, Pitch.HIGH, 1.0f),
    val normal: LayerSound = LayerSound(SoundType.CLICK, Pitch.MID, 0.85f),
    val soft: LayerSound = LayerSound(SoundType.CLICK, Pitch.MID, 0.6f),
) {
    fun forAccent(a: Accent): LayerSound? = when (a) {
        Accent.STRONG -> accent
        Accent.NORMAL -> normal
        Accent.SOFT -> soft
        Accent.MUTE -> null
    }

    fun with(a: Accent, layer: LayerSound): SoundSettings = when (a) {
        Accent.STRONG -> copy(accent = layer)
        Accent.NORMAL -> copy(normal = layer)
        Accent.SOFT -> copy(soft = layer)
        Accent.MUTE -> this
    }
}
