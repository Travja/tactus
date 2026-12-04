package com.travja.tactus.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.sin
import kotlin.random.Random

/** "You did it!" card over a burst of confetti. */
@Composable
fun Celebration(goalBpm: Int, onKeepGoing: () -> Unit, onEnd: () -> Unit, seconds: Float? = null) {
    Box(Modifier.fillMaxSize()) {
        Confetti(Modifier.fillMaxSize(), fixedTime = seconds)
        Card(
            modifier = Modifier.align(Alignment.Center).padding(32.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
        ) {
            Column(
                Modifier.padding(horizontal = 28.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("🎉", fontSize = 48.sp)
                Text("You did it!", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(
                    "You reached your goal of $goalBpm BPM. It'll keep going at $goalBpm until you stop.",
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
                Row {
                    TextButton(onClick = onEnd) { Text("End practice") }
                    TextButton(onClick = onKeepGoing) { Text("Keep going") }
                }
            }
        }
    }
}

private class Particle(
    val x: Float, val y: Float, val vx: Float, val vy: Float,
    val spin: Float, val wobble: Float, val w: Float, val h: Float, val color: Color,
)

private val confettiColors = listOf(
    Color(0xFFFFC24A), Color(0xFFFF6B8B), Color(0xFF7CE3B1), Color(0xFF7FB2FF), Color(0xFFD9A6FF), Color.White,
)

/**
 * Confetti falling from above the screen. Positions are in fractions of the screen so the
 * particles are generated once regardless of size. [fixedTime] freezes it (for screenshots).
 */
@Composable
fun Confetti(modifier: Modifier = Modifier, count: Int = 160, durationSec: Float = 4.5f, fixedTime: Float? = null) {
    val particles = remember {
        val r = Random(7)
        List(count) {
            Particle(
                x = r.nextFloat(), y = -r.nextFloat() * 0.6f,
                vx = (r.nextFloat() - 0.5f) * 0.25f, vy = 0.25f + r.nextFloat() * 0.3f,
                spin = (r.nextFloat() - 0.5f) * 720f, wobble = r.nextFloat() * 6f,
                w = 6f + r.nextFloat() * 6f, h = 3f + r.nextFloat() * 4f,
                color = confettiColors[r.nextInt(confettiColors.size)],
            )
        }
    }
    var t by remember { mutableFloatStateOf(fixedTime ?: 0f) }
    if (fixedTime == null) {
        LaunchedEffect(Unit) {
            val start = withFrameNanos { it }
            while (t < durationSec) {
                withFrameNanos { now -> t = (now - start) / 1e9f }
            }
        }
    }
    Canvas(modifier) {
        val fade = ((durationSec - t) / 1f).coerceIn(0f, 1f)
        if (fade <= 0f) return@Canvas
        val d = density
        for (p in particles) {
            val x = (p.x + p.vx * t + 0.02f * sin(t * p.wobble)) * size.width
            val y = (p.y + p.vy * t + 0.06f * t * t) * size.height // a little gravity
            if (y < -20 || y > size.height + 20) continue
            rotate(p.spin * t, pivot = Offset(x, y)) {
                drawRect(
                    color = p.color.copy(alpha = fade),
                    topLeft = Offset(x - p.w * d / 2, y - p.h * d / 2),
                    size = Size(p.w * d, p.h * d),
                )
            }
        }
    }
}
