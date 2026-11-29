package app.mypantry.fridge.data

import app.mypantry.fridge.data.backup.PhotoStore
import app.mypantry.fridge.data.repo.CategoryRepo
import app.mypantry.fridge.db.PantryDatabase

/** What "Clear all data" asks for: the word DELETE typed exactly (spaces around it are ignored). */
const val CLEAR_ALL_WORD = "DELETE"
fun clearAllConfirmed(typed: String): Boolean = typed.trim() == CLEAR_ALL_WORD

/** Device-only setting left by "Clear all data": the next launch removes every unused photo file, whatever its age. */
const val TIDY_ALL_PHOTOS_KEY = "photoTidyAll"

/** What the result message says. Never "All cleared" when a photo file is still there. */
fun clearAllResultText(photosLeft: Int): String = when (photosLeft) {
    0 -> "All cleared. A fresh, empty pantry."
    1 -> "Your items and settings are cleared, but 1 photo couldn't be deleted yet. It will be removed next time the app opens."
    else -> "Your items and settings are cleared, but $photosLeft photos couldn't be deleted yet. They will be removed next time the app opens."
}

/**
 * "Clear all data": every item (the bin too), product, saved receipt correction (alias), setting and
 * cached lookup goes in one transaction, the 11 built-in categories are seeded again (a first-run pantry),
 * then every stored photo file and any receipt photo still waiting is deleted and the database file is compacted ([compact], VACUUM), so deleted rows don't
 * linger in it. Nothing else is touched: no network, and backups already saved stay where they are.
 */
class DataWipe(
    private val db: PantryDatabase, private val photos: PhotoStore,
    /** Receipt photos waiting to be read go too. */
    private val receipts: ReceiptImages? = null,
    private val compact: () -> Unit = {},
) {
    /** Returns how many photo files couldn't be deleted (the next launch removes them). */
    fun clearAll(): Int {
        db.transaction {
            db.receiptAliasQueries.deleteAll()
            db.stockItemQueries.deleteAll()
            db.productQueries.deleteAll()
            db.categoryQueries.deleteAll()
            db.settingQueries.deleteAll()
            db.barcodeLookupQueries.deleteAll()
            CategoryRepo(db).seedIfEmpty()
        }
        photos.all().forEach { p -> runCatching { photos.delete(p.path) } }
        receipts?.let { it.discardAll(); it.sweep() }
        // Counted afterwards: a delete that failed quietly counts too.
        val left = photos.all().size + (receipts?.leftOnDisk() ?: 0)
        // Anything still there (or a photo copy finishing after this) goes on the next launch.
        db.settingQueries.put(TIDY_ALL_PHOTOS_KEY, "1")
        runCatching { compact() } // the data is already gone; compacting only tidies the file
        return left
    }
}
