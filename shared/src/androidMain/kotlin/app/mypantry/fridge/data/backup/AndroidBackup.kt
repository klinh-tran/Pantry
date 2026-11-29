package app.mypantry.fridge.data.backup

import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import app.mypantry.fridge.data.PhotoMetadata
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

private const val TOO_BIG = "That backup is too big for this phone to open."
private const val TOO_BIG_TO_OPEN = "This backup is too big to open."

/** A picked or saved file as the backup code sees it (closing it closes the stream). */
fun InputStream.asByteInput(): ByteInput = object : ByteInput {
    override fun read(buffer: ByteArray): Int = this@asByteInput.read(buffer)
    override fun close() = this@asByteInput.close()
}

fun OutputStream.asByteOutput(): ByteOutput = object : ByteOutput {
    override fun write(bytes: ByteArray, offset: Int, length: Int) = this@asByteOutput.write(bytes, offset, length)
    override fun close() = this@asByteOutput.close()
}

private fun ByteInput.asInputStream(): InputStream = object : InputStream() {
    private val one = ByteArray(1)
    override fun read(): Int = if (this@asInputStream.read(one) <= 0) -1 else one[0].toInt() and 0xFF
    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (len == 0) return 0
        val buf = if (off == 0 && len == b.size) b else ByteArray(len)
        val n = this@asInputStream.read(buf)
        if (n > 0 && buf !== b) buf.copyInto(b, off, 0, n)
        return n
    }
    override fun close() = this@asInputStream.close()
}

private fun ByteOutput.asOutputStream(): OutputStream = object : OutputStream() {
    override fun write(b: Int) = this@asOutputStream.write(byteArrayOf(b.toByte()), 0, 1)
    override fun write(b: ByteArray, off: Int, len: Int) = this@asOutputStream.write(b, off, len)
    override fun close() = this@asOutputStream.close()
}

/** Running out of memory is an Error, not an Exception: turn it into a friendly message here. */
internal inline fun <T> memorySafe(block: () -> T): T = try { block() } catch (e: OutOfMemoryError) { throw BackupException(TOO_BIG) }

/** java.util.zip. Also used by the host tests. */
object JvmZipCodec : ZipCodec {
    override fun writeTo(out: ByteOutput, entries: Sequence<Pair<String, () -> ByteArray?>>) = memorySafe {
        ZipOutputStream(out.asOutputStream()).use { zip ->
            entries.forEach { (name, bytes) ->
                val b = bytes() ?: return@forEach // read only now: one photo in memory at a time
                zip.putNextEntry(ZipEntry(name))
                zip.write(b)
                zip.closeEntry()
            }
        }
    }

    override fun read(input: ByteInput): ZipContents = memorySafe { readZip(input.asInputStream()) }

    private fun readZip(input: InputStream): ZipContents {
        val result = mutableMapOf<String, ByteArray>()
        var photoBytes = 0L
        var skipped = 0L
        var leftOut = 0
        var entries = 0
        try {
            ZipInputStream(input).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.isDirectory) continue
                    val name = entry.name
                    // Names are only ever map keys, never file paths; still refuse anything path-like.
                    if (name != DATA_ENTRY && !isSafePhotoEntry(name)) {
                        if (name.contains("..") || name.startsWith("/") || name.contains('\\')) {
                            throw BackupException("This backup contains an unsafe file name, so it wasn't opened.")
                        }
                        continue // unknown but harmless entry: ignore
                    }
                    if (name in result) throw BackupException(BackupService.DAMAGED)
                    if (++entries > BackupLimits.MAX_ENTRIES) throw BackupException("This backup has too many files.")
                    if (name == DATA_ENTRY) {
                        result[name] = readCapped(zip, BackupLimits.MAX_DATA_JSON)
                        continue
                    }
                    val data = readCapped(zip, BackupLimits.MAX_PHOTO_ENTRY)
                    if (photoBytes + data.size > BackupLimits.MAX_IMPORT_PHOTO_BYTES) {
                        // More photos than one import can hold: the data still comes in, these photos don't.
                        leftOut++
                        skipped += data.size
                        if (skipped > BackupLimits.MAX_SKIPPED_BYTES) throw BackupException(TOO_BIG_TO_OPEN)
                        continue
                    }
                    photoBytes += data.size
                    result[name] = data
                }
            }
        } catch (e: ZipException) {
            throw BackupException(BackupService.NOT_OURS)
        }
        if (result.isEmpty()) throw BackupException(BackupService.NOT_OURS)
        return ZipContents(result, leftOut)
    }

    /** Counts the bytes actually read (entry headers can lie). */
    private fun readCapped(input: InputStream, max: Long): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var n = 0L
        while (true) {
            val r = input.read(buf)
            if (r < 0) break
            n += r
            if (n > max) throw BackupException(TOO_BIG_TO_OPEN)
            out.write(buf, 0, r)
        }
        return out.toByteArray()
    }
}

/** Reads at most [max] bytes from a stream; more means "too big". */
fun InputStream.readAtMost(max: Long): ByteArray = memorySafe { readAtMostUnsafe(max) }

private fun InputStream.readAtMostUnsafe(max: Long): ByteArray {
    val out = ByteArrayOutputStream()
    val buf = ByteArray(64 * 1024)
    var n = 0L
    while (true) {
        val r = read(buf)
        if (r < 0) break
        n += r
        if (n > max) throw BackupException("That file is too big to be a Pantry backup.")
        out.write(buf, 0, r)
    }
    return out.toByteArray()
}

/** Photos in one app-private folder: item photos (files/photos) or receipt photos (files/receipts, [receiptStore]). */
class FilePhotoStore(private val dir: File) : PhotoStore {
    override fun read(path: String): ByteArray? = memorySafe { mine(path)?.takeIf { it.canRead() }?.readBytes() }

    override fun size(path: String): Long? = mine(path)?.length()

    override fun all(): List<StoredPhoto> =
        dir.listFiles()?.filter { it.isFile }?.map { StoredPhoto(it.absolutePath, it.lastModified()) }.orEmpty()

    /** A file inside our photos folder, else null (paths come from the database). */
    private fun mine(path: String): File? = File(path).takeIf { it.isFile && it.canonicalFile.parentFile == dir.canonicalFile }

    /** Where the camera writes a new photo (app-private, no permission needed). */
    fun newFile(): File { dir.mkdirs(); return File(dir, "${UUID.randomUUID()}.jpg") }

    /** Never stores metadata (also checked here, not only by callers); refuses unreadable photos. */
    override fun save(bytes: ByteArray, extension: String): String {
        val clean = PhotoMetadata.clean(bytes) ?: throw BackupException("A photo in this backup couldn't be read.")
        dir.mkdirs()
        val ext = extension.lowercase().takeIf { it in setOf("jpg", "jpeg", "png", "webp") } ?: "jpg"
        val file = File(dir, "${UUID.randomUUID()}.$ext")
        file.writeBytes(clean)
        return file.absolutePath
    }

    /** Only deletes files inside our own folder. */
    override fun delete(path: String) {
        val f = File(path)
        if (f.canonicalFile.parentFile == dir.canonicalFile) f.delete()
    }
}

/**
 * Safety copy before "Replace all": Downloads/Pantry via MediaStore (no permission needed on
 * Android 10+), so the user can find it and restore it with "Import backup".
 */
class DownloadsSafetyCopy(private val context: Context) : SafetyCopyStore {
    override fun save(fileName: String, write: (ByteOutput) -> Unit): String {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, "application/zip")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Pantry")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw BackupException("Couldn't create the safety copy in Downloads.")
        try {
            val out = resolver.openOutputStream(uri) ?: throw BackupException("Couldn't write the safety copy.")
            out.buffered().asByteOutput().use(write) // streamed: one photo in memory at a time
            resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
        return "Downloads/Pantry/$fileName"
    }
}

fun photoStore(context: Context) = FilePhotoStore(File(context.filesDir, "photos"))

/**
 * Receipt and checkout photos: their own folder, never mixed with item photos. Deleted once read
 * (see ReceiptImages); never backed up. The same class only deletes inside its own folder.
 */
fun receiptStore(context: Context) = FilePhotoStore(File(context.filesDir, "receipts"))

fun androidBackupPlatform(context: Context) = BackupPlatform(
    zip = JvmZipCodec,
    photos = photoStore(context),
    safety = DownloadsSafetyCopy(context),
)
