package app.mypantry.fridge.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.mypantry.fridge.data.CLEAR_ALL_WORD
import app.mypantry.fridge.data.clearAllConfirmed

/**
 * Settings, under Export/Import: "Clear all data". The dialog says what goes, offers "Export first",
 * and the Delete button only works once DELETE is typed.
 */
@Composable
fun ClearAllDataSection(enabled: Boolean, onExportFirst: () -> Unit, onClear: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    var asking by rememberSaveable { mutableStateOf(false) }
    var typed by rememberSaveable { mutableStateOf("") }
    OutlinedButton(
        onClick = { typed = ""; asking = true }, enabled = enabled,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = cs.error),
        border = BorderStroke(1.dp, if (enabled) cs.error else cs.outlineVariant),
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
    ) { Text("Clear all data") }
    if (!asking) return
    val close = { asking = false; typed = "" }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Clear all data?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "This removes everything on this phone: every item, Recently deleted, your photos, categories you added, " +
                        "receipt corrections, your streak and settings. It can't be undone.",
                )
                Text("Backups you've already saved are not touched. Want a copy first?", color = cs.onSurfaceVariant)
                OutlinedButton(onClick = onExportFirst, modifier = Modifier.fillMaxWidth()) { Text("Export first") }
                OutlinedTextField(
                    value = typed, onValueChange = { typed = it.take(20) }, singleLine = true,
                    label = { Text("Type $CLEAR_ALL_WORD to confirm") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { close(); onClear() }, enabled = clearAllConfirmed(typed)) {
                Text("Delete everything", fontWeight = FontWeight.Bold, color = if (clearAllConfirmed(typed)) cs.error else cs.onSurfaceVariant)
            }
        },
        dismissButton = { TextButton(onClick = close) { Text("Cancel") } },
    )
}
