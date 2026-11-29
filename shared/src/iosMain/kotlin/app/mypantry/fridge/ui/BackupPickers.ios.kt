package app.mypantry.fridge.ui

import androidx.compose.runtime.Composable

@Composable
actual fun rememberBackupPickers(
    onExportTo: (ByteSink) -> Unit, onImportFrom: (ByteSource) -> Unit, onExportCancelled: () -> Unit,
): BackupPickers =
    BackupPickers(available = false, export = {}, import = {})
