package app.mypantry.fridge.ui

import androidx.compose.runtime.Composable

/** Where the user chose to save a backup. Blocking; call off the main thread. */
fun interface ByteSink { fun write(bytes: ByteArray) }

/** The backup file the user picked, read with a size limit. Blocking; call off the main thread. */
fun interface ByteSource { fun read(): ByteArray }

/** System file saver/picker (no storage permission). [available] is false where not built yet. */
class BackupPickers(val available: Boolean, val export: (suggestedName: String) -> Unit, val import: () -> Unit)

/** A cancelled picker calls nothing. */
@Composable
expect fun rememberBackupPickers(onExportTo: (ByteSink) -> Unit, onImportFrom: (ByteSource) -> Unit): BackupPickers
