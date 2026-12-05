package com.travja.tactus.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.travja.tactus.audio.Accent
import com.travja.tactus.rhythm.Rhythm
import com.travja.tactus.rhythm.tempoName
import com.travja.tactus.ui.theme.Outfit
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The tempo dial: a ring with one segment per beat around the tempo. The sounding beat
 * lights up and a dot sweeps around the measure. Drag around the ring to change tempo.
 *
 * [measurePosition] (0..1, or negative when stopped) and [glow] are read only while
 * drawing, so they can change every frame without recomposing.
 */
@Composable
fun TempoDial(
    bpm: Int,
    rhythm: Rhythm,
    activePulse: Int,
    measurePosition: () -> Float,
    glow: () -> Float,
    onBpmChange: ((Int) -> Unit)?,
    modifier: Modifier = Modifier,
    silent: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val currentBpm by rememberUpdatedState(bpm)
    val onChange by rememberUpdatedState(onBpmChange)

    // Beat segments as fractions of the measure.
    val segments = remember(rhythm) {
        val beatLengths = rhythm.groups.map { it.toDouble() / rhythm.tempoUnits }
        val total = beatLengths.sum()
        var start = 0.0
        beatLengths.map { len -> (start / total to (start + len) / total).also { start += len } }
    }
    val pulseMarks = remember(rhythm) {
        val pulses = rhythm.pulses()
        val total = pulses.sumOf { it.duration }
        var t = 0.0
        pulses.map { p -> (t / total to p).also { t += p.duration } }
    }
    val beats = remember(rhythm) { rhythm.pulseBeats() }
    val activeBeat = beats.getOrNull(activePulse) ?: -1

    val dragModifier = if (onBpmChange == null) Modifier else Modifier.pointerInput(Unit) {
        var accumulated = 0f
        var lastAngle = 0f
        var startBpm = 0
        detectDragGestures(
            onDragStart = { p ->
                lastAngle = angleOf(p, size.width / 2f, size.height / 2f)
                accumulated = 0f
                startBpm = currentBpm
            },
        ) { change, _ ->
            val a = angleOf(change.position, size.width / 2f, size.height / 2f)
            var d = a - lastAngle
            if (d > 180) d -= 360
            if (d < -180) d += 360
            lastAngle = a
            accumulated += d
            val next = startBpm + (accumulated / DEGREES_PER_BPM).roundToInt()
            if (next != currentBpm) {
                if (next / 5 != currentBpm / 5) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onChange?.invoke(next)
            }
        }
    }

    Box(modifier.then(dragModifier), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = size.minDimension * 0.045f
            val radius = size.minDimension / 2 - stroke * 1.6f
            val c = Offset(size.width / 2, size.height / 2)
            val arcTopLeft = Offset(c.x - radius, c.y - radius)
            val arcSize = Size(radius * 2, radius * 2)

            // Soft glow behind the dial that swells on each beat.
            val g = glow()
            drawCircle(
                Brush.radialGradient(
                    listOf(scheme.primary.copy(alpha = 0.10f + 0.16f * g), Color.Transparent),
                    center = c, radius = radius * 1.25f,
                ),
                radius = radius * 1.25f, center = c,
            )

            // Beat segments.
            val gapDeg = if (segments.size > 1) min(8f, 120f / segments.size) else 0f
            segments.forEachIndexed { i, (from, to) ->
                val accent = rhythm.effectiveAccents()[beats.indexOf(i)]
                val base = if (accent == Accent.STRONG) scheme.tertiary else scheme.primary
                val active = i == activeBeat
                val start = -90f + from.toFloat() * 360f + gapDeg / 2
                val sweep = (to - from).toFloat() * 360f - gapDeg
                if (active) {
                    drawArc(base.copy(alpha = 0.25f), start, sweep, false, arcTopLeft, arcSize,
                        style = Stroke(stroke * 2.2f, cap = StrokeCap.Round))
                }
                drawArc(
                    // Inactive beats share one neutral tone; the sounding beat shows its accent color.
                    color = when {
                        accent == Accent.MUTE -> scheme.outlineVariant.copy(alpha = 0.5f)
                        active -> base
                        else -> scheme.surfaceContainerHighest
                    },
                    startAngle = start, sweepAngle = sweep, useCenter = false,
                    topLeft = arcTopLeft, size = arcSize,
                    style = Stroke(if (active) stroke * 1.25f else stroke, cap = StrokeCap.Round),
                )
            }

            // Amber marker at the top of the measure.
            drawCircle(scheme.tertiary, stroke * 0.3f, Offset(c.x, c.y - radius + stroke * 1.9f))

            // Tick for every pulse just inside the ring.
            val tickR = radius - stroke * 1.9f
            pulseMarks.forEach { (at, p) ->
                val ang = (-90f + at.toFloat() * 360f) * PI.toFloat() / 180f
                val pos = Offset(c.x + tickR * cos(ang), c.y + tickR * sin(ang))
                val r = when {
                    p.accent == Accent.MUTE -> 0f
                    p.isBeatStart -> stroke * 0.22f
                    else -> stroke * 0.14f
                }
                if (r > 0 && at > 0.0) drawCircle(scheme.onSurfaceVariant.copy(alpha = 0.55f), r, pos)
            }

            // Sweeping position dot.
            val m = measurePosition()
            if (m >= 0f) {
                val ang = (-90f + m * 360f) * PI.toFloat() / 180f
                val pos = Offset(c.x + radius * cos(ang), c.y + radius * sin(ang))
                drawCircle(scheme.onSurface.copy(alpha = 0.25f), stroke * 0.95f, pos)
                drawCircle(scheme.onSurface, stroke * 0.55f, pos)
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "${rhythm.tempoNoteLabel} =",
                style = MaterialTheme.typography.titleLarge,
                color = scheme.onSurfaceVariant,
            )
            Text(
                bpm.toString(),
                fontFamily = Outfit,
                fontWeight = FontWeight.Bold,
                fontSize = 88.sp,
                lineHeight = 88.sp,
                textAlign = TextAlign.Center,
            )
            Text(
                if (silent) "SILENT · KEEP GOING" else tempoName(bpm).uppercase(),
                style = MaterialTheme.typography.labelLarge,
                letterSpacing = 3.sp,
                color = if (silent) scheme.tertiary else scheme.primary,
            )
        }
    }
}

/** Degrees clockwise from 12 o'clock. */
private fun angleOf(p: Offset, cx: Float, cy: Float): Float =
    (atan2(p.y - cy, p.x - cx) * 180f / PI.toFloat() + 90f + 360f) % 360f

/** Dragging this many degrees around the dial changes the tempo by 1 BPM. */
private const val DEGREES_PER_BPM = 3f
