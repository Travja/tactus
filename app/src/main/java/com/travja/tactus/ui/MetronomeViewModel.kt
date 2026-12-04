package com.travja.tactus.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.travja.tactus.audio.Accent
import com.travja.tactus.audio.MetronomeEngine
import com.travja.tactus.audio.Pattern
import com.travja.tactus.flash.FlashLogic
import com.travja.tactus.flash.FlashMode
import com.travja.tactus.flash.FlashSettings
import com.travja.tactus.rhythm.Groupings
import com.travja.tactus.rhythm.Rhythm
import com.travja.tactus.rhythm.Subdivision
import com.travja.tactus.sound.LayerSound
import com.travja.tactus.sound.SoundSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.roundToInt

data class MetronomeState(
    val bpm: Int = 120,
    val rhythm: Rhythm = Rhythm.of(4, 4),
    val sounds: SoundSettings = SoundSettings(),
    val flash: FlashSettings = FlashSettings(),
    val flashWarningAccepted: Boolean = false,
    /** A flash mode waiting for the user to accept the photosensitivity warning. */
    val pendingFlashMode: FlashMode? = null,
    val playing: Boolean = false,
)

/** What the screen should show on one display frame. */
data class VisualFrame(
    val activePulse: Int = -1,
    val flashStrength: Float = 0f,
    val flashAccent: Accent? = null,
) {
    companion object {
        val IDLE = VisualFrame()
    }
}

class MetronomeViewModel(app: Application) : AndroidViewModel(app) {
    private val engine = MetronomeEngine(app)

    private val _state = MutableStateFlow(MetronomeState())
    val state: StateFlow<MetronomeState> = _state.asStateFlow()

    private var appliedRhythm: Rhythm? = null
    private var appliedSounds: SoundSettings? = null

    init {
        apply(_state.value)
    }

    fun setBpm(bpm: Int) = change { it.copy(bpm = bpm.coerceIn(MIN_BPM, MAX_BPM)) }

    fun setTimeSignature(numerator: Int, unit: Int) = change {
        it.copy(rhythm = it.rhythm.withTimeSignature(Groupings.default(numerator, unit), unit))
    }

    fun setGrouping(groups: List<Int>) = change {
        it.copy(rhythm = it.rhythm.withTimeSignature(groups, it.rhythm.unit))
    }

    fun setSubdivision(s: Subdivision) = change { it.copy(rhythm = it.rhythm.withSubdivision(s)) }

    /** Switch between counting the beat (♩. = 120) and the small note (♪ = 360), keeping the speed. */
    fun setTempoPerUnit(perUnit: Boolean) = change {
        val old = it.rhythm.tempoUnits
        val r = it.rhythm.withTempoPerUnit(perUnit)
        val bpm = (it.bpm * r.tempoUnits.toDouble() / old).roundToInt().coerceIn(MIN_BPM, MAX_BPM)
        it.copy(rhythm = r, bpm = bpm)
    }

    /** Tap on a pulse: strong → normal → soft → mute → strong. */
    fun cycleAccent(index: Int) = change {
        val current = it.rhythm.effectiveAccents()[index]
        val next = Accent.entries[(current.ordinal + 1) % Accent.entries.size]
        it.copy(rhythm = it.rhythm.withAccent(index, next))
    }

    fun resetAccents() = change { it.copy(rhythm = it.rhythm.copy(accents = null)) }

    fun setLayerSound(accent: Accent, layer: LayerSound) = change {
        it.copy(sounds = it.sounds.with(accent, layer))
    }

    fun previewSound(accent: Accent) = engine.preview(_state.value.sounds, accent)

    fun setFlash(flash: FlashSettings) {
        val s = _state.value
        if (flash.mode != FlashMode.OFF && flash.mode != s.flash.mode && !s.flashWarningAccepted) {
            _state.update { it.copy(pendingFlashMode = flash.mode, flash = flash.copy(mode = it.flash.mode)) }
        } else {
            _state.update { it.copy(flash = flash) }
        }
    }

    fun acceptFlashWarning() = _state.update {
        it.copy(
            flashWarningAccepted = true,
            flash = it.flash.copy(mode = it.pendingFlashMode ?: it.flash.mode),
            pendingFlashMode = null,
        )
    }

    fun declineFlashWarning() = _state.update { it.copy(pendingFlashMode = null) }

    fun togglePlaying() {
        if (engine.isRunning) engine.stop() else engine.start()
        _state.update { it.copy(playing = engine.isRunning) }
    }

    /**
     * What to draw for the display frame starting at [frameTimeNanos] (System.nanoTime base).
     * Looks slightly ahead to cover the time until the frame reaches the screen, plus the
     * user's offset.
     */
    fun visualFrame(frameTimeNanos: Long): VisualFrame {
        if (!engine.isRunning) return VisualFrame.IDLE
        val s = _state.value
        val at = frameTimeNanos + (DISPLAY_LATENCY_MS - s.flash.offsetMs) * 1_000_000L
        val frame = engine.playbackFrame(at)
        val active = engine.pulseAt(frame) ?: return VisualFrame.IDLE
        var strength = 0f
        var accent: Accent? = null
        if (s.flash.mode != FlashMode.OFF) {
            engine.pulseAt(frame) { FlashLogic.matches(s.flash.mode, it) }?.let { e ->
                val elapsed = (frame - e.frame).toDouble() / engine.sampleRate
                strength = FlashLogic.strength(elapsed, e.pulse.duration * 60.0 / s.bpm)
                accent = e.pulse.accent
            }
        }
        return VisualFrame(active.index, strength, accent)
    }

    private inline fun change(f: (MetronomeState) -> MetronomeState) {
        _state.update(f)
        apply(_state.value)
    }

    private fun apply(s: MetronomeState) {
        engine.bpm = s.bpm.toDouble()
        if (s.rhythm != appliedRhythm) {
            engine.pattern = Pattern(s.rhythm.pulses())
            appliedRhythm = s.rhythm
        }
        if (s.sounds != appliedSounds) {
            engine.setSounds(s.sounds)
            appliedSounds = s.sounds
        }
    }

    override fun onCleared() {
        engine.release()
    }

    companion object {
        const val MIN_BPM = 20
        const val MAX_BPM = 400

        /** Rough time from a frame being drawn to it being visible on screen. */
        const val DISPLAY_LATENCY_MS = 20
    }
}
