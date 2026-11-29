package app.mypantry.fridge.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** "Used up Milk. Undo", shown for a few seconds after "Use up" (the view model times it). */
@Composable
fun UndoBar(
    undo: UndoUi, motion: Boolean, onUndo: () -> Unit, onHide: () -> Unit,
    onHold: () -> Unit = {}, onRelease: () -> Unit = {},
) = androidx.compose.runtime.key(undo.id) {
    // Safety net: whatever the timer and gestures do, the bar never stays longer than this.
    androidx.compose.runtime.LaunchedEffect(Unit) { kotlinx.coroutines.delay(app.mypantry.fridge.domain.MessageTimer.MAX_MS); onHide() }
    // A message only (e.g. "Everything is already in its place."): no Undo button.
    // Swiping it away only hides it (and ends its undo window); a new message replaces it, never queues.
    val cs = MaterialTheme.colorScheme
    SwipeToDismiss(undo.id, motion, onHide, onHold = onHold, onRelease = onRelease) { a11y ->
    Snackbar(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }.then(a11y),
        shape = RoundedCornerShape(18.dp),
        containerColor = cs.inverseSurface,
        contentColor = cs.inverseOnSurface,
        action = if (!undo.canUndo) null else ({
            TextButton(onClick = onUndo) { Text("Undo", fontWeight = FontWeight.ExtraBold, color = cs.primaryContainer) }
        }),
    ) { Text(undo.text, fontWeight = FontWeight.SemiBold) }
    }
}
