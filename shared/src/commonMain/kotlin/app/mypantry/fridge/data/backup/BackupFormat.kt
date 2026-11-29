package app.mypantry.fridge.data.backup

import kotlinx.serialization.Serializable

/** Marks data.json as ours, so any other zip is rejected with a clear message. */
const val BACKUP_FORMAT = "pantry-backup"
const val DATA_ENTRY = "data.json"
const val PHOTO_DIR = "photos/"

/**
 * Size limits. Export and the safety copy stream the zip (one photo in memory at a time), so they
 * need no memory limit. Import streams the file too, but holds the photos it restores in memory
 * until the single transaction commits (apps get ~256-512 MB), so photos are limited there.
 */
object BackupLimits {
    /**
     * Photos the import restores. Item photos are at most 1600 px, ~85% JPEG (~150-500 KB), so
     * this holds roughly 200-600 of them.
     */
    const val MAX_IMPORT_PHOTO_BYTES = 96L * 1024 * 1024
    /**
     * Photos in an export. Kept under [MAX_IMPORT_PHOTO_BYTES] (room for data.json and zip
     * overhead), so every normal backup restores in full. Over it, "Export without photos" is offered.
     */
    const val MAX_PHOTO_BYTES = 88L * 1024 * 1024
    /** One photo entry: real ones are well under 1 MB, so anything this big is refused as hostile. */
    const val MAX_PHOTO_ENTRY = 20L * 1024 * 1024
    /** Photos beyond the import budget are unpacked only to skip them; past this much the file is refused. */
    const val MAX_SKIPPED_BYTES = 512L * 1024 * 1024
    const val MAX_DATA_JSON = 5L * 1024 * 1024 // a 500-item pantry is a few hundred KB; parsing needs many times this in memory
    const val MAX_ENTRIES = 5_000
    const val MAX_ROWS = 25_000
}

/** Only these zip entries are accepted; names are never used as file paths. */
private val photoName = Regex("photos/[A-Za-z0-9_-]{1,64}\\.(jpg|jpeg|png|webp)")
fun isSafePhotoEntry(name: String) = photoName.matches(name)

/** data.json. Dates are ISO strings (yyyy-mm-dd), checked by [validateBackup]. */
@Serializable
data class BackupFile(
    val format: String,
    val schemaVersion: Int,
    val exportedOn: String,
    val categories: List<CategoryRow>,
    val products: List<ProductRow>,
    val stock: List<StockRow>,
    val aliases: List<AliasRow>,
    val settings: List<SettingRow>,
)

@Serializable data class CategoryRow(val id: Long, val name: String, val emoji: String, val sortOrder: Long)

@Serializable
data class ProductRow(
    val id: Long, val name: String, val brand: String = "", val variant: String = "",
    val barcode: String? = null, val categoryId: Long, val officialImageUrl: String? = null,
    /** Added in schema 5 (room mode; the early Room mode builds called it 4): the zone the user keeps it in. Missing or unknown = none. */
    val home: String? = null,
)

@Serializable
data class StockRow(
    val id: Long, val productId: Long, val qty: Double, val unit: String? = null, val addedOn: String,
    val useByDays: Long? = null, val useByDate: String? = null,
    /** Zip entry name under photos/, or null. */
    val photo: String? = null,
    val note: String = "",
    /** Added in schema 3; older backups have none and get the default (Open Food Facts image). */
    val showOwnPhoto: Boolean = false,
    /** Added in schema 4: in "Recently deleted" since (epoch ms), or null = in the pantry (all older backups). */
    val deletedAt: Long? = null,
    /**
     * Added in schema 5 (room mode). Missing or unknown = not placed: the item gets its suggested
     * home on import. [shelfOrder] is clamped to 0..MAX_SHELF_ORDER.
     */
    val location: String? = null,
    val shelfOrder: Long = 0,
)

@Serializable data class AliasRow(val rawText: String, val productId: Long)
@Serializable data class SettingRow(val key: String, val value: String)

/** A user-facing problem with a backup file; the message is shown as is. */
open class BackupException(message: String) : Exception(message)

/** The item photos are more than one backup can restore; the user can export without them. */
class PhotosTooBigException(val megabytes: Long) : BackupException(
    "Your item photos add up to $megabytes MB, more than one backup can hold " +
        "(${BackupLimits.MAX_PHOTO_BYTES / (1024 * 1024)} MB). You can export without photos instead. Nothing was changed.",
)

/** A file being read a chunk at a time (a picked backup), so it is never loaded whole. */
interface ByteInput : AutoCloseable {
    /** Fills [buffer] from the start; returns how many bytes were read, or -1 at the end. */
    fun read(buffer: ByteArray): Int
}

/** A file being written a chunk at a time (a backup being saved). */
interface ByteOutput : AutoCloseable {
    fun write(bytes: ByteArray, offset: Int, length: Int)
}

class ByteArrayInput(private val bytes: ByteArray) : ByteInput {
    private var at = 0
    override fun read(buffer: ByteArray): Int {
        if (at >= bytes.size) return -1
        val n = minOf(buffer.size, bytes.size - at)
        bytes.copyInto(buffer, 0, at, at + n)
        at += n
        return n
    }
    override fun close() {}
}

class ByteArrayOutput : ByteOutput {
    private val chunks = mutableListOf<ByteArray>()
    override fun write(bytes: ByteArray, offset: Int, length: Int) { chunks += bytes.copyOfRange(offset, offset + length) }
    override fun close() {}
    fun toByteArray(): ByteArray {
        val out = ByteArray(chunks.sumOf { it.size })
        var at = 0
        chunks.forEach { it.copyInto(out, at); at += it.size }
        return out
    }
}

/** What a zip held: entries kept, and photos left out because the import budget was used up. */
class ZipContents(val entries: Map<String, ByteArray>, val photosLeftOut: Int = 0)

/** Zip reading/writing. Android uses java.util.zip; other platforms come later. */
interface ZipCodec {
    fun write(entries: Map<String, ByteArray>): ByteArray = ByteArrayOutput().also { out ->
        writeTo(out, entries.entries.asSequence().map { (name, bytes) -> name to { bytes } })
    }.toByteArray()

    /**
     * Streams a zip to [out]. Each entry's bytes are made only when it is written (so photos are
     * read one at a time); an entry whose bytes are null is left out.
     */
    fun writeTo(out: ByteOutput, entries: Sequence<Pair<String, () -> ByteArray?>>)

    fun read(bytes: ByteArray): Map<String, ByteArray> = read(ByteArrayInput(bytes)).entries

    /**
     * Reads every entry as the file streams in, counting real bytes read against the limits.
     * Photos past [BackupLimits.MAX_IMPORT_PHOTO_BYTES] are skipped and counted, not refused.
     * Throws [BackupException] for something that isn't a zip, is hostile (a single huge entry,
     * too many entries) or has an unsafe entry name (e.g. "../").
     */
    fun read(input: ByteInput): ZipContents
}

data class StoredPhoto(val path: String, val modifiedMillis: Long)

/** The app's own photo files (user photos of items). */
interface PhotoStore {
    /** Bytes of the photo at [path], or null if it's gone. */
    fun read(path: String): ByteArray?
    /** File size without reading it (backups check the total before loading anything). */
    fun size(path: String): Long? = read(path)?.size?.toLong()
    /** Every photo file in the store (for tidying ones no item uses). */
    fun all(): List<StoredPhoto> = emptyList()
    /** Saves under a name the store chooses; returns the new path. */
    fun save(bytes: ByteArray, extension: String): String
    fun delete(path: String)
}

/**
 * Where the automatic copy goes before "Replace all". [write] streams the zip into the file.
 * Returns where it was saved, for the message.
 */
fun interface SafetyCopyStore {
    fun save(fileName: String, write: (ByteOutput) -> Unit): String
}

class BackupPlatform(val zip: ZipCodec, val photos: PhotoStore, val safety: SafetyCopyStore) {
    companion object {
        /** For platforms without backup support yet (iOS for now): every call explains that. */
        val Unsupported: BackupPlatform = run {
            fun no(): Nothing = throw BackupException("Backups aren't available on this device yet.")
            BackupPlatform(
                object : ZipCodec {
                    override fun writeTo(out: ByteOutput, entries: Sequence<Pair<String, () -> ByteArray?>>) = no()
                    override fun read(input: ByteInput): ZipContents = no()
                },
                object : PhotoStore {
                    override fun read(path: String): ByteArray? = null
                    override fun save(bytes: ByteArray, extension: String) = no()
                    override fun delete(path: String) {}
                },
                SafetyCopyStore { _, _ -> no() },
            )
        }
    }
}
