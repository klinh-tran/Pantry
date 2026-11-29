package app.mypantry.fridge.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import app.mypantry.fridge.domain.SwipeAway
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Lets [content] be swiped away left or right ([SwipeAway] decides), then calls [onDismiss]. It
 * slides back if not swiped far enough. Swiping only hides: it never presses a button inside.
 * [content] gets a modifier for its main node with a TalkBack "Dismiss" action. Use one per
 * message, keyed by the message, so a new one starts in place.
 */
@Composable
fun SwipeToDismiss(
    motion: Boolean, onDismiss: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    content: @Composable (a11y: Modifier) -> Unit,
) {
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var width by remember { mutableIntStateOf(0) }
    val dismiss by rememberUpdatedState(onDismiss)
    val a11y = if (!enabled) Modifier else Modifier.semantics {
        customActions = listOf(CustomAccessibilityAction("Dismiss") { dismiss(); true })
    }
    Box(
        modifier
            .onSizeChanged { width = it.width }
            .offset { IntOffset(offset.value.roundToInt(), 0) }
            .graphicsLayer { if (width > 0) alpha = 1f - 0.7f * (abs(offset.value) / width).coerceIn(0f, 1f) }
            .draggable(
                rememberDraggableState { d -> scope.launch { offset.snapTo(offset.value + d) } },
                Orientation.Horizontal, enabled = enabled,
                onDragStopped = { v ->
                    val target = SwipeAway.settle(offset.value, width.toFloat(), v)
                    if (motion) offset.animateTo(target, tween(180)) else offset.snapTo(target)
                    if (target != 0f) dismiss()
                },
            ),
    ) { content(a11y) }
}
