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
import com.travja.tactus.flash.TorchSettings
import androidx.compose.material3.HorizontalDivider
import com.travja.tactus.haptics.VibrationSettings
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FlashSheet(
    settings: FlashSettings,
    onChange: (FlashSettings) -> Unit,
    torch: TorchSettings,
    torchAvailable: Boolean,
    torchCanDim: Boolean,
    onTorchChange: (TorchSettings) -> Unit,
    vibration: VibrationSettings,
    vibrationAvailable: Boolean,
    vibrationCanVary: Boolean,
    onVibrationChange: (VibrationSettings) -> Unit,
    onDismiss: () -> Unit,
) {
    // A transparent scrim keeps the screen behind visible, so you can watch the flash while calibrating.
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        scrimColor = androidx.compose.ui.graphics.Color.Transparent,
    ) {
        FlashContent(
            settings, onChange, torch, torchAvailable, torchCanDim, onTorchChange,
            vibration, vibrationAvailable, vibrationCanVary, onVibrationChange,
        )
    }
}

@Composable
fun FlashContent(
    settings: FlashSettings,
    onChange: (FlashSettings) -> Unit,
    torch: TorchSettings = TorchSettings(),
    torchAvailable: Boolean = false,
    torchCanDim: Boolean = false,
    onTorchChange: (TorchSettings) -> Unit = {},
    vibration: VibrationSettings = VibrationSettings(),
    vibrationAvailable: Boolean = true,
    vibrationCanVary: Boolean = true,
    onVibrationChange: (VibrationSettings) -> Unit = {},
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Flash & vibration", style = MaterialTheme.typography.titleLarge)

        Text("Screen", style = MaterialTheme.typography.titleMedium)
        Segmented(FlashMode.entries, settings.mode, { it.label }) { onChange(settings.copy(mode = it)) }

        val on = settings.mode != FlashMode.OFF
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

        LabeledSlider(
            label = "Length",
            value = settings.lengthMs.toFloat(),
            range = FlashSettings.MIN_LENGTH_MS.toFloat()..FlashSettings.MAX_LENGTH_MS.toFloat(),
            valueText = "${settings.lengthMs} ms",
            enabled = on,
        ) { onChange(settings.copy(lengthMs = (it / 10).roundToInt() * 10)) }

        OffsetSlider(
            ms = settings.offsetMs,
            max = FlashSettings.MAX_OFFSET_MS,
            help = "Start the metronome and slide until the flash and the beat highlight line up with " +
                "the click. Bluetooth headphones usually need it later.",
        ) { onChange(settings.copy(offsetMs = it)) }

        HorizontalDivider(Modifier.padding(vertical = 8.dp))

        Text("Camera flash", style = MaterialTheme.typography.titleMedium)
        if (!torchAvailable) {
            Text(
                "This device has no camera flash.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Segmented(TorchSettings.MODES, torch.mode, { it.label }) { onTorchChange(torch.copy(mode = it)) }
            val torchOn = torch.mode != FlashMode.OFF
            if (torchCanDim) {
                LabeledSlider(
                    label = "Brightness",
                    value = torch.strength,
                    range = 0.1f..1f,
                    valueText = "${(torch.strength * 100).roundToInt()}%",
                    enabled = torchOn,
                ) { onTorchChange(torch.copy(strength = it)) }
            }
            OffsetSlider(
                ms = torch.offsetMs,
                max = TorchSettings.MAX_OFFSET_MS,
                enabled = torchOn,
                help = "The flash LED takes a moment to light, and phones differ, so it has its own " +
                    "timing. Point it at a wall to compare with the click.",
            ) { onTorchChange(torch.copy(offsetMs = it)) }
        }

        HorizontalDivider(Modifier.padding(vertical = 8.dp))

        Text("Vibration", style = MaterialTheme.typography.titleMedium)
        if (!vibrationAvailable) {
            Text(
                "This device can't vibrate.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Text(
                "Feel the beat when the click is hard to hear. The first beat of each measure buzzes harder.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Segmented(VibrationSettings.MODES, vibration.mode, { it.label }) { onVibrationChange(vibration.copy(mode = it)) }
            if (vibrationCanVary) {
                LabeledSlider(
                    label = "Strength",
                    value = vibration.strength,
                    range = 0.1f..1f,
                    valueText = "${(vibration.strength * 100).roundToInt()}%",
                    enabled = vibration.mode != FlashMode.OFF,
                ) { onVibrationChange(vibration.copy(strength = it)) }
            }
        }
    }
}

@Composable
private fun OffsetSlider(ms: Int, max: Int, help: String, enabled: Boolean = true, onChange: (Int) -> Unit) {
    Text(help, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    LabeledSlider(
        label = "Timing",
        value = ms.toFloat(),
        range = -max.toFloat()..max.toFloat(),
        valueText = if (ms > 0) "+$ms ms" else "$ms ms",
        enabled = enabled,
    ) { onChange((it / 5).roundToInt() * 5) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("← Earlier", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        TextButton(onClick = { onChange(0) }, enabled = enabled && ms != 0) { Text("Reset") }
        Text(
            "Later →",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f),
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
        )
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
                "Flash makes the screen or the camera light blink in time with the beat, up to several " +
                    "times per second. Rapidly flashing light can trigger seizures in people with " +
                    "photosensitive epilepsy and cause discomfort for others.\n\nDon't use it if you or " +
                    "anyone who can see it may be affected. The Border style and lower brightness are gentler, " +
                    "and never point the camera flash at someone's eyes."
            )
        },
        confirmButton = { TextButton(onClick = onAccept) { Text("Turn on flash") } },
        dismissButton = { TextButton(onClick = onDecline) { Text("Cancel") } },
    )
}
