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
import com.travja.tactus.haptics.VibrationDriver
import com.travja.tactus.haptics.VibrationSettings
import com.travja.tactus.practice.SilentSettings
import com.travja.tactus.library.Library
import com.travja.tactus.library.LibraryFile
import com.travja.tactus.library.merge
import com.travja.tactus.library.Preset
import com.travja.tactus.library.Setlist
import com.travja.tactus.library.SetlistPosition
import com.travja.tactus.library.withSongAdded
import com.travja.tactus.library.withSongMoved
import com.travja.tactus.library.withSongRemoved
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
    val library: Library = Library(),
    /** The preset last loaded or saved, if any. */
    val loadedPresetId: String? = null,
    /** The setlist being played through, if any. */
    val setlistPosition: SetlistPosition? = null,
    /** A file waiting for the user to choose merge or replace. Not saved. */
    val pendingImport: LibraryFile? = null,
    val silent: SilentSettings = SilentSettings(),
    val vibration: VibrationSettings = VibrationSettings(),
    val playing: Boolean = false,
) {
    /** Screen flash, camera flash or vibration is on (lights up the top bar button). */
    val anyCueOn: Boolean get() = anyFlashOn || vibration.mode != FlashMode.OFF

    val loadedPreset: Preset? get() = library.preset(loadedPresetId)

    /** True when the loaded preset no longer matches the current settings. */
    val presetEdited: Boolean get() = loadedPreset?.matches(bpm, rhythm, sounds, practice) == false

    val activeSetlist: Setlist? get() = library.setlist(setlistPosition?.setlistId)

    val anyFlashOn: Boolean get() = flash.mode != FlashMode.OFF || torch.mode != FlashMode.OFF
    val warningPending: Boolean get() = pendingFlashMode != null || pendingTorchMode != null

    fun toSaved() = SavedSettings(
        bpm, rhythm, sounds, flash, flashWarningAccepted, practice, torch, library, loadedPresetId, setlistPosition,
        silent, vibration,
    )

    companion object {
        fun from(s: SavedSettings) = MetronomeState(
            s.bpm, s.rhythm, s.sounds, s.flash, s.flashWarningAccepted,
            torch = s.torch, practice = s.practice, library = s.library,
            loadedPresetId = s.loadedPresetId, setlistPosition = s.setlistPosition,
            silent = s.silent, vibration = s.vibration,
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
    /** In a silent measure of the trainer. */
    val silent: Boolean = false,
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
    private val vibration = VibrationDriver(app, engine)

    /** Whether this phone can vibrate, and at different strengths. */
    val vibrationAvailable: Boolean get() = vibration.available
    val vibrationCanVary: Boolean get() = vibration.canVaryStrength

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

    // ---- Presets ----

    /** Save the current settings as a new preset, and mark it loaded. */
    fun savePresetAs(name: String) = _state.update {
        val p = Preset(Library.newId(), name.trim().ifEmpty { "Untitled" }, it.bpm, it.rhythm, it.sounds, it.practice)
        it.copy(library = it.library.addPreset(p), loadedPresetId = p.id)
    }

    /** Overwrite a preset with the current settings. */
    fun updatePreset(id: String) = _state.update {
        val p = it.library.preset(id) ?: return@update it
        it.copy(
            library = it.library.updatePreset(p.copy(bpm = it.bpm, rhythm = it.rhythm, sounds = it.sounds, practice = it.practice)),
            loadedPresetId = id,
        )
    }

    fun renamePreset(id: String, name: String) = _state.update {
        val p = it.library.preset(id) ?: return@update it
        it.copy(library = it.library.updatePreset(p.copy(name = name.trim().ifEmpty { p.name })))
    }

    fun deletePreset(id: String) = _state.update {
        it.copy(
            library = it.library.deletePreset(id),
            loadedPresetId = it.loadedPresetId.takeIf { l -> l != id },
        ).withValidSetlistPosition()
    }

    /** Load a preset's settings. While playing, they take effect at the next beat. */
    fun loadPreset(id: String) = change {
        val p = it.library.preset(id) ?: return@change it
        it.copy(bpm = p.bpm, rhythm = p.rhythm.normalized(), sounds = p.sounds, practice = p.practice, loadedPresetId = p.id)
    }

    // ---- Setlists ----

    fun createSetlist(name: String): String {
        val s = Setlist(Library.newId(), name.trim().ifEmpty { "Setlist" })
        _state.update { it.copy(library = it.library.addSetlist(s)) }
        return s.id
    }

    fun renameSetlist(id: String, name: String) = editSetlist(id) { it.copy(name = name.trim().ifEmpty { it.name }) }

    fun deleteSetlist(id: String) = _state.update {
        it.copy(library = it.library.deleteSetlist(id)).withValidSetlistPosition()
    }

    fun addToSetlist(id: String, presetId: String) = editSetlist(id) { it.withSongAdded(presetId) }

    fun removeFromSetlist(id: String, index: Int) = editSetlist(id) { it.withSongRemoved(index) }

    fun moveInSetlist(id: String, from: Int, to: Int) = editSetlist(id) { it.withSongMoved(from, to) }

    private fun editSetlist(id: String, f: (Setlist) -> Setlist) = _state.update {
        it.copy(library = it.library.updateSetlist(id, f)).withValidSetlistPosition()
    }

    /** Start playing through a setlist from song [index]. */
    fun startSetlist(id: String, index: Int = 0) {
        val s = _state.value.library.setlist(id) ?: return
        if (index !in s.presetIds.indices) return
        _state.update { it.copy(setlistPosition = SetlistPosition(id, index)) }
        loadPreset(s.presetIds[index])
    }

    fun nextSong() = stepSetlist(1)

    fun previousSong() = stepSetlist(-1)

    private fun stepSetlist(delta: Int) {
        val pos = _state.value.setlistPosition ?: return
        startSetlist(pos.setlistId, pos.index + delta)
    }

    fun endSetlist() = _state.update { it.copy(setlistPosition = null) }

    /** Keep the setlist position pointing at a real song after edits; end it if the setlist is gone or empty. */
    private fun MetronomeState.withValidSetlistPosition(): MetronomeState {
        val pos = setlistPosition ?: return this
        val s = library.setlist(pos.setlistId)
        if (s == null || s.presetIds.isEmpty()) return copy(setlistPosition = null)
        return copy(setlistPosition = pos.copy(index = pos.index.coerceIn(0, s.presetIds.lastIndex)))
    }

    // ---- Backup and sharing ----

    /** The whole library, or one setlist with the presets it uses. */
    fun exportFile(setlistId: String? = null): LibraryFile {
        val lib = _state.value.library
        val setlist = lib.setlist(setlistId)
        return if (setlist != null) LibraryFile.of(lib, setlist) else LibraryFile.of(lib, LibraryFile.backupName())
    }

    /** A file was opened or shared to the app: check it, then ask merge or replace. */
    fun receiveImport(text: String) {
        LibraryFile.decode(text)
            .onSuccess { f -> _state.update { it.copy(pendingImport = f) } }
            .onFailure { e -> _state.update { it.copy(message = e.message) } }
    }

    fun showMessage(message: String) = _state.update { it.copy(message = message) }

    /** Merge the pending file into the library, or replace the library with it. */
    fun confirmImport(replace: Boolean) = _state.update {
        val f = it.pendingImport ?: return@update it
        val library = if (replace) f.library else it.library.merge(f.library)
        it.copy(
            library = library,
            pendingImport = null,
            loadedPresetId = it.loadedPresetId.takeIf { id -> library.preset(id) != null },
            message = "Imported ${f.contents}.",
        ).withValidSetlistPosition()
    }

    fun cancelImport() = _state.update { it.copy(pendingImport = null) }

    fun setSilent(s: SilentSettings) = change { it.copy(silent = s.normalized()) }

    fun setVibration(v: VibrationSettings) = change { it.copy(vibration = v.copy(strength = v.strength.coerceIn(0.1f, 1f))) }

    fun togglePlaying() = if (engine.isRunning) stop() else start()

    fun start() {
        if (engine.isRunning) return
        val s = _state.value
        engine.practice = if (s.practiceActive) s.practice.toProgram() else null
        engine.start()
        torch.start()
        vibration.start()
        _state.update { it.copy(playing = true) }
        ContextCompat.startForegroundService(app, Intent(app, PlaybackService::class.java))
    }

    fun stop() {
        if (!engine.isRunning) return
        torch.stop()
        vibration.stop()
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
        val glow = engine.pulseAt(frame) { it.isBeatStart && it.accent != Accent.MUTE }?.let { b ->
            val t = 1 - (frame - b.frame).toDouble() / engine.sampleRate / GLOW_SECONDS
            if (t > 0) (t * t).toFloat() else 0f
        } ?: 0f
        return VisualFrame(active.index, strength, accent, active.practice, measurePos, glow, active.silent)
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
        vibration.settings = s.vibration
        if (engine.isRunning && s.vibration.mode != FlashMode.OFF) vibration.start()
        engine.silence = s.silent.toProgram()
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
