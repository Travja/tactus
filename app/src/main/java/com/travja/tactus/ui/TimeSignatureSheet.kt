package com.travja.tactus.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.travja.tactus.rhythm.Groupings
import com.travja.tactus.rhythm.Notation
import com.travja.tactus.rhythm.Rhythm

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TimeSignatureSheet(
    rhythm: Rhythm,
    onTimeSignature: (numerator: Int, unit: Int) -> Unit,
    onGrouping: (List<Int>) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        TimeSignatureContent(rhythm, onTimeSignature, onGrouping)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TimeSignatureContent(
    rhythm: Rhythm,
    onTimeSignature: (numerator: Int, unit: Int) -> Unit,
    onGrouping: (List<Int>) -> Unit,
) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Time signature", style = MaterialTheme.typography.titleLarge)

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Groupings.presets.forEach { p ->
                    FilterChip(
                        selected = rhythm.numerator == p.numerator && rhythm.unit == p.unit,
                        onClick = { onTimeSignature(p.numerator, p.unit) },
                        label = { Text(p.label) },
                    )
                }
            }

            Text("Custom", style = MaterialTheme.typography.titleMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilledTonalButton(
                    onClick = { onTimeSignature(rhythm.numerator - 1, rhythm.unit) },
                    enabled = rhythm.numerator > 1,
                ) { Icon(TactusIcons.Remove, contentDescription = "Fewer beats") }
                Text(
                    "${rhythm.numerator}",
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                FilledTonalButton(
                    onClick = { onTimeSignature(rhythm.numerator + 1, rhythm.unit) },
                    enabled = rhythm.numerator < MAX_NUMERATOR,
                ) { Icon(TactusIcons.Add, contentDescription = "More beats") }
                Text(" / ", style = MaterialTheme.typography.headlineMedium)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(2, 4, 8, 16).forEach { u ->
                    FilterChip(
                        selected = rhythm.unit == u,
                        onClick = { onTimeSignature(rhythm.numerator, u) },
                        label = { Text("$u") },
                    )
                }
            }

            val options = Groupings.options(rhythm.numerator, rhythm.unit)
            if (options.size > 1) {
                Text("Beat grouping", style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    options.forEach { g ->
                        FilterChip(
                            selected = rhythm.groups == g,
                            onClick = { onGrouping(g) },
                            label = { Text(Notation.groupingLabel(g)) },
                        )
                    }
                }
            }
        }
    }

private const val MAX_NUMERATOR = 16
