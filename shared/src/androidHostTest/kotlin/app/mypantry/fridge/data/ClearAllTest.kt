package app.mypantry.fridge.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.mypantry.fridge.data.backup.PhotoStore
import app.mypantry.fridge.data.backup.StoredPhoto
import app.mypantry.fridge.data.db.SeedCategories
import app.mypantry.fridge.data.db.createDatabase
import app.mypantry.fridge.data.repo.CategoryRepo
import app.mypantry.fridge.data.repo.ProductRepo
import app.mypantry.fridge.data.repo.SettingsRepo
import app.mypantry.fridge.data.repo.StockRepo
import app.mypantry.fridge.db.PantryDatabase
import kotlinx.datetime.LocalDate
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Settings → Clear all data: everything goes, the bin and photos too, and a first-run pantry is left. */
class ClearAllTest {
    private class Photos : PhotoStore {
        val files = mutableMapOf("/photos/a.jpg" to byteArrayOf(1), "/photos/b.jpg" to byteArrayOf(2), "/photos/stray.jpg" to byteArrayOf(3))
        var refuse: String? = null
        override fun read(path: String) = files[path]
        override fun all() = files.keys.map { StoredPhoto(it, 0) }
        override fun save(bytes: ByteArray, extension: String) = "/photos/new.$extension".also { files[it] = bytes }
        override fun delete(path: String) { if (path == refuse) error("locked"); files.remove(path) }
    }

    private val db = createDatabase(
        JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties().apply { put("foreign_keys", "true") }).also { PantryDatabase.Schema.create(it) },
    )
    private val categories = CategoryRepo(db).also { it.seedIfEmpty() }
    private val products = ProductRepo(db)
    private val stock = StockRepo(db)
    private val settings = SettingsRepo(db)
    private val photos = Photos()
    private val today = LocalDate(2026, 11, 29)

    private fun fill() {
        val dairy = categories.all().first().id
        db.categoryQueries.insert("Baby food", "🍼", 99) // one the user added
        val milk = products.insert("Milk", dairy, barcode = "5000128")
        stock.add(milk, today, userPhotoPath = "/photos/a.jpg")
        val binned = stock.add(products.insert("Cheese", dairy), today, userPhotoPath = "/photos/b.jpg")
        stock.moveToBin(binned, 1_800_000_000_000L)
        products.learnAlias("CRVNDL MLK", milk)
        settings.put("theme", "christmas")
        settings.put("streak", "3|2026-11-28")
        settings.put("backupLastExport", "2026-11-01")
        db.barcodeLookupQueries.put("5000128", 1, "Milk", "", "", "", null, 20_000)
    }

    @Test fun clearsEveryTableAndPhotoAndLeavesTheStartingCategories() {
        fill()
        var compacted = 0
        assertEquals(0, DataWipe(db, photos) { compacted++ }.clearAll())
        assertEquals(1, compacted) // VACUUM ran, after the data was gone
        assertTrue(stock.all().isEmpty()) // pantry and bin
        assertTrue(products.search("").isEmpty())
        assertTrue(db.receiptAliasQueries.selectAll().executeAsList().isEmpty())
        // Only the device-only note for the next launch's photo tidy-up is left.
        assertEquals(listOf(TIDY_ALL_PHOTOS_KEY), db.settingQueries.selectAll().executeAsList().map { it.key })
        assertEquals(0L, db.barcodeLookupQueries.count().executeAsOne())
        assertEquals(SeedCategories.map { it.name }, categories.all().sortedBy { it.sortOrder }.map { it.name })
        assertTrue(photos.files.isEmpty()) // stray files too
    }

    @Test fun aPhotoThatCantBeDeletedDoesntStopTheRest() {
        fill()
        photos.refuse = "/photos/a.jpg"
        assertEquals(1, DataWipe(db, photos).clearAll())
        assertEquals(setOf("/photos/a.jpg"), photos.files.keys) // the launch tidy-up removes it later (no item uses it)
        assertTrue(stock.all().isEmpty())
    }

    @Test fun theResultNeverSaysAllClearedWhenAPhotoIsLeft() {
        assertEquals("All cleared. A fresh, empty pantry.", clearAllResultText(0))
        for (n in listOf(1, 3)) {
            assertFalse("All cleared" in clearAllResultText(n))
            assertTrue("couldn't be deleted" in clearAllResultText(n) && "$n photo" in clearAllResultText(n))
        }
    }

    @Test fun aRealVacuumRunsAfterTheWipe() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).also { PantryDatabase.Schema.create(it) }
        val db2 = createDatabase(driver)
        CategoryRepo(db2).seedIfEmpty()
        var vacuumed = false // set only if VACUUM itself didn't throw (clearAll ignores a failed compact)
        assertEquals(0, DataWipe(db2, Photos().also { it.files.clear() }) { driver.execute(null, "VACUUM", 0); vacuumed = true }.clearAll())
        assertTrue(vacuumed)
        assertEquals(SeedCategories.size, CategoryRepo(db2).all().size)
    }

    @Test fun savedReceiptCorrectionsAreDeleted() {
        val dairy = categories.all().first().id
        val milk = products.insert("Zibble milk", dairy)
        products.learnAlias("ZBL MLK 2PT", milk)
        products.learnAlias("ZBL MLK SEMI", milk)
        assertEquals(2, db.receiptAliasQueries.selectAll().executeAsList().size)
        DataWipe(db, photos).clearAll()
        assertTrue(db.receiptAliasQueries.selectAll().executeAsList().isEmpty())
        assertEquals(null, products.productForAlias("ZBL MLK 2PT")) // a new receipt isn't matched to anything
    }

    @Test fun receiptPhotosStillWaitingAreDeletedAndCounted() {
        val receiptFolder = Photos().apply { files.clear(); files["/receipts/r1.jpg"] = byteArrayOf(5); files["/receipts/left.jpg"] = byteArrayOf(6) }
        val receipts = ReceiptImages(receiptFolder).apply { added("/receipts/r1.jpg") }
        assertEquals(0, DataWipe(db, photos, receipts).clearAll())
        assertTrue(receiptFolder.files.isEmpty())
        assertTrue(receipts.waiting.value.isEmpty())
        // One that can't be deleted is counted, so the message never says "All cleared".
        receiptFolder.files["/receipts/stuck.jpg"] = byteArrayOf(7); receiptFolder.refuse = "/receipts/stuck.jpg"
        assertEquals(1, DataWipe(db, photos.also { it.files.clear() }, receipts).clearAll())
    }

    @Test fun onlyTheWordDeleteConfirms() {
        assertTrue(clearAllConfirmed("DELETE"))
        assertTrue(clearAllConfirmed("  DELETE "))
        assertFalse(clearAllConfirmed("delete"))
        assertFalse(clearAllConfirmed("DELET"))
        assertFalse(clearAllConfirmed("DELETE!"))
        assertFalse(clearAllConfirmed(""))
    }
}
