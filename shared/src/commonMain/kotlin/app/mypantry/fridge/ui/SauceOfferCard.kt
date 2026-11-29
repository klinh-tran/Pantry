package app.mypantry.fridge.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.mypantry.fridge.domain.SauceCandidate
import app.mypantry.fridge.domain.SauceOffer

/**
 * The one-time "3 items look like sauces. Move them?" on the Pantry screen. Review lists them (all
 * ticked, each can be unticked); only the ticked ones move, as one Undo step. Not now = never again.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SauceOfferCard(items: List<SauceCandidate>, onMove: (Set<Long>) -> Unit, onDismiss: () -> Unit) {
    if (items.isEmpty()) return
    val cs = MaterialTheme.colorScheme
    var reviewing by rememberSaveable { mutableStateOf(false) }
    Surface(color = cs.secondaryContainer, contentColor = cs.onSecondaryContainer, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 4.dp)) {
            Text("🫙  " + SauceOffer.question(items.size), fontWeight = FontWeight.Bold)
            Text("There's a new Sauces category. Nothing moves unless you choose.", style = MaterialTheme.typography.bodySmall)
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Not now") }
                TextButton(onClick = { reviewing = true }) { Text("Review", fontWeight = FontWeight.Bold) }
            }
        }
    }
    if (reviewing) SauceOfferDialog(items, onMove = { reviewing = false; onMove(it) }, onNotNow = { reviewing = false; onDismiss() }, onClose = { reviewing = false })
}

@Composable
private fun SauceOfferDialog(items: List<SauceCandidate>, onMove: (Set<Long>) -> Unit, onNotNow: () -> Unit, onClose: () -> Unit) {
    // Unticked ids, kept across rotation and folding (as text: saveable everywhere).
    var unticked by rememberSaveable { mutableStateOf("") }
    val off = unticked.split(',').mapNotNull { it.toLongOrNull() }.toSet()
    val chosen = items.map { it.productId }.filter { it !in off }.toSet()
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Move to Sauces?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Untick anything that should stay where it is.", style = MaterialTheme.typography.bodyMedium)
                items.forEach { item ->
                    val ticked = item.productId in chosen
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(ticked, role = Role.Checkbox) { on ->
                            unticked = (if (on) off - item.productId else off + item.productId).joinToString(",")
                        },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = ticked, onCheckedChange = null)
                        Column(Modifier.padding(start = 12.dp).weight(1f)) {
                            Text(item.name, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                listOf(item.brand, "now in ${item.categoryName}").filter { it.isNotBlank() }.joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onMove(chosen) }, enabled = chosen.isNotEmpty()) {
                Text(if (chosen.size == 1) "Move 1" else "Move ${chosen.size}", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onNotNow) { Text("Not now") } },
    )
}
