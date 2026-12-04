package com.travja.tactus.ui

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.travja.tactus.practice.PracticeSettings
import com.travja.tactus.rhythm.Rhythm
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PracticeSheet(
    settings: PracticeSettings,
    rhythm: Rhythm,
    active: Boolean,
    onChange: (PracticeSettings) -> Unit,
    onStart: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        PracticeContent(settings, rhythm, active, onChange, onStart)
    }
}

@Composable
fun PracticeContent(
    settings: PracticeSettings,
    rhythm: Rhythm,
    active: Boolean,
    onChange: (PracticeSettings) -> Unit,
    onStart: () -> Unit,
) {
    val note = rhythm.tempoNoteLabel
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("Practice", style = MaterialTheme.typography.titleLarge)
        Text(
            "Play a phrase a few times at each tempo, stepping up toward your goal, with a count-in before every run.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Stepper("Start tempo", "$note = ${settings.startBpm}", { onChange(settings.copy(startBpm = settings.startBpm + it)) })
        Stepper("Goal tempo", "$note = ${settings.goalBpm}", { onChange(settings.copy(goalBpm = settings.goalBpm + it)) })
        Stepper("Increase by", "${settings.stepBpm} BPM", { onChange(settings.copy(stepBpm = settings.stepBpm + it)) })
        Stepper(
            "Phrase length",
            plural(settings.phraseMeasures, "measure"),
            { onChange(settings.copy(phraseMeasures = settings.phraseMeasures + it)) },
        )
        Stepper(
            "Runs per tempo",
            "${settings.runsPerTempo}×",
            { onChange(settings.copy(runsPerTempo = settings.runsPerTempo + it)) },
        )
        Stepper(
            "Count-in",
            if (settings.countInBeats == 0) "None" else plural(settings.countInBeats, "count"),
            { onChange(settings.copy(countInBeats = settings.countInBeats + it)) },
        )

        val steps = settings.tempos().size
        val minutes = settings.secondsToGoal(rhythm) / 60
        Text(
            "$steps tempo${if (steps == 1) "" else "s"} · about ${formatMinutes(minutes)} to reach the goal, " +
                "then it keeps going at ${settings.goalBpm}.",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(vertical = 8.dp),
        )
        Button(onClick = onStart, modifier = Modifier.fillMaxWidth()) {
            Text(if (active) "Restart practice" else "Start practice")
        }
    }
}

internal fun plural(n: Int, word: String) = "$n $word${if (n == 1) "" else "s"}"

private fun formatMinutes(m: Double): String = when {
    m < 1 -> "${(m * 60).roundToInt()} s"
    else -> "${m.roundToInt()} min"
}

/** A labeled value with −/+ buttons. Holding a button repeats, speeding up. */
@Composable
private fun Stepper(label: String, value: String, onStep: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        RepeatButton(onStep = { onStep(-1) }) { Icon(TactusIcons.Remove, contentDescription = "Decrease $label") }
        Text(
            value,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(120.dp),
        )
        RepeatButton(onStep = { onStep(1) }) { Icon(TactusIcons.Add, contentDescription = "Increase $label") }
    }
}

@Composable
private fun RepeatButton(onStep: () -> Unit, content: @Composable () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val step by rememberUpdatedState(onStep)
    var repeated = remember { booleanArrayOf(false) }
    LaunchedEffect(pressed) {
        if (!pressed) return@LaunchedEffect
        repeated[0] = false
        delay(400)
        var interval = 120L
        while (true) {
            repeated[0] = true
            step()
            delay(interval)
            interval = (interval * 0.85).toLong().coerceAtLeast(30)
        }
    }
    FilledTonalIconButton(
        onClick = { if (!repeated[0]) step() },
        interactionSource = interaction,
    ) { content() }
}
