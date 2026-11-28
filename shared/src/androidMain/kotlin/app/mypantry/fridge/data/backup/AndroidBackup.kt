package app.mypantry.fridge.data.backup

import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import app.mypantry.fridge.data.PhotoMetadata
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

private const val TOO_BIG = "That backup is too big for this phone to open."

/** Running out of memory is an Error, not an Exception: turn it into a friendly message here. */
internal inline fun <T> memorySafe(block: () -> T): T = try { block() } catch (e: OutOfMemoryError) { throw BackupException(TOO_BIG) }

/** java.util.zip. Also used by the host tests. */
object JvmZipCodec : ZipCodec {
    override fun write(entries: Map<String, ByteArray>): ByteArray = memorySafe { writeZip(entries) }

    override fun read(bytes: ByteArray): Map<String, ByteArray> = memorySafe { readZip(bytes) }

    private fun writeZip(entries: Map<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun readZip(bytes: ByteArray): Map<String, ByteArray> {
        val result = mutableMapOf<String, ByteArray>()
        var total = 0L
        try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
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
                    if (result.size >= BackupLimits.MAX_ENTRIES) throw BackupException("This backup has too many files.")
                    val cap = if (name == DATA_ENTRY) BackupLimits.MAX_DATA_JSON else BackupLimits.MAX_TOTAL_UNZIPPED
                    val data = readCapped(zip, minOf(cap, BackupLimits.MAX_TOTAL_UNZIPPED - total))
                    total += data.size
                    result[name] = data
                }
            }
        } catch (e: ZipException) {
            throw BackupException(BackupService.NOT_OURS)
        }
        if (result.isEmpty()) throw BackupException(BackupService.NOT_OURS)
        return result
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
            if (n > max) throw BackupException("This backup is too big to open.")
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

/** Item photos in the app's private files/photos folder. */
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
    override fun save(zip: ByteArray, fileName: String): String {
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
            resolver.openOutputStream(uri)?.use { it.write(zip) } ?: throw BackupException("Couldn't write the safety copy.")
            resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
        return "Downloads/Pantry/$fileName"
    }
}

fun photoStore(context: Context) = FilePhotoStore(File(context.filesDir, "photos"))

fun androidBackupPlatform(context: Context) = BackupPlatform(
    zip = JvmZipCodec,
    photos = photoStore(context),
    safety = DownloadsSafetyCopy(context),
)
