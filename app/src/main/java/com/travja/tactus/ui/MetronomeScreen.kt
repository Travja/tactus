package com.travja.tactus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlin.math.roundToInt

@Composable
fun MetronomeScreen(modifier: Modifier = Modifier, vm: MetronomeViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()

    // Which beat is sounding right now, read from the audio clock every display frame.
    var activeBeat by remember { mutableIntStateOf(-1) }
    LaunchedEffect(state.playing) {
        if (!state.playing) {
            activeBeat = -1
            return@LaunchedEffect
        }
        while (true) {
            withFrameNanos { activeBeat = vm.currentPulse()?.index ?: -1 }
        }
    }

    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceEvenly,
    ) {
        BeatDots(count = state.beatsPerMeasure, active = activeBeat)

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = state.bpm.toString(),
                fontSize = 96.sp,
                fontWeight = FontWeight.Bold,
            )
            Text("BPM", style = MaterialTheme.typography.titleMedium)
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StepButton("−5") { vm.setBpm(state.bpm - 5) }
                StepButton("−1") { vm.setBpm(state.bpm - 1) }
                StepButton("+1") { vm.setBpm(state.bpm + 1) }
                StepButton("+5") { vm.setBpm(state.bpm + 5) }
            }
            Slider(
                value = state.bpm.toFloat(),
                onValueChange = { vm.setBpm(it.roundToInt()) },
                valueRange = MetronomeViewModel.MIN_BPM.toFloat()..MetronomeViewModel.MAX_BPM.toFloat(),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            StepButton("−") { vm.setBeatsPerMeasure(state.beatsPerMeasure - 1) }
            Text(
                "${state.beatsPerMeasure} beats",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            StepButton("+") { vm.setBeatsPerMeasure(state.beatsPerMeasure + 1) }
        }

        FilledIconButton(onClick = vm::togglePlaying, modifier = Modifier.size(96.dp)) {
            Text(if (state.playing) "■" else "▶", fontSize = 40.sp)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BeatDots(count: Int, active: Int) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        repeat(count) { i ->
            val color = when {
                i == active && i == 0 -> MaterialTheme.colorScheme.tertiary
                i == active -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.surfaceVariant
            }
            Box(Modifier.size(if (i == 0) 36.dp else 28.dp).clip(CircleShape).background(color))
        }
    }
    Spacer(Modifier.height(4.dp))
}

@Composable
private fun StepButton(label: String, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick) { Text(label, fontSize = 18.sp) }
}
