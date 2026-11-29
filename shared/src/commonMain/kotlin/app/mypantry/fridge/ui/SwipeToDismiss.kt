package app.mypantry.fridge.ui

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import app.mypantry.fridge.domain.SwipeSession
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Lets [content] be swiped away left or right ([SwipeSession] decides), then calls [onDismiss].
 * Every gesture ends settled: back in the centre (not far enough, cancelled, finger lifted mid-way)
 * or off-screen and dismissed (dismissal runs even if the exit animation is interrupted). Swiping
 * only hides: it never presses a button inside. [onHold]/[onRelease] let a timer pause while a
 * finger is on it. Belongs to [messageId]: a new message always starts centred. [content] gets a
 * modifier for its main node with a TalkBack "Dismiss" action.
 */
@Composable
fun SwipeToDismiss(
    messageId: Any, motion: Boolean, onDismiss: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    onHold: () -> Unit = {}, onRelease: () -> Unit = {},
    content: @Composable (a11y: Modifier) -> Unit,
) {
    var stored by remember { mutableStateOf(SwipeSession(messageId)) }
    val session = stored.forMessage(messageId)
    if (session !== stored) stored = session
    var width by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val dismiss by rememberUpdatedState(onDismiss)
    val hold by rememberUpdatedState(onHold)
    val release by rememberUpdatedState(onRelease)
    val motionNow by rememberUpdatedState(motion)
    val settleJob = remember { arrayOfNulls<Job>(1) }

    fun settle(next: SwipeSession) {
        stored = next
        settleJob[0]?.cancel()
        if (next.phase != SwipeSession.Phase.Settling && !next.leaving) return
        val id = next.messageId
        settleJob[0] = scope.launch {
            try {
                if (motionNow) animate(stored.offset, next.target, animationSpec = tween(180)) { v, _ ->
                    if (stored.messageId == id) stored = stored.at(v)
                }
            } finally {
                // Always lands exactly on its target, even when interrupted; leaving always clears the message.
                if (stored.messageId == id) stored = stored.settled()
                if (next.leaving) dismiss()
            }
        }
    }

    val a11y = if (!enabled) Modifier else Modifier.semantics {
        customActions = listOf(CustomAccessibilityAction("Dismiss") { dismiss(); true })
    }
    Box(
        modifier
            .onSizeChanged { width = it.width }
            // On the unmoved box (before .offset), so finger positions aren't skewed by the bar moving.
            .pointerInput(enabled, messageId) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (stored.leaving) return@awaitEachGesture
                    settleJob[0]?.cancel() // caught mid-way back: carry on from here
                    val tracker = VelocityTracker().apply { addPointerInputChange(down) }
                    var dragging = false
                    var lifted = false
                    var slop = 0f
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) { lifted = true; break }
                            if (event.changes.count { it.pressed } > 1) break // a second finger cancels
                            val dx = change.positionChange().x
                            tracker.addPointerInputChange(change)
                            if (!dragging) {
                                slop += dx
                                if (abs(slop) > viewConfiguration.touchSlop) { dragging = true; hold() }
                            }
                            if (dragging) {
                                stored = stored.drag(dx, width.toFloat())
                                change.consume()
                            }
                        }
                    } finally {
                        // Every way out settles it: lifted → the threshold decides; cancelled → back to the centre.
                        if (dragging) {
                            settle(if (lifted) stored.release(width.toFloat(), tracker.calculateVelocity().x) else stored.cancel())
                            release()
                        } else if (stored.offset != 0f && !stored.leaving) settle(stored.cancel())
                    }
                }
            }
            .offset { IntOffset(stored.forMessage(messageId).offset.roundToInt(), 0) }
            .graphicsLayer {
                val o = stored.forMessage(messageId).offset
                if (width > 0) alpha = 1f - 0.7f * (abs(o) / width).coerceIn(0f, 1f)
            },
    ) { content(a11y) }
}
