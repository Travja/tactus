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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.travja.tactus.audio.Accent
import com.travja.tactus.sound.LayerSound
import com.travja.tactus.sound.Pitch
import com.travja.tactus.sound.SoundSettings
import com.travja.tactus.sound.SoundType
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SoundSheet(
    settings: SoundSettings,
    onChange: (Accent, LayerSound) -> Unit,
    onPreview: (Accent) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        SoundContent(settings, onChange, onPreview)
    }
}

private val layers = listOf(
    Triple(Accent.STRONG, "Accent", "Downbeats, and any pulse you set to strong"),
    Triple(Accent.NORMAL, "Normal", "Beats"),
    Triple(Accent.SOFT, "Soft", "Subdivisions"),
)

@Composable
fun SoundContent(
    settings: SoundSettings,
    onChange: (Accent, LayerSound) -> Unit,
    onPreview: (Accent) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Sounds", style = MaterialTheme.typography.titleLarge)
        layers.forEachIndexed { i, (accent, title, subtitle) ->
            if (i > 0) HorizontalDivider()
            LayerEditor(
                title = title,
                subtitle = subtitle,
                layer = settings.forAccent(accent)!!,
                onChange = { onChange(accent, it) },
                onPreview = { onPreview(accent) },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LayerEditor(
    title: String,
    subtitle: String,
    layer: LayerSound,
    onChange: (LayerSound) -> Unit,
    onPreview: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoundType.entries.forEach { type ->
                FilterChip(
                    selected = layer.type == type,
                    onClick = { onChange(layer.copy(type = type)); onPreview() },
                    label = { Text(type.label) },
                )
            }
        }
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            Pitch.entries.forEachIndexed { i, pitch ->
                SegmentedButton(
                    selected = layer.pitch == pitch,
                    onClick = { onChange(layer.copy(pitch = pitch)); onPreview() },
                    shape = SegmentedButtonDefaults.itemShape(i, Pitch.entries.size),
                    icon = {},
                ) { Text(pitch.label) }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Volume", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(end = 12.dp))
            Slider(
                value = layer.volume,
                onValueChange = { onChange(layer.copy(volume = it)) },
                onValueChangeFinished = onPreview,
                modifier = Modifier.weight(1f),
            )
            Text(
                "${(layer.volume * 100).roundToInt()}%",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
    }
}
