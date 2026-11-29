package app.mypantry.fridge.ui

import androidx.compose.runtime.Composable

import app.mypantry.fridge.data.backup.ByteInput
import app.mypantry.fridge.data.backup.ByteOutput

/** Where the user chose to save a backup. Blocking; call off the main thread. */
interface ByteSink {
    /** Opens the file for writing (from the start). */
    fun open(): ByteOutput
    /** Removes the (empty) file when nothing was saved after all. */
    fun discard() {}
}

/** The backup file the user picked, opened for streaming. Blocking; call off the main thread. */
fun interface ByteSource { fun open(): ByteInput }

/** System file saver/picker (no storage permission). [available] is false where not built yet. */
class BackupPickers(val available: Boolean, val export: (suggestedName: String) -> Unit, val import: () -> Unit)

/** A cancelled picker calls nothing, except [onExportCancelled] when the save picker came back without a file. */
@Composable
expect fun rememberBackupPickers(
    onExportTo: (ByteSink) -> Unit, onImportFrom: (ByteSource) -> Unit, onExportCancelled: () -> Unit = {},
): BackupPickers
