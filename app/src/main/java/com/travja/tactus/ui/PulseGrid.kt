package com.travja.tactus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.travja.tactus.audio.Accent
import com.travja.tactus.rhythm.Rhythm

/**
 * One bar per pulse, grouped by beat. Bar height shows the accent; tap a bar to change it,
 * long-press it to change its sound.
 * The beat currently sounding gets a highlighted background, the pulse a full-strength color.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PulseGrid(
    rhythm: Rhythm,
    activePulse: Int,
    onTapPulse: (Int) -> Unit,
    onLongPressPulse: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val accents = rhythm.effectiveAccents()
    val beats = rhythm.pulseBeats()
    val activeBeat = beats.getOrNull(activePulse) ?: -1
    // Shrink bars as pulses increase so a typical measure fits on one or two even rows.
    val barWidth = when {
        accents.size > 16 -> 9.dp
        accents.size > 10 -> 13.dp
        else -> 18.dp
    }
    val barGap = if (accents.size > 16) 3.dp else 4.dp

    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        var index = 0
        rhythm.groups.indices.forEach { beat ->
            val count = beats.count { it == beat }
            val first = index
            index += count
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (beat == activeBeat) MaterialTheme.colorScheme.surfaceContainerHighest
                        else MaterialTheme.colorScheme.surfaceContainerLow
                    )
                    .padding(horizontal = 8.dp, vertical = 8.dp)
                    .height(56.dp),
                horizontalArrangement = Arrangement.spacedBy(barGap),
                verticalAlignment = Alignment.Bottom,
            ) {
                for (i in first until first + count) {
                    PulseBar(
                        accent = accents[i],
                        active = i == activePulse,
                        width = barWidth,
                        onClick = { onTapPulse(i) },
                        onLongClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onLongPressPulse(i)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun PulseBar(
    accent: Accent,
    active: Boolean,
    width: Dp,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val base = if (accent == Accent.STRONG) scheme.tertiary else scheme.primary
    // Amber fades to brown when translucent, so accents stay more opaque than other bars.
    val color = base.copy(alpha = if (active) 1f else if (accent == Accent.STRONG) 0.7f else 0.4f)
    val fraction = when (accent) {
        Accent.STRONG -> 1f
        Accent.NORMAL -> 0.68f
        Accent.SOFT -> 0.4f
        Accent.MUTE -> 0.16f
    }
    // The tap target is the full height, not just the visible bar.
    Box(
        modifier = Modifier.width(width).fillMaxHeight().combinedClickable(onClick = onClick, onLongClick = onLongClick),
        contentAlignment = Alignment.BottomCenter,
    ) {
        val shape = RoundedCornerShape(50)
        val bar = Modifier.fillMaxWidth().fillMaxHeight(fraction).clip(shape)
        if (accent == Accent.MUTE) {
            Box(bar.border(1.5.dp, color, shape))
        } else {
            Box(bar.background(color))
        }
    }
}
