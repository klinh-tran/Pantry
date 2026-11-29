package app.mypantry.fridge.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import app.mypantry.fridge.data.cleanPickedPhoto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Pictures bigger than this aren't copied (a receipt photo is a few MB at most). */
private const val MAX_PICKED_BYTES = 25L * 1024 * 1024

@Composable
actual fun rememberImagePicker(onPicked: (String) -> Unit, onError: (String) -> Unit): (() -> Unit)? {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picked by rememberUpdatedState(onPicked)
    val failed by rememberUpdatedState(onError)
    // The system photo picker: no storage permission, the user sees only what they choose.
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            // Only receipts use the picker: the copy goes to the receipts folder (deleted once read).
            // The picture in the user's gallery is only read, never changed or deleted.
            val file = app.mypantry.fridge.data.backup.receiptStore(context).newFile()
            val path = try { withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        file.outputStream().use { out ->
                            val buf = ByteArray(64 * 1024)
                            var total = 0L
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                total += n
                                if (total > MAX_PICKED_BYTES) error("too big")
                                out.write(buf, 0, n)
                            }
                        }
                    } ?: error("can't open")
                    // No EXIF (location, phone, time) is kept; formats we can't clean become a plain JPEG.
                    if (!cleanPickedPhoto(file)) error("can't clean")
                    file.absolutePath
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    file.delete()
                    null
                }
            } } catch (e: kotlinx.coroutines.CancellationException) {
                file.delete() // left the screen while copying
                throw e
            }
            if (path != null) picked(path) else failed("Couldn't open that picture. Try another one, or take a photo.")
        }
    }
    return remember(launcher) {
        { launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    }
}
