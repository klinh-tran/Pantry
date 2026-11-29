package app.mypantry.fridge.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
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

/** Each half of the revealed pill: wide enough for the icon and "Use up" / "Delete" side by side, on one line at the largest label size. */
val SWIPE_BUTTON_WIDTH = 120.dp
/** The line icon in each half, and the space between it and the label. */
val SWIPE_ICON_SIZE = 18.dp
val SWIPE_ICON_GAP = 6.dp
/** Inner padding at each side of a half. */
val SWIPE_HALF_PADDING = 8.dp
private val SWIPE_GAP = 8.dp
/** Width of the revealed pill (both halves), with the gap after it. */
private val REVEAL_WIDTH = SWIPE_BUTTON_WIDTH * 2 + SWIPE_GAP

/** Largest the labels grow with the system font size; beyond it they stay this size so a word never breaks. */
const val SWIPE_LABEL_MAX_SCALE = 1.3f

/** Label size in dp for a font scale: 14 at 100%, growing with the setting up to [SWIPE_LABEL_MAX_SCALE]. */
fun swipeLabelSize(fontScale: Float): Float = 14f * fontScale.coerceIn(1f, SWIPE_LABEL_MAX_SCALE)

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
            Box(Modifier.matchParentSize(), contentAlignment = Alignment.CenterStart) {
                RevealPill(
                    onUseUp = { settleTo(0f); onUseUp() },
                    onDelete = { scope.launch { offset.snapTo(0f) }; onDelete() },
                )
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

/**
 * The two revealed actions as one rounded pill the full height of the row: "Use up" (pale green)
 * and "Delete" (pale red), split by a hairline. Each half is its own button with a line icon and a
 * one-line label side by side; the label grows with the font setting only up to
 * [SWIPE_LABEL_MAX_SCALE], so it never wraps.
 */
@Composable
private fun RevealPill(onUseUp: () -> Unit, onDelete: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(percent = 50)
    Row(
        Modifier.fillMaxHeight().heightIn(min = 48.dp).width(SWIPE_BUTTON_WIDTH * 2)
            .clip(shape).border(1.dp, cs.outlineVariant, shape),
    ) {
        RevealHalf(LineIcons.Check, "Use up", cs.useUpContainer, cs.onUseUpContainer, onUseUp)
        Box(Modifier.width(1.dp).fillMaxHeight().background(cs.outlineVariant)) // hairline
        RevealHalf(LineIcons.Trash, "Delete", cs.errorContainer, cs.onErrorContainer, onDelete)
    }
}

@Composable
private fun RowScope.RevealHalf(icon: ImageVector, label: String, container: Color, content: Color, onClick: () -> Unit) {
    val size = swipeLabelSize(LocalDensity.current.fontScale)
    Row(
        Modifier.weight(1f).fillMaxHeight().background(container)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = SWIPE_HALF_PADDING),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        // Decorative: the label beside it says what it does.
        Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(SWIPE_ICON_SIZE))
        Spacer(Modifier.width(SWIPE_ICON_GAP))
        Text(
            label, color = content, fontSize = iconTextSize(size.dp), lineHeight = iconTextSize((size * 1.2f).dp),
            fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Clip,
        )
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
