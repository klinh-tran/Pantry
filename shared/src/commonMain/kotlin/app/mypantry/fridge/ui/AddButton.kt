package app.mypantry.fridge.ui

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** The round add button in the top bar, next to the settings gear (checked by AddButtonTest). */
object AddButtonSpace {
    /** Round, 48 dp: the touch minimum, and it fits the 64 dp top bar. Text-free, so it never grows with font size. */
    const val SIZE_DP = 48
    /** Bottom padding of the Pantry and Eat soon lists: nothing floats over them any more. */
    const val LIST_BOTTOM_DP = 16
    /** Gap between the Pages arrows and dots row and the bottom tabs. */
    const val PAGES_BOTTOM_DP = 8
    /** TalkBack label (the button has no text). */
    const val LABEL = "Add items"
}

/**
 * The round "+" that opens the Add flow, in the top bar on the Pantry and Eat soon tabs (and in
 * Room mode). Pale theme green (primary container), line-style plus, read as "Add items".
 */
@Composable
fun AddButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    FilledIconButton(
        onClick = onClick, shape = CircleShape,
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        modifier = modifier.size(AddButtonSpace.SIZE_DP.dp).semantics { contentDescription = AddButtonSpace.LABEL; role = Role.Button },
    ) {
        Icon(LineIcons.Plus, contentDescription = null, modifier = Modifier.size(24.dp))
    }
}
