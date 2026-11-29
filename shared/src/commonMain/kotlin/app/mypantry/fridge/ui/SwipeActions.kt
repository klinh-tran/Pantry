package app.mypantry.fridge.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.mypantry.fridge.domain.PantryEntry
import app.mypantry.fridge.domain.SwipeReveal
import kotlinx.datetime.LocalDate
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Width of the revealed "Use up" + "Delete" buttons. */
private val REVEAL_WIDTH = 184.dp

/**
 * A list row with "Use up" and "Delete" behind it: swipe right to reveal them, then tap one
 * (the swipe itself never does anything; swiping left only closes it). With [swipe] off (Pages
 * view, where swiping turns the page) the row only has the TalkBack actions. TalkBack always gets
 * both as custom actions. Tapping an open row closes it instead of opening the item.
 */
@Composable
fun SwipeActionsRow(
    name: String, motion: Boolean, swipe: Boolean,
    onUseUp: () -> Unit, onDelete: () -> Unit,
    content: @Composable (closeFirst: (() -> Unit) -> Unit, a11y: Modifier) -> Unit,
) {
    val widthPx = with(LocalDensity.current) { REVEAL_WIDTH.toPx() }
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    fun settleTo(target: Float) = scope.launch { if (motion) offset.animateTo(target, tween(200)) else offset.snapTo(target) }
    LaunchedEffect(swipe) { if (!swipe) offset.snapTo(0f) }
    val open = offset.value > 0f
    // On the card's own node (the one TalkBack focuses), not a wrapper, so the actions are offered there.
    val a11y = Modifier.semantics {
        customActions = listOf(
            CustomAccessibilityAction("Use up $name") { onUseUp(); true },
            CustomAccessibilityAction("Delete $name") { onDelete(); true },
        )
    }
    Box {
        if (open) {
            // Behind the row, on the left (revealed by swiping right). Only there while showing, so TalkBack never finds hidden buttons.
            Row(
                Modifier.matchParentSize().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalButton(
                    onClick = { settleTo(0f); onUseUp() },
                    modifier = Modifier.width(88.dp).fillMaxHeight().heightIn(min = 48.dp),
                ) { Text("Use up", fontWeight = FontWeight.Bold, maxLines = 2) }
                Button(
                    onClick = { scope.launch { offset.snapTo(0f) }; onDelete() },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                    modifier = Modifier.width(88.dp).fillMaxHeight().heightIn(min = 48.dp),
                ) { Text("Delete", fontWeight = FontWeight.Bold, maxLines = 2) }
            }
        }
        Box(
            Modifier
                .offset { IntOffset(offset.value.roundToInt(), 0) }
                .then(if (!swipe) Modifier else Modifier.pointerInput(widthPx, motion) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val tracker = VelocityTracker()
                        val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                            // Left on a closed row isn't ours: a parent (or nothing) may use it.
                            if (SwipeReveal.takesDrag(offset.value > 0f, over)) {
                                change.consume()
                                scope.launch { offset.snapTo(SwipeReveal.dragTo(offset.value, over, widthPx)) }
                            }
                        } ?: return@awaitEachGesture
                        tracker.addPosition(start.uptimeMillis, start.position)
                        val done = horizontalDrag(start.id) { change ->
                            tracker.addPosition(change.uptimeMillis, change.position)
                            val dx = change.position.x - change.previousPosition.x
                            change.consume()
                            scope.launch { offset.snapTo(SwipeReveal.dragTo(offset.value, dx, widthPx)) }
                        }
                        val v = if (done) tracker.calculateVelocity().x else 0f
                        settleTo(SwipeReveal.settle(offset.value, widthPx, v))
                    }
                }),
        ) {
            content({ action -> if (offset.value > 0f) settleTo(0f) else action() }, a11y)
        }
    }
}

/** What a list row can do besides editing: "Use up" (poof, streak, undo) and "Delete" (to the bin, undo). */
class RowActions(val motion: Boolean, val onUseUp: (PantryEntry) -> Unit, val onDelete: (PantryEntry) -> Unit)

/** [ItemCard] with the row actions (swipe right when [swipe], TalkBack always), or a plain card without [actions]. */
@Composable
fun ActionItemCard(
    e: PantryEntry, today: LocalDate, onEdit: (PantryEntry) -> Unit, onDelta: (PantryEntry, Double) -> Unit,
    actions: RowActions?, swipe: Boolean = true,
) {
    if (actions == null) {
        ItemCard(e, today, onClick = { onEdit(e) }, onDelta = { onDelta(e, it) })
        return
    }
    SwipeActionsRow(e.product.name, actions.motion, swipe, onUseUp = { actions.onUseUp(e) }, onDelete = { actions.onDelete(e) }) { closeFirst, a11y ->
        ItemCard(e, today, onClick = { closeFirst { onEdit(e) } }, onDelta = { onDelta(e, it) }, modifier = a11y)
    }
}

/**
 * "Used up?" after the minus took an item to 0. Remove = to Recently deleted (with Undo), Keep at 0
 * = leave it (to remember to buy more), Cancel (or Back) = put back the amount it had.
 */
@Composable
fun UsedUpDialog(name: String, onRemove: () -> Unit, onKeep: () -> Unit, onCancel: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Used up?") },
        text = { Text("${name.ifBlank { "This item" }} is at 0. Remove it, or keep it at 0 as a reminder to buy more.") },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = onRemove) { Text("Remove", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = {
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.End) {
                androidx.compose.material3.TextButton(onClick = onCancel) { Text("Cancel") }
                androidx.compose.material3.TextButton(onClick = onKeep) { Text("Keep at 0") }
            }
        },
    )
}
