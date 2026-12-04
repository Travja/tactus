package com.travja.tactus.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.travja.tactus.audio.Accent
import com.travja.tactus.rhythm.Notation
import com.travja.tactus.sound.LayerSound
import com.travja.tactus.rhythm.Rhythm
import com.travja.tactus.rhythm.Subdivision
import kotlin.math.roundToInt

@Composable
fun MetronomeScreen(modifier: Modifier = Modifier, vm: MetronomeViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()

    // Which pulse is sounding right now, read from the audio clock every display frame.
    var activePulse by remember { mutableIntStateOf(-1) }
    LaunchedEffect(state.playing) {
        if (!state.playing) {
            activePulse = -1
            return@LaunchedEffect
        }
        while (true) {
            withFrameNanos { activePulse = vm.currentPulse()?.index ?: -1 }
        }
    }

    MetronomeContent(
        state = state,
        activePulse = activePulse,
        actions = MetronomeActions(
            setBpm = vm::setBpm,
            setTimeSignature = vm::setTimeSignature,
            setGrouping = vm::setGrouping,
            setSubdivision = vm::setSubdivision,
            setTempoPerUnit = vm::setTempoPerUnit,
            cycleAccent = vm::cycleAccent,
            resetAccents = vm::resetAccents,
            togglePlaying = vm::togglePlaying,
            setLayerSound = vm::setLayerSound,
            previewSound = vm::previewSound,
        ),
        modifier = modifier,
    )
}

/** Everything the screen can ask the metronome to do. */
data class MetronomeActions(
    val setBpm: (Int) -> Unit = {},
    val setTimeSignature: (Int, Int) -> Unit = { _, _ -> },
    val setGrouping: (List<Int>) -> Unit = {},
    val setSubdivision: (Subdivision) -> Unit = {},
    val setTempoPerUnit: (Boolean) -> Unit = {},
    val cycleAccent: (Int) -> Unit = {},
    val resetAccents: () -> Unit = {},
    val togglePlaying: () -> Unit = {},
    val setLayerSound: (Accent, LayerSound) -> Unit = { _, _ -> },
    val previewSound: (Accent) -> Unit = {},
)

/** The metronome screen without a ViewModel, so it can be previewed and screenshot-tested. */
@Composable
fun MetronomeContent(
    state: MetronomeState,
    activePulse: Int,
    actions: MetronomeActions,
    modifier: Modifier = Modifier,
    showTimeSignatureInitially: Boolean = false,
) {
    val rhythm = state.rhythm
    var showTimeSignature by remember { mutableStateOf(showTimeSignatureInitially) }
    var showSounds by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceEvenly,
    ) {
        // Time signature and sounds
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            OutlinedButton(onClick = { showTimeSignature = true }) {
                Text(rhythm.timeSignatureLabel, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                if (!rhythm.groups.all { it == 1 }) {
                    Text("  ${rhythm.groupingLabel}", style = MaterialTheme.typography.bodyLarge)
                }
            }
            OutlinedButton(onClick = { showSounds = true }) {
                Text("♪ Sounds", style = MaterialTheme.typography.titleMedium)
            }
        }

        PulseGrid(rhythm = rhythm, activePulse = activePulse, onTapPulse = actions.cycleAccent)

        Row(verticalAlignment = Alignment.CenterVertically) {
            SubdivisionChips(rhythm, Modifier.weight(1f), actions.setSubdivision)
            if (rhythm.accents != null) TextButton(onClick = actions.resetAccents) { Text("Reset") }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    "${rhythm.tempoNoteLabel} = ",
                    fontSize = 32.sp,
                    modifier = Modifier.padding(bottom = 14.dp),
                )
                Text(state.bpm.toString(), fontSize = 88.sp, fontWeight = FontWeight.Bold)
            }
            Text("BPM", style = MaterialTheme.typography.titleMedium)
            if (rhythm.canToggleTempoUnit) {
                TempoUnitToggle(rhythm, actions.setTempoPerUnit, Modifier.padding(top = 8.dp))
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StepButton("−5") { actions.setBpm(state.bpm - 5) }
                StepButton("−1") { actions.setBpm(state.bpm - 1) }
                StepButton("+1") { actions.setBpm(state.bpm + 1) }
                StepButton("+5") { actions.setBpm(state.bpm + 5) }
            }
            Slider(
                value = state.bpm.toFloat(),
                onValueChange = { actions.setBpm(it.roundToInt()) },
                valueRange = MetronomeViewModel.MIN_BPM.toFloat()..MetronomeViewModel.MAX_BPM.toFloat(),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
        }

        FilledIconButton(onClick = actions.togglePlaying, modifier = Modifier.size(88.dp)) {
            Text(if (state.playing) "■" else "▶", fontSize = 36.sp)
        }
    }

    if (showSounds) {
        SoundSheet(
            settings = state.sounds,
            onChange = actions.setLayerSound,
            onPreview = actions.previewSound,
            onDismiss = { showSounds = false },
        )
    }

    if (showTimeSignature) {
        TimeSignatureSheet(
            rhythm = rhythm,
            onTimeSignature = actions.setTimeSignature,
            onGrouping = actions.setGrouping,
            onDismiss = { showTimeSignature = false },
        )
    }
}

@Composable
private fun TempoUnitToggle(rhythm: Rhythm, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val beatNote = Notation.noteName(rhythm.unit, rhythm.groups[0])
    val unitNote = Notation.symbol(rhythm.unit)
    SingleChoiceSegmentedButtonRow(modifier) {
        SegmentedButton(
            selected = !rhythm.tempoPerUnit,
            onClick = { onChange(false) },
            shape = SegmentedButtonDefaults.itemShape(0, 2),
            icon = {},
        ) { Text("Count $beatNote") }
        SegmentedButton(
            selected = rhythm.tempoPerUnit,
            onClick = { onChange(true) },
            shape = SegmentedButtonDefaults.itemShape(1, 2),
            icon = {},
        ) { Text("Count $unitNote") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubdivisionChips(
    rhythm: Rhythm,
    modifier: Modifier,
    onSelect: (Subdivision) -> Unit,
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        rhythm.subdivisionOptions().forEach { s ->
            FilterChip(
                selected = rhythm.subdivision == s,
                onClick = { onSelect(s) },
                label = { Text(rhythm.subdivisionLabel(s)) },
            )
        }
    }
}

@Composable
private fun StepButton(label: String, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick) { Text(label, fontSize = 18.sp) }
}
