package app.mypantry.fridge.data

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import java.io.File
import java.nio.ByteBuffer

/** Longest side for a re-encoded gallery picture (enough for reading a receipt). */
private const val MAX_REENCODE_SIDE = 4096

/**
 * Rewrites a photo file without metadata (orientation kept). Returns false when the file can't
 * be read; the caller then deletes it. Blocking: call off the main thread.
 */
fun cleanPhotoFile(file: File): Boolean {
    val bytes = file.readBytes()
    val clean = PhotoMetadata.clean(bytes) ?: return false
    if (clean !== bytes) replace(file, clean)
    return true
}

/**
 * A gallery pick: JPEG, PNG and WebP are cleaned as they are; anything else (HEIC, AVIF, GIF…)
 * is decoded, turned the right way up and saved as a plain JPEG, which carries no metadata.
 */
fun cleanPickedPhoto(file: File): Boolean {
    val bytes = file.readBytes()
    val clean = if (PhotoMetadata.kind(bytes) != null) PhotoMetadata.clean(bytes) else null
    if (clean != null) {
        if (clean !== bytes) replace(file, clean)
        return true
    }
    return try {
        val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes))) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val w = info.size.width
            val h = info.size.height
            val big = maxOf(w, h)
            if (big > MAX_REENCODE_SIDE) {
                val scale = MAX_REENCODE_SIDE.toFloat() / big
                decoder.setTargetSize((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1))
            }
        }
        val tmp = File(file.parentFile, file.name + ".tmp")
        try {
            tmp.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        } finally {
            bitmap.recycle()
        }
        if (!tmp.renameTo(file)) { tmp.delete(); return false }
        true
    } catch (e: Exception) {
        false
    } catch (e: OutOfMemoryError) {
        false
    }
}

private fun replace(file: File, bytes: ByteArray) {
    val tmp = File(file.parentFile, file.name + ".tmp")
    tmp.writeBytes(bytes)
    if (!tmp.renameTo(file)) {
        tmp.delete()
        file.writeBytes(bytes)
    }
}
