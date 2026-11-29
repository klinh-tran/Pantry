package app.mypantry.fridge.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.mypantry.fridge.data.db.DataVersion
import app.mypantry.fridge.data.db.createDatabase
import app.mypantry.fridge.data.repo.CategoryRepo
import app.mypantry.fridge.data.repo.ProductRepo
import app.mypantry.fridge.data.repo.StockRepo
import app.mypantry.fridge.db.PantryDatabase
import app.mypantry.fridge.domain.BIN_DAYS
import app.mypantry.fridge.domain.DAY_MS
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import java.io.File
import java.nio.file.Files
import java.util.Properties
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** "Recently deleted": soft delete, restore, delete forever, the 14-day purge and the v3 -> v4 migration. */
class BinTest {
    private val today = LocalDate(2026, 11, 29)
    private val now = 1_800_000_000_000L
    private val db = createDatabase(
        JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties().apply { put("foreign_keys", "true") }).also { PantryDatabase.Schema.create(it) },
    )
    private val categories = CategoryRepo(db).also { it.seedIfEmpty() }
    private val products = ProductRepo(db)
    private val stock = StockRepo(db)
    private val settings = app.mypantry.fridge.data.repo.SettingsRepo(db)
    private val dairy = categories.all().first { it.name == "Dairy & eggs" }.id
    private val dir = Files.createTempDirectory("pantry-bin").toFile()
    @AfterTest fun cleanUp() { dir.deleteRecursively() }

    private fun item(name: String, photo: String? = null, qty: Double = 1.0): Long =
        stock.add(products.findOrCreate(name, dairy), today, qty = qty, useByDays = 3, userPhotoPath = photo)

    private fun live() = runBlocking { stock.observeEntries().first() }.map { it.product.name }
    private fun bin() = runBlocking { stock.observeBin().first() }

    @Test fun deletedItemsLeaveThePantryListsAndCountsButKeepEverything() {
        val milk = item("Milk", photo = "/photos/milk.jpg", qty = 2.0)
        item("Eggs")
        assertTrue(stock.moveToBin(milk, now))
        assertEquals(listOf("Eggs"), live())
        assertEquals(1L, stock.liveCount())
        assertEquals(0.0, stock.totalQty(products.findOrCreate("Milk", dairy))) // search stamp: "you have none"
        assertTrue(stock.photoInUse("/photos/milk.jpg")) // the launch tidy-up must not delete a binned photo
        val binned = bin().single()
        assertEquals(now, binned.stock.deletedAt)
        assertEquals(2.0, binned.stock.qty)
        assertFalse(stock.moveToBin(milk, now + 1)) // already in the bin: its time doesn't change
        assertEquals(now, stock.byId(milk)!!.deletedAt)
    }

    @Test fun restorePutsItBackAsItWas() {
        val milk = item("Milk", photo = "/photos/milk.jpg")
        val before = stock.byId(milk)!!
        stock.moveToBin(milk, now)
        assertTrue(stock.restore(milk))
        assertEquals(before, stock.byId(milk))
        assertEquals(listOf("Milk"), live())
        assertTrue(bin().isEmpty())
        assertFalse(stock.restore(milk)) // not in the bin any more
    }

    @Test fun deleteForeverOnlyTouchesTheBin() {
        val milk = item("Milk", photo = "/photos/milk.jpg")
        assertNull(stock.deleteForever(milk)) // in the pantry: never deleted from here
        assertEquals(listOf("Milk"), live())
        stock.moveToBin(milk, now)
        assertEquals("/photos/milk.jpg", stock.deleteForever(milk))
        assertNull(stock.byId(milk))
        assertFalse(stock.photoInUse("/photos/milk.jpg"))
        assertNull(stock.deleteForever(milk))
    }

    @Test fun purgeRemovesOnlyBinItemsOlderThan14Days() {
        val old = item("Old milk", photo = "/photos/old.jpg")
        val edge = item("Edge milk")
        val fresh = item("Fresh milk")
        val kept = item("Kept milk")
        stock.moveToBin(old, now - BIN_DAYS * DAY_MS - 1)
        stock.moveToBin(edge, now - BIN_DAYS * DAY_MS) // exactly 14 days: still there
        stock.moveToBin(fresh, now - DAY_MS)
        assertEquals(listOf("/photos/old.jpg"), stock.purgeBin(now))
        assertNull(stock.byId(old))
        assertEquals(setOf(edge, fresh), bin().map { it.stock.id }.toSet())
        assertEquals(kept, stock.byId(kept)!!.id) // pantry items are never purged, however old
        assertEquals(emptyList(), stock.purgeBin(now)) // running it again changes nothing
    }

    @Test fun aStaleUseUpOnABinnedItemDoesNothingAndLeavesNothingToUndo() {
        val id = stock.add(products.insert("Milk", categories.all().first().id), today, qty = 2.0)
        assertTrue(stock.moveToBin(id, now))
        assertNull(stock.useUpWithUndo(id, today, settings)) // nothing used up, so no Undo is offered
        assertEquals(listOf(id), runBlocking { stock.observeBin().first() }.map { it.stock.id }) // still in the bin
        assertTrue(runBlocking { stock.observeEntries().first() }.isEmpty()) // never in the pantry
        assertNull(settings.get(app.mypantry.fridge.domain.Streak.KEY)) // no streak for it
        // The stepper can't change it either.
        assertNull(stock.adjustQtyReporting(id, -1.0))
        stock.setQty(id, 9.0)
        assertEquals(2.0, stock.byId(id)!!.qty)
    }

    @Test fun usedUpIsDecidedOnTheStoredAmountSoDoubleTapsCantSkipIt() {
        val id = stock.add(products.insert("Eggs", categories.all().first().id), today, qty = 2.0)
        // Two quick taps: the screen may still show 2 both times, the database doesn't.
        val first = stock.adjustQtyReporting(id, -1.0)!!
        val second = stock.adjustQtyReporting(id, -1.0)!!
        assertEquals(listOf(2.0, 1.0, false), listOf(first.before, first.after, first.reachedZero))
        assertEquals(listOf(1.0, 0.0, true), listOf(second.before, second.after, second.reachedZero))
        assertFalse(stock.adjustQtyReporting(id, -1.0)!!.reachedZero) // already at 0: not asked again
        assertFalse(stock.adjustQtyReporting(id, 1.0)!!.reachedZero)
        val half = stock.add(products.insert("Cheese", categories.all().first().id), today, qty = 0.5)
        assertTrue(stock.adjustQtyReporting(half, -1.0)!!.reachedZero)
        assertNull(stock.adjustQtyReporting(9_999, -1.0))
    }

    @Test fun theDowngradeGuardKnowsVersion5() {
        assertEquals(5L, PantryDatabase.Schema.version) // bin = 4, room mode = 5
        assertEquals(5L, DataVersion.supported)
        assertFalse(DataVersion.isNewer(4, DataVersion.supported)) // v1.1.0 data upgrades
        assertFalse(DataVersion.isNewer(5, DataVersion.supported))
        assertTrue(DataVersion.isNewer(6, DataVersion.supported))
    }

    @Test fun aVersion3DatabaseUpgradesWithEveryItemStillInThePantry() {
        val file = File(dir, "v3.db")
        File("src/commonMain/sqldelight/databases/3.db").copyTo(file)
        JdbcSqliteDriver("jdbc:sqlite:${file.path}", Properties().apply { put("foreign_keys", "true") }).use { d ->
            d.execute(null, "INSERT INTO Category(id, name, emoji, sortOrder) VALUES (1, 'Dairy & eggs', '🥛', 0)", 0)
            d.execute(null, "INSERT INTO Product(id, name, brand, variant, barcode, categoryId, officialImageUrl) VALUES (1, 'Milk', 'Tesco', '2L', '5000128', 1, NULL)", 0)
            d.execute(null, "INSERT INTO StockItem(id, productId, qty, unit, addedOn, useByDays, useByDate, userPhotoPath, note, showOwnPhoto) " +
                "VALUES (7, 1, 1.5, 'bottles', ${today.toEpochDays()}, 5, NULL, '/photos/m.jpg', 'Top shelf', 1)", 0)
            d.execute(null, "PRAGMA user_version = 3", 0)

            PantryDatabase.Schema.migrate(d, 3, PantryDatabase.Schema.version)
            d.execute(null, "PRAGMA user_version = ${PantryDatabase.Schema.version}", 0)

            val upgraded = createDatabase(d)
            val s = StockRepo(upgraded)
            val line = s.byId(7)!!
            assertNull(line.deletedAt)
            assertEquals(listOf(1.5, 5L, "/photos/m.jpg", "Top shelf", true), listOf(line.qty, line.useByDays, line.userPhotoPath, line.note, line.showOwnPhoto))
            assertEquals(listOf("Milk"), runBlocking { s.observeEntries().first() }.map { it.product.name })
            assertTrue(s.moveToBin(7, now)) // the new column works
            assertEquals(1, runBlocking { s.observeBin().first() }.size)
        }
    }
}
