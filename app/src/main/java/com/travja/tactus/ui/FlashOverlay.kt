package com.travja.tactus.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.travja.tactus.audio.Accent
import com.travja.tactus.flash.FlashStyle

/** Flash colors by accent level. */
fun flashColor(accent: Accent?): Color = when (accent) {
    Accent.STRONG -> Color(0xFFFFC24A) // amber
    Accent.SOFT -> Color(0xFF9DB8FF)   // soft blue
    else -> Color.White
}

/**
 * Draws the screen flash. [strength] and [accent] are read only while drawing, so a flash
 * fading every frame redraws this layer without recomposing the screen.
 */
@Composable
fun FlashOverlay(
    style: FlashStyle,
    brightness: Float,
    strength: () -> Float,
    accent: () -> Accent?,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier.fillMaxSize().drawBehind {
            val s = strength()
            if (s <= 0f) return@drawBehind
            val color = flashColor(accent()).copy(alpha = (s * brightness).coerceIn(0f, 1f))
            when (style) {
                FlashStyle.FULL -> drawRect(color)
                FlashStyle.BORDER -> {
                    val w = 28.dp.toPx()
                    drawRect(color, topLeft = Offset(w / 2, w / 2), size = Size(size.width - w, size.height - w), style = Stroke(w))
                }
            }
        }
    )
}
