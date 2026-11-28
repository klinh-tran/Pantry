package app.mypantry.fridge.ui

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import app.mypantry.fridge.data.backup.BackupException
import app.mypantry.fridge.data.backup.BackupLimits
import app.mypantry.fridge.data.backup.readAtMost

@Composable
actual fun rememberBackupPickers(onExportTo: (ByteSink) -> Unit, onImportFrom: (ByteSource) -> Unit): BackupPickers {
    val resolver = LocalContext.current.contentResolver
    val exportTo by rememberUpdatedState(onExportTo)
    val importFrom by rememberUpdatedState(onImportFrom)
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        exportTo(ByteSink { bytes ->
            resolver.openOutputStream(uri, "wt")?.use { it.write(bytes) } ?: throw BackupException("Couldn't write to that file.")
        })
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        importFrom(ByteSource {
            // Reject an obviously huge file before reading any of it; readAtMost is the backstop when size is unknown.
            val size = resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null
            }
            if (size != null && size > BackupLimits.MAX_FILE_BYTES) throw BackupException("That file is too big to be a Pantry backup.")
            resolver.openInputStream(uri)?.use { it.readAtMost(BackupLimits.MAX_FILE_BYTES) } ?: throw BackupException("Couldn't open that file.")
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
