package app.mypantry.fridge.data

import android.content.Context
import android.net.Uri
import app.mypantry.fridge.domain.Pt
import app.mypantry.fridge.domain.TextLayout
import app.mypantry.fridge.domain.TextPiece
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** ML Kit on-device Latin text recognition (bundled model). Only reads our own app-private photos. */
class MlKitTextReader(private val context: Context) : TextReader {
    override suspend fun read(photoPath: String): String? = recognise(photoPath)?.text?.trim()?.ifEmpty { null }

    /** ML Kit's lines (inside its blocks) with their corner points, for reading receipts by row. */
    override suspend fun readLayout(photoPath: String): TextLayout? {
        var size = 0 to 0
        val result = recognise(photoPath) { w, h -> size = w to h } ?: return null
        val text = result.text.trim()
        if (text.isEmpty()) return null
        val pieces = result.textBlocks.flatMapIndexed { b, block ->
            block.lines.mapIndexedNotNull { l, line ->
                val corners = line.cornerPoints?.takeIf { it.size == 4 }?.map { Pt(it.x.toFloat(), it.y.toFloat()) }
                    ?: line.boundingBox?.let { r ->
                        listOf(Pt(r.left.toFloat(), r.top.toFloat()), Pt(r.right.toFloat(), r.top.toFloat()), Pt(r.right.toFloat(), r.bottom.toFloat()), Pt(r.left.toFloat(), r.bottom.toFloat()))
                    }
                    ?: return@mapIndexedNotNull null
                TextPiece(line.text, corners, block = b, line = l, angle = line.angle, confidence = line.confidence)
            }
        }
        return TextLayout(text, pieces, size.first, size.second)
    }

    private suspend fun recognise(photoPath: String, onSize: (Int, Int) -> Unit = { _, _ -> }): Text? {
        val file = File(photoPath)
        if (!file.isFile) return null
        return try {
            // fromFilePath decodes the photo and applies its EXIF rotation, so positions are for the upright photo.
            val image = withContext(Dispatchers.IO) { InputImage.fromFilePath(context, Uri.fromFile(file)) }
            // Positions are for the upright photo: swap the sides when ML Kit rotates it.
            if (image.rotationDegrees % 180 == 0) onSize(image.width, image.height) else onSize(image.height, image.width)
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            try {
                suspendCancellableCoroutine { cont ->
                    recognizer.process(image)
                        .addOnSuccessListener { cont.resume(it) }
                        .addOnFailureListener { cont.resume(null) }
                        .addOnCanceledListener { cont.resume(null) }
                }
            } finally {
                recognizer.close()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        } catch (e: OutOfMemoryError) {
            null
        }
    }
}
