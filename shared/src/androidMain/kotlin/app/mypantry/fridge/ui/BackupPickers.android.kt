package app.mypantry.fridge.ui

import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import app.mypantry.fridge.data.backup.BackupException
import app.mypantry.fridge.data.backup.ByteOutput
import app.mypantry.fridge.data.backup.asByteInput
import app.mypantry.fridge.data.backup.asByteOutput

@Composable
actual fun rememberBackupPickers(
    onExportTo: (ByteSink) -> Unit, onImportFrom: (ByteSource) -> Unit, onExportCancelled: () -> Unit,
): BackupPickers {
    val resolver = LocalContext.current.contentResolver
    val exportTo by rememberUpdatedState(onExportTo)
    val exportCancelled by rememberUpdatedState(onExportCancelled)
    val importFrom by rememberUpdatedState(onImportFrom)
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri == null) { exportCancelled(); return@rememberLauncherForActivityResult }
        exportTo(object : ByteSink {
            override fun open(): ByteOutput =
                resolver.openOutputStream(uri, "wt")?.buffered()?.asByteOutput() ?: throw BackupException("Couldn't write to that file.")
            // The saver already made an empty file; remove it when nothing was saved.
            override fun discard() { runCatching { DocumentsContract.deleteDocument(resolver, uri) } }
        })
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        importFrom(ByteSource {
            // Streamed: the zip reader's own limits decide, so a big file is never loaded whole.
            resolver.openInputStream(uri)?.buffered()?.asByteInput() ?: throw BackupException("Couldn't open that file.")
        })
    }
    return remember(saver, picker) {
        BackupPickers(
            available = true,
            export = { saver.launch(it) },
            // Some file managers label zips as octet-stream; the content check decides anyway.
            import = { picker.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) },
        )
    }
}
