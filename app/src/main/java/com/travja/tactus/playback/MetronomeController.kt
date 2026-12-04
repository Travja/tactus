package com.travja.tactus.playback

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.travja.tactus.audio.Accent
import com.travja.tactus.audio.MetronomeEngine
import com.travja.tactus.audio.Pattern
import com.travja.tactus.flash.FlashLogic
import com.travja.tactus.flash.FlashMode
import com.travja.tactus.flash.FlashSettings
import com.travja.tactus.flash.TorchDriver
import com.travja.tactus.flash.TorchSettings
import com.travja.tactus.audio.PracticePosition
import com.travja.tactus.practice.PracticeSettings
import com.travja.tactus.rhythm.Groupings
import com.travja.tactus.rhythm.Rhythm
import com.travja.tactus.rhythm.Subdivision
import com.travja.tactus.settings.SavedSettings
import com.travja.tactus.settings.SettingsStore
import com.travja.tactus.settings.TapTempo
import com.travja.tactus.sound.LayerSound
import com.travja.tactus.sound.SoundLayer
import com.travja.tactus.sound.SoundSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

data class MetronomeState(
    val bpm: Int = 120,
    val rhythm: Rhythm = Rhythm.of(4, 4),
    val sounds: SoundSettings = SoundSettings(),
    val flash: FlashSettings = FlashSettings(),
    val flashWarningAccepted: Boolean = false,
    /** A flash mode waiting for the user to accept the photosensitivity warning. */
    val pendingFlashMode: FlashMode? = null,
    val torch: TorchSettings = TorchSettings(),
    /** A camera flash mode waiting for the photosensitivity warning. */
    val pendingTorchMode: FlashMode? = null,
    /** A problem to tell the user about, e.g. the camera flash being unavailable. */
    val message: String? = null,
    val practice: PracticeSettings = PracticeSettings(),
    /** Practice mode is on: play runs the practice routine instead of a steady tempo. */
    val practiceActive: Boolean = false,
    val playing: Boolean = false,
) {
    val anyFlashOn: Boolean get() = flash.mode != FlashMode.OFF || torch.mode != FlashMode.OFF
    val warningPending: Boolean get() = pendingFlashMode != null || pendingTorchMode != null

    fun toSaved() = SavedSettings(bpm, rhythm, sounds, flash, flashWarningAccepted, practice, torch)

    companion object {
        fun from(s: SavedSettings) = MetronomeState(
            s.bpm, s.rhythm, s.sounds, s.flash, s.flashWarningAccepted,
            torch = s.torch, practice = s.practice,
        )
    }
}

/** What the screen should show on one display frame. */
data class VisualFrame(
    val activePulse: Int = -1,
    val flashStrength: Float = 0f,
    val flashAccent: Accent? = null,
    val practice: PracticePosition? = null,
    /** How far through the measure playback is (0..1), or -1 when unknown (stopped, count-in). */
    val measurePosition: Float = -1f,
    /** 0..1, swelling at each beat and fading quickly. */
    val beatGlow: Float = 0f,
) {
    companion object {
        val IDLE = VisualFrame()
    }
}

/**
 * Owns the audio engine and the metronome's settings for the whole app, so playback
 * continues without the UI (screen off, other apps) and the notification can control it.
 * Call from the main thread.
 */
@OptIn(FlowPreview::class)
class MetronomeController(context: Context) {
    private val app = context.applicationContext
    private val engine = MetronomeEngine(app)
    private val store = SettingsStore(app)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val tapTempo = TapTempo()
    private val torch = TorchDriver(app, engine)

    /** Whether this phone has a camera flash, and whether it can be dimmed. */
    val torchAvailable: Boolean get() = torch.available
    val torchCanDim: Boolean get() = torch.canDim

    private val _state = MutableStateFlow(MetronomeState.from(store.load()))
    val state: StateFlow<MetronomeState> = _state.asStateFlow()

    private var appliedRhythm: Rhythm? = null
    private var pulseStarts = DoubleArray(0)  // start of each pulse in tempo beats
    private var measureLength = 1.0
    private var appliedSounds: SoundSettings? = null

    init {
        torch.onError = { msg ->
            scope.launch { _state.update { it.copy(message = msg, torch = it.torch.copy(mode = FlashMode.OFF)) } }
        }
        apply(_state.value)
        // Save shortly after changes settle (slider drags produce many changes).
        _state.map { it.toSaved() }.distinctUntilChanged().drop(1).debounce(400)
            .onEach(store::save).launchIn(scope)
        // Keep the notification's text current while playing.
        _state.map { listOf(it.playing, it.bpm, it.rhythm.timeSignatureLabel, it.practiceActive) }.distinctUntilChanged()
            .onEach { if (_state.value.playing) PlaybackService.refresh(app) }.launchIn(scope)
    }

    fun setBpm(bpm: Int) = change { it.copy(bpm = bpm.coerceIn(MIN_BPM, MAX_BPM)) }

    fun tap() {
        tapTempo.tap(System.nanoTime())?.let(::setBpm)
    }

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

    fun setLayerSound(layer: SoundLayer, sound: LayerSound) = change {
        it.copy(sounds = it.sounds.with(layer, sound))
    }

    fun previewSound(layer: SoundLayer) = engine.preview(_state.value.sounds, layer)

    fun setPractice(p: PracticeSettings) = _state.update {
        it.copy(practice = p.normalized(MIN_BPM, MAX_BPM))
    }

    /** Turn practice mode on and start the routine from the beginning. */
    fun startPractice() {
        stop()
        _state.update { it.copy(practiceActive = true) }
        start()
    }

    /** Leave practice mode; the main tempo is unchanged. */
    fun endPractice() {
        stop()
        _state.update { it.copy(practiceActive = false) }
    }

    fun setFlash(flash: FlashSettings) {
        val s = _state.value
        if (flash.mode != FlashMode.OFF && flash.mode != s.flash.mode && !s.flashWarningAccepted) {
            _state.update { it.copy(pendingFlashMode = flash.mode, flash = flash.copy(mode = it.flash.mode)) }
        } else {
            _state.update { it.copy(flash = flash) }
        }
    }

    fun setTorch(t: TorchSettings) {
        val s = _state.value
        if (t.mode != FlashMode.OFF && t.mode != s.torch.mode && !s.flashWarningAccepted) {
            _state.update { it.copy(pendingTorchMode = t.mode, torch = t.copy(mode = it.torch.mode)) }
        } else {
            change { it.copy(torch = t) }
        }
    }

    fun acceptFlashWarning() = change {
        it.copy(
            flashWarningAccepted = true,
            flash = it.flash.copy(mode = it.pendingFlashMode ?: it.flash.mode),
            torch = it.torch.copy(mode = it.pendingTorchMode ?: it.torch.mode),
            pendingFlashMode = null,
            pendingTorchMode = null,
        )
    }

    fun declineFlashWarning() = _state.update { it.copy(pendingFlashMode = null, pendingTorchMode = null) }

    fun clearMessage() = _state.update { it.copy(message = null) }

    fun togglePlaying() = if (engine.isRunning) stop() else start()

    fun start() {
        if (engine.isRunning) return
        val s = _state.value
        engine.practice = if (s.practiceActive) s.practice.toProgram() else null
        engine.start()
        torch.start()
        _state.update { it.copy(playing = true) }
        ContextCompat.startForegroundService(app, Intent(app, PlaybackService::class.java))
    }

    fun stop() {
        if (!engine.isRunning) return
        torch.stop()
        engine.stop()
        _state.update { it.copy(playing = false) }
        app.stopService(Intent(app, PlaybackService::class.java))
    }

    /** One line for the notification, e.g. "♩ = 120 · 4/4". */
    fun summary(): String = _state.value.let {
        if (it.practiceActive) "Practice ${it.practice.startBpm} → ${it.practice.goalBpm} · ${it.rhythm.timeSignatureLabel}"
        else "${it.rhythm.tempoNoteLabel} = ${it.bpm} · ${it.rhythm.timeSignatureLabel}"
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
                strength = FlashLogic.strength(elapsed, e.pulse.duration * 60.0 / e.bpm, s.flash.lengthMs / 1000.0)
                accent = e.pulse.accent
            }
        }
        val pulseSeconds = active.pulse.duration * 60.0 / active.bpm
        val progress = ((frame - active.frame).toDouble() / engine.sampleRate / pulseSeconds).coerceIn(0.0, 1.0)
        val measurePos = if (active.index in pulseStarts.indices) {
            ((pulseStarts[active.index] + progress * active.pulse.duration) / measureLength).toFloat()
        } else -1f
        val glow = engine.pulseAt(frame) { it.isBeatStart }?.let { b ->
            val t = 1 - (frame - b.frame).toDouble() / engine.sampleRate / GLOW_SECONDS
            if (t > 0) (t * t).toFloat() else 0f
        } ?: 0f
        return VisualFrame(active.index, strength, accent, active.practice, measurePos, glow)
    }

    private inline fun change(f: (MetronomeState) -> MetronomeState) {
        _state.update(f)
        apply(_state.value)
    }

    private fun apply(s: MetronomeState) {
        engine.bpm = s.bpm.toDouble()
        if (s.rhythm != appliedRhythm) {
            val pulses = s.rhythm.pulses()
            engine.pattern = Pattern(pulses)
            appliedRhythm = s.rhythm
            var t = 0.0
            pulseStarts = DoubleArray(pulses.size) { i -> t.also { t += pulses[i].duration } }
            measureLength = t
        }
        torch.settings = s.torch
        if (engine.isRunning && s.torch.mode != FlashMode.OFF) torch.start() // no-op if already running
        if (s.sounds != appliedSounds) {
            engine.setSounds(s.sounds)
            appliedSounds = s.sounds
        }
    }

    companion object {
        const val MIN_BPM = 20
        const val MAX_BPM = 400

        /** Rough time from a frame being drawn to it being visible on screen. */
        const val DISPLAY_LATENCY_MS = 20

        private const val GLOW_SECONDS = 0.35
    }
}
