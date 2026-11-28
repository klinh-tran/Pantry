package app.mypantry.fridge.data.backup

import kotlinx.serialization.Serializable

/** Marks data.json as ours, so any other zip is rejected with a clear message. */
const val BACKUP_FORMAT = "pantry-backup"
const val DATA_ENTRY = "data.json"
const val PHOTO_DIR = "photos/"

/**
 * Size limits on import, so a huge or hostile file can't exhaust memory (everything is held in
 * memory; apps get ~256-512 MB). See MAX_PHOTO_BYTES for photos.
 */
object BackupLimits {
    // Photos are taken at about 1280x960 (~200-400 KB each), so 48 MB holds 100+ item photos.
    // Everything is held in memory; streaming the zip is the real fix if photo counts grow.
    const val MAX_FILE_BYTES = 48L * 1024 * 1024
    /** Photos in one backup, leaving room for data.json and zip overhead. */
    const val MAX_PHOTO_BYTES = 44L * 1024 * 1024
    const val MAX_TOTAL_UNZIPPED = 96L * 1024 * 1024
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
)

@Serializable data class AliasRow(val rawText: String, val productId: Long)
@Serializable data class SettingRow(val key: String, val value: String)

/** A user-facing problem with a backup file; the message is shown as is. */
class BackupException(message: String) : Exception(message)

/** Zip reading/writing. Android uses java.util.zip; other platforms come later. */
interface ZipCodec {
    fun write(entries: Map<String, ByteArray>): ByteArray

    /**
     * Reads every entry, counting real bytes read against the limits. Throws [BackupException]
     * for something that isn't a zip, is too big, or has an unsafe entry name (e.g. "../").
     */
    fun read(bytes: ByteArray): Map<String, ByteArray>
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

/** Where the automatic copy goes before "Replace all". Returns where it was saved, for the message. */
fun interface SafetyCopyStore {
    fun save(zip: ByteArray, fileName: String): String
}

class BackupPlatform(val zip: ZipCodec, val photos: PhotoStore, val safety: SafetyCopyStore) {
    companion object {
        /** For platforms without backup support yet (iOS for now): every call explains that. */
        val Unsupported: BackupPlatform = run {
            fun no(): Nothing = throw BackupException("Backups aren't available on this device yet.")
            BackupPlatform(
                object : ZipCodec {
                    override fun write(entries: Map<String, ByteArray>) = no()
                    override fun read(bytes: ByteArray) = no()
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
