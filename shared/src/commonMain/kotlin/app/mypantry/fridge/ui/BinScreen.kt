package app.mypantry.fridge.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.mypantry.fridge.domain.BIN_NOTE
import app.mypantry.fridge.domain.PantryEntry
import app.mypantry.fridge.domain.binLeftText

/** "Recently deleted" (from Settings): restore a deleted item, or delete it forever (asks first). */
@Composable
fun BinScreen(bin: List<PantryEntry>, nowMillis: Long, onRestore: (Long) -> Unit, onDeleteForever: (Long) -> Unit) {
    val cs = MaterialTheme.colorScheme
    var confirmId by rememberSaveable { mutableStateOf<Long?>(null) }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Text(BIN_NOTE, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
        }
        if (bin.isEmpty()) item {
            Text("Nothing here. Deleted items wait here for a while, so you can bring them back.",
                style = MaterialTheme.typography.bodyLarge, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 24.dp))
        }
        items(bin, key = { it.stock.id }) { e -> BinRow(e, nowMillis, onRestore = { onRestore(e.stock.id) }, onDelete = { confirmId = e.stock.id }) }
    }
    val id = confirmId
    val e = bin.firstOrNull { it.stock.id == id }
    if (id != null && e == null) confirmId = null // restored or removed meanwhile
    if (e != null) {
        AlertDialog(
            onDismissRequest = { confirmId = null },
            title = { Text("Delete forever?") },
            text = { Text("${e.product.name} and its photo will be gone for good. This can't be undone.") },
            confirmButton = {
                TextButton(onClick = { confirmId = null; onDeleteForever(e.stock.id) }) {
                    Text("Delete forever", color = cs.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = { TextButton(onClick = { confirmId = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun BinRow(e: PantryEntry, nowMillis: Long, onRestore: () -> Unit, onDelete: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Card(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ItemImage(e.product.officialImageUrl, e.stock.userPhotoPath, e.categoryEmoji, 48.dp, e.stock.showOwnPhoto, categoryName = e.categoryName, itemName = e.product.name)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(e.product.name, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() })
                    val sub = listOf(e.product.brand, e.product.variant).filter { it.isNotBlank() }.joinToString(" · ")
                    if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    e.stock.deletedAt?.let {
                        Text(binLeftText(it, nowMillis), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                TextButton(onClick = onDelete) { Text("Delete forever", color = cs.error) }
                OutlinedButton(onClick = onRestore) { Text("Restore") }
            }
        }
    }
}
