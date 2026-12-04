package com.travja.tactus.sound

import com.travja.tactus.audio.Accent

/**
 * Rendered audio for each accent level, ready for the audio thread. Immutable: build a new
 * one off the audio thread and swap it in.
 */
class SoundSet(
    private val strong: Voice?,
    private val normal: Voice?,
    private val soft: Voice?,
    val countIn: Voice?,
) {
    class Voice(val data: FloatArray, val gain: Float)

    fun forAccent(a: Accent): Voice? = when (a) {
        Accent.STRONG -> strong
        Accent.NORMAL -> normal
        Accent.SOFT -> soft
        Accent.MUTE -> null
    }

    fun forLayer(layer: SoundLayer): Voice? = when (layer) {
        SoundLayer.ACCENT -> strong
        SoundLayer.NORMAL -> normal
        SoundLayer.SOFT -> soft
        SoundLayer.COUNT_IN -> countIn
    }

    companion object {
        fun build(settings: SoundSettings, sampleRate: Int, cache: SampleCache = SampleCache(sampleRate)): SoundSet {
            fun voice(l: LayerSound) = if (l.gain > 0f) Voice(cache.get(l.type, l.pitch), l.gain) else null
            return SoundSet(voice(settings.accent), voice(settings.normal), voice(settings.soft), voice(settings.countIn))
        }
    }
}

/** Remembers rendered sounds so switching back and forth does not re-synthesize. */
class SampleCache(private val sampleRate: Int) {
    private val cache = HashMap<Pair<SoundType, Pitch>, FloatArray>()

    @Synchronized
    fun get(type: SoundType, pitch: Pitch): FloatArray =
        cache.getOrPut(type to pitch) { Synth.render(type, pitch, sampleRate) }
}
