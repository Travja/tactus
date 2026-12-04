package com.travja.tactus.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.travja.tactus.flash.FlashMode
import com.travja.tactus.flash.FlashSettings
import com.travja.tactus.flash.FlashStyle
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FlashSheet(settings: FlashSettings, onChange: (FlashSettings) -> Unit, onDismiss: () -> Unit) {
    // A transparent scrim keeps the screen behind visible, so you can watch the flash while calibrating.
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        scrimColor = androidx.compose.ui.graphics.Color.Transparent,
    ) {
        FlashContent(settings, onChange)
    }
}

@Composable
fun FlashContent(settings: FlashSettings, onChange: (FlashSettings) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Screen flash", style = MaterialTheme.typography.titleLarge)

        Text("Flash on", style = MaterialTheme.typography.titleMedium)
        Segmented(FlashMode.entries, settings.mode, { it.label }) { onChange(settings.copy(mode = it)) }

        val on = settings.mode != FlashMode.OFF
        Text("Style", style = MaterialTheme.typography.titleMedium)
        Segmented(FlashStyle.entries, settings.style, { it.label }, enabled = on) {
            onChange(settings.copy(style = it))
        }

        LabeledSlider(
            label = "Brightness",
            value = settings.brightness,
            range = 0.2f..1f,
            valueText = "${(settings.brightness * 100).roundToInt()}%",
            enabled = on,
        ) { onChange(settings.copy(brightness = it)) }

        Text("Timing", style = MaterialTheme.typography.titleMedium)
        Text(
            "Start the metronome and slide until the flash and the beat highlight line up with " +
                "the click. Bluetooth headphones usually need it later.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val ms = settings.offsetMs
        LabeledSlider(
            label = "Offset",
            value = ms.toFloat(),
            range = -FlashSettings.MAX_OFFSET_MS.toFloat()..FlashSettings.MAX_OFFSET_MS.toFloat(),
            valueText = when {
                ms > 0 -> "+$ms ms"
                else -> "$ms ms"
            },
        ) { onChange(settings.copy(offsetMs = (it / 5).roundToInt() * 5)) }
        Row(Modifier.fillMaxWidth()) {
            Text("← Earlier", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            TextButton(onClick = { onChange(settings.copy(offsetMs = 0)) }, enabled = ms != 0) { Text("Reset") }
            Text(
                "Later →",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
                textAlign = androidx.compose.ui.text.style.TextAlign.End,
            )
        }
    }
}

@Composable
private fun <T> Segmented(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    enabled: Boolean = true,
    onSelect: (T) -> Unit,
) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { i, o ->
            SegmentedButton(
                selected = o == selected,
                onClick = { onSelect(o) },
                shape = SegmentedButtonDefaults.itemShape(i, options.size),
                enabled = enabled,
                icon = {},
            ) { Text(label(o), maxLines = 1) }
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueText: String,
    enabled: Boolean = true,
    onChange: (Float) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(84.dp))
        Slider(value = value, onValueChange = onChange, valueRange = range, enabled = enabled, modifier = Modifier.weight(1f))
        Text(
            valueText,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.width(72.dp).padding(start = 12.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
        )
    }
}

@Composable
fun FlashWarningDialog(onAccept: () -> Unit, onDecline: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDecline,
        title = { Text("Flashing lights") },
        text = {
            Text(
                "Screen flash makes the screen blink in time with the beat, up to several times per " +
                    "second. Rapidly flashing light can trigger seizures in people with photosensitive " +
                    "epilepsy and cause discomfort for others.\n\nDon't use it if you or anyone who can " +
                    "see the screen may be affected. The Border style and lower brightness are gentler."
            )
        },
        confirmButton = { TextButton(onClick = onAccept) { Text("Turn on flash") } },
        dismissButton = { TextButton(onClick = onDecline) { Text("Cancel") } },
    )
}
