package com.travja.tactus.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.travja.tactus.audio.MetronomeEngine
import com.travja.tactus.audio.Pattern
import com.travja.tactus.audio.PulseEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class MetronomeState(
    val bpm: Int = 120,
    val beatsPerMeasure: Int = 4,
    val playing: Boolean = false,
)

class MetronomeViewModel(app: Application) : AndroidViewModel(app) {
    private val engine = MetronomeEngine(app)

    private val _state = MutableStateFlow(MetronomeState())
    val state: StateFlow<MetronomeState> = _state.asStateFlow()

    init {
        apply(_state.value)
    }

    fun setBpm(bpm: Int) = change { it.copy(bpm = bpm.coerceIn(MIN_BPM, MAX_BPM)) }

    fun setBeatsPerMeasure(beats: Int) = change { it.copy(beatsPerMeasure = beats.coerceIn(1, 16)) }

    fun togglePlaying() {
        if (engine.isRunning) engine.stop() else engine.start()
        _state.update { it.copy(playing = engine.isRunning) }
    }

    /** The pulse audible right now; polled by the UI once per display frame. */
    fun currentPulse(): PulseEvent? = engine.currentPulse()

    private inline fun change(f: (MetronomeState) -> MetronomeState) {
        _state.update(f)
        apply(_state.value)
    }

    private fun apply(s: MetronomeState) {
        engine.bpm = s.bpm.toDouble()
        if (engine.pattern.pulses.size != s.beatsPerMeasure) {
            engine.pattern = Pattern.simple(s.beatsPerMeasure)
        }
    }

    override fun onCleared() {
        engine.stop()
    }

    companion object {
        const val MIN_BPM = 20
        const val MAX_BPM = 300
    }
}
