package app.mypantry.fridge.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import java.io.File
import java.nio.ByteBuffer
import java.util.UUID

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

/** Width and height from the file header (nothing decoded), or null if it isn't a picture. */
fun photoBounds(file: File): Pair<Int, Int>? {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    runCatching { BitmapFactory.decodeFile(file.path, o) }
    return if (o.outWidth > 0 && o.outHeight > 0) o.outWidth to o.outHeight else null
}

fun photoNeedsShrink(file: File): Boolean {
    if (!file.isFile) return false
    val (w, h) = photoBounds(file) ?: return false
    return PhotoShrink.needsShrink(w, h, file.length())
}

/**
 * Decodes [src] (turned the right way up), scales it to at most [PhotoShrink.MAX_SIDE] on the long
 * side and writes a JPEG at [PhotoShrink.JPEG_QUALITY] to [dest]. A re-encoded JPEG has no metadata
 * (no location, phone or time). [dest] is checked: it must read back as a picture of the new size.
 * Returns false (and deletes [dest]) on any failure; [src] is never changed. Blocking.
 */
fun shrinkPhoto(src: File, dest: File): Boolean {
    try {
        val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(src)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val (w, h) = PhotoShrink.targetSize(info.size.width, info.size.height)
            if (w != info.size.width || h != info.size.height) decoder.setTargetSize(w, h)
        }
        try {
            dest.outputStream().use { if (!bitmap.compress(Bitmap.CompressFormat.JPEG, PhotoShrink.JPEG_QUALITY, it)) error("encode failed") }
        } finally {
            bitmap.recycle()
        }
        if (!readsBack(dest)) error("unreadable result")
        return true
    } catch (e: Exception) {
        dest.delete(); return false
    } catch (e: OutOfMemoryError) {
        dest.delete(); return false
    }
}

/** The new file is a JPEG within the size limit that really decodes (a small sample of it). */
private fun readsBack(file: File): Boolean {
    if (file.length() <= 0) return false
    val head = ByteArray(3).also { b -> file.inputStream().use { it.read(b) } }
    if (PhotoMetadata.kind(head) != PhotoMetadata.Kind.Jpeg) return false
    val (w, h) = photoBounds(file) ?: return false
    if (maxOf(w, h) > PhotoShrink.MAX_SIDE) return false
    val sample = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = 8 }) ?: return false
    sample.recycle()
    return true
}

/**
 * Shrinks a just-taken item photo in place when it's bigger than the app keeps. On failure the
 * (already cleaned) original is kept, so an item never ends up without its photo.
 */
fun shrinkPhotoInPlace(file: File) {
    if (!photoNeedsShrink(file)) return
    val tmp = File(file.parentFile, file.name + ".part")
    if (shrinkPhoto(file, tmp) && !tmp.renameTo(file)) tmp.delete()
}

/** Item photos in the app's photos folder; copies are new files, so the original stays until swapped. */
class AndroidPhotoShrinker(private val dir: File) : PhotoShrinker {
    private fun mine(path: String): File? = File(path).takeIf { it.isFile && it.canonicalFile.parentFile == dir.canonicalFile }

    override fun needsShrink(path: String): Boolean = mine(path)?.let(::photoNeedsShrink) ?: false

    override fun shrunkCopy(path: String): String? {
        val src = mine(path) ?: return null
        val name = "${UUID.randomUUID()}.jpg"
        val part = File(dir, "$name.part") // a half-written copy is never mistaken for a photo
        if (!shrinkPhoto(src, part)) return null
        val dest = File(dir, name)
        if (!part.renameTo(dest)) { part.delete(); return null }
        return dest.absolutePath
    }
}
