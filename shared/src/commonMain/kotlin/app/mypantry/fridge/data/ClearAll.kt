package app.mypantry.fridge.data

import app.mypantry.fridge.data.backup.PhotoStore
import app.mypantry.fridge.data.repo.CategoryRepo
import app.mypantry.fridge.db.PantryDatabase

/** What "Clear all data" asks for: the word DELETE typed exactly (spaces around it are ignored). */
const val CLEAR_ALL_WORD = "DELETE"
fun clearAllConfirmed(typed: String): Boolean = typed.trim() == CLEAR_ALL_WORD

/**
 * "Clear all data": every item (the bin too), product, alias, setting and cached lookup goes in one
 * transaction, the 10 categories are seeded again (a first-run pantry), then every stored photo
 * file is deleted. Nothing else is touched: no network, and backups already saved stay where they are.
 */
class DataWipe(private val db: PantryDatabase, private val photos: PhotoStore) {
    /** Returns how many photo files couldn't be deleted (left for the launch tidy-up). */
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
        var failed = 0
        photos.all().forEach { p -> if (runCatching { photos.delete(p.path) }.isFailure) failed++ }
        return failed
    }
}
