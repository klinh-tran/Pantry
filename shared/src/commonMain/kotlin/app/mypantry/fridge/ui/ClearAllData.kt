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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.mypantry.fridge.data.CLEAR_ALL_WORD
import app.mypantry.fridge.data.clearAllConfirmed

/** "Export first" inside the Clear all dialog. */
enum class ExportFirst { None, Asked, Saving, Saved, Failed, Cancelled }

/*
 * "Export first" moves on events, never by watching the backup state change (a quick save can go
 * Busy -> Message in one frame, and two equal messages look like no change):
 */
/** A file was chosen in the save picker. */
fun ExportFirst.onFileChosen(): ExportFirst = if (this == ExportFirst.Asked) ExportFirst.Saving else this

/** The save picker came back with no file. */
fun ExportFirst.onCancelled(): ExportFirst = if (this == ExportFirst.Asked) ExportFirst.Cancelled else this

/** An export finished; [backup] is its result. */
fun ExportFirst.onFinished(backup: BackupUi): ExportFirst =
    if (this != ExportFirst.Asked && this != ExportFirst.Saving) this
    else when (backup) {
        is BackupUi.Message -> if (backup.error) ExportFirst.Failed else ExportFirst.Saved
        is BackupUi.PhotosTooBig -> ExportFirst.Failed
        else -> this
    }

/** Delete only works once DELETE is typed, and never while a backup is still being chosen or saved. */
fun clearAllDeleteEnabled(typed: String, exportFirst: ExportFirst): Boolean =
    clearAllConfirmed(typed) && exportFirst != ExportFirst.Asked && exportFirst != ExportFirst.Saving

/** What the dialog says about "Export first" (shown at its top), or null. */
fun exportFirstText(state: ExportFirst, backup: BackupUi): String? = when (state) {
    ExportFirst.None -> null
    ExportFirst.Asked -> "Choose where to save the backup…"
    ExportFirst.Saving -> "Saving a backup…"
    ExportFirst.Saved -> "Backup saved. Type $CLEAR_ALL_WORD again to clear everything."
    ExportFirst.Failed -> "No backup was saved. " + when (backup) {
        is BackupUi.PhotosTooBig -> "Your photos are too big for one backup: close this and choose \"Export without photos\" in Settings first."
        is BackupUi.Message -> backup.text
        else -> ""
    } + " Type $CLEAR_ALL_WORD again only if you still want to clear everything."
    ExportFirst.Cancelled -> "No backup was saved: no file was chosen. Type $CLEAR_ALL_WORD again only if you still want to clear everything."
}

/**
 * Settings, under Export/Import: "Clear all data". The dialog says what goes, offers "Export first",
 * and the Delete button only works once DELETE is typed. "Export first" clears what was typed: its
 * result (saved, failed or cancelled) shows at the top of the dialog, and DELETE must be typed again.
 * The counters go up each time the save picker gets a file ([exportStarts]) or none ([exportCancels]),
 * and each time an export finishes ([exportsDone], with [backup] its result).
 */
@Composable
fun ClearAllDataSection(
    enabled: Boolean, backup: BackupUi, exportStarts: Int, exportCancels: Int, exportsDone: Int,
    onExportFirst: () -> Unit, onClear: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    var asking by rememberSaveable { mutableStateOf(false) }
    var typed by rememberSaveable { mutableStateOf("") }
    var exportName by rememberSaveable { mutableStateOf(ExportFirst.None.name) }
    var seenStarts by rememberSaveable { mutableStateOf(exportStarts) }
    var seenCancels by rememberSaveable { mutableStateOf(exportCancels) }
    var seenDone by rememberSaveable { mutableStateOf(exportsDone) }
    val exportFirst = ExportFirst.valueOf(exportName)
    LaunchedEffect(exportStarts, exportCancels, exportsDone) {
        var next = ExportFirst.valueOf(exportName)
        if (exportStarts != seenStarts) next = next.onFileChosen()
        if (exportsDone != seenDone) next = next.onFinished(backup)
        if (exportCancels != seenCancels) next = next.onCancelled()
        seenStarts = exportStarts; seenCancels = exportCancels; seenDone = exportsDone
        exportName = next.name
    }
    OutlinedButton(
        onClick = { typed = ""; exportName = ExportFirst.None.name; asking = true }, enabled = enabled,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = cs.error),
        border = BorderStroke(1.dp, if (enabled) cs.error else cs.outlineVariant),
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
    ) { Text("Clear all data") }
    if (!asking) return
    val close = { asking = false; typed = ""; exportName = ExportFirst.None.name }
    val canDelete = clearAllDeleteEnabled(typed, exportFirst)
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Clear all data?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                exportFirstText(exportFirst, backup)?.let { msg ->
                    val bad = exportFirst == ExportFirst.Failed || exportFirst == ExportFirst.Cancelled
                    Surface(
                        color = if (bad) cs.errorContainer else cs.secondaryContainer,
                        contentColor = if (bad) cs.onErrorContainer else cs.onSecondaryContainer,
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                    ) { Text(msg, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(10.dp)) }
                }
                Text(
                    "This removes everything on this phone: every item, Recently deleted, your photos, categories you added, " +
                        "receipt corrections, your streak and settings. It can't be undone.",
                )
                Text(
                    "Not touched: backups you've saved, and the safety copies in Downloads/Pantry (one is made before each " +
                        "\"Replace all\"). Delete those in your Files app if you want them gone too. Want a copy first?",
                    color = cs.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = { typed = ""; exportName = ExportFirst.Asked.name; onExportFirst() },
                    enabled = exportFirst != ExportFirst.Asked && exportFirst != ExportFirst.Saving,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Export first") }
                OutlinedTextField(
                    value = typed, onValueChange = { typed = it.take(20) }, singleLine = true,
                    label = { Text("Type $CLEAR_ALL_WORD to confirm") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { close(); onClear() }, enabled = canDelete) {
                Text("Delete everything", fontWeight = FontWeight.Bold, color = if (canDelete) cs.error else cs.onSurfaceVariant)
            }
        },
        dismissButton = { TextButton(onClick = close) { Text("Cancel") } },
    )
}
