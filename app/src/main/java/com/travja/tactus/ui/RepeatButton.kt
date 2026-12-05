package com.travja.tactus.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * A round icon button that steps once when tapped and repeats while held.
 *
 * [onStep] gets 0 for a tap, then 1, 2, 3… for each repeat while held, so callers can
 * speed up (e.g. bigger steps after a while). [interval] gives the pause after repeat n.
 *
 * Handles the touch itself rather than combining a click with a pressed state, so a
 * quick tap always counts, even right after a hold or inside a scrolling sheet.
 */
@Composable
fun RepeatStepButton(
    icon: ImageVector,
    description: String,
    onStep: (repeat: Int) -> Unit,
    size: Dp,
    containerColor: Color,
    contentColor: Color,
    enabled: Boolean = true,
    initialDelayMs: Long = 400,
    interval: (repeat: Int) -> Long = { 100 },
) {
    val step by rememberUpdatedState(onStep)
    val nextInterval by rememberUpdatedState(interval)
    val interaction = remember { MutableInteractionSource() }
    Surface(
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
        modifier = Modifier
            .size(size)
            .alpha(if (enabled) 1f else 0.38f)
            .semantics {
                role = Role.Button
                contentDescription = description
                if (enabled) onClick { step(0); true } else disabled()
            },
    ) {
        Box(
            Modifier
                .indication(interaction, ripple())
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    coroutineScope {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            val press = PressInteraction.Press(down.position)
                            interaction.tryEmit(press)
                            var repeats = 0
                            val repeater = launch {
                                delay(initialDelayMs)
                                while (true) {
                                    step(++repeats)
                                    delay(nextInterval(repeats))
                                }
                            }
                            // Null when the finger slides off or a parent (the sheet) starts scrolling.
                            val up = waitForUpOrCancellation()
                            repeater.cancel()
                            if (up != null) {
                                up.consume()
                                if (repeats == 0) step(0)
                                interaction.tryEmit(PressInteraction.Release(press))
                            } else {
                                interaction.tryEmit(PressInteraction.Cancel(press))
                            }
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = null) }
    }
}
