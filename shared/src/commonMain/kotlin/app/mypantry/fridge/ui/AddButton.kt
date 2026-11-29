package app.mypantry.fridge.ui

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** Sizes of the round add button and the space the screens leave for it (checked by AddButtonTest). */
object AddButtonSpace {
    /** The round button: Material's standard FAB, above the 48 dp touch minimum. Text-free, so it never grows with font size. */
    const val SIZE_DP = 56
    /** Scaffold's gap between the button and the bottom bar / screen edge. */
    const val MARGIN_DP = 16
    /** Bottom padding of the Pantry and Eat soon lists: the last card scrolls clear of the button. */
    const val LIST_BOTTOM_DP = 96
    /** Bottom padding of the Pages arrows and dots row. */
    const val PAGES_BOTTOM_DP = 88
    /** TalkBack label (the button has no text). */
    const val LABEL = "Add item"
}

/** The round "+" button that opens the Add flow. Theme colours (primary container), line-style plus, read as "Add item". */
@Composable
fun AddButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    FloatingActionButton(
        onClick = onClick, shape = CircleShape,
        modifier = modifier.size(AddButtonSpace.SIZE_DP.dp).semantics { contentDescription = AddButtonSpace.LABEL; role = Role.Button },
    ) {
        Icon(LineIcons.Plus, contentDescription = null, modifier = Modifier.size(26.dp))
    }
}
