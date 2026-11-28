package app.mypantry.fridge.ui.room

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import app.mypantry.fridge.domain.Zone

/**
 * "Move to…": the six places, the current one ticked. The no-drag way to move an item
 * (edit sheet, "+N" sheet); TalkBack users also get "Move to …" actions on the room's tiles.
 */
@Composable
fun MoveToButton(current: Zone, itemName: String, onMove: (Zone) -> Unit, modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    Box(modifier) {
        TextButton(
            onClick = { open = true }, modifier = Modifier.heightIn(min = 48.dp)
                .semantics { contentDescription = "Move $itemName to another place"; stateDescription = "In ${current.title}" },
        ) { Text("Move to…") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Zone.entries.forEach { z ->
                DropdownMenuItem(
                    text = { Text(if (z == current) "✓ ${z.title}" else z.title) },
                    enabled = z != current,
                    onClick = { open = false; onMove(z) },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }
    }
}
