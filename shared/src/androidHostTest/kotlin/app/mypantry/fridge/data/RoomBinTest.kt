package app.mypantry.fridge.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.mypantry.fridge.data.backup.PhotoStore
import app.mypantry.fridge.data.db.createDatabase
import app.mypantry.fridge.data.repo.CategoryRepo
import app.mypantry.fridge.data.repo.ProductRepo
import app.mypantry.fridge.data.repo.StockRepo
import app.mypantry.fridge.db.PantryDatabase
import app.mypantry.fridge.domain.CategoryNames
import app.mypantry.fridge.domain.RoomGeometry
import app.mypantry.fridge.domain.SHELF_STRIDE
import app.mypantry.fridge.domain.Zone
import app.mypantry.fridge.domain.roomLayout
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import java.io.File
import java.nio.file.Files
import java.util.Properties
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The v1.1 bin in the kitchen room, Clear all data, and the v3/v4 -> v5 upgrade with both. */
class RoomBinTest {
    private val db: PantryDatabase = createDatabase(
        JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties().apply { put("foreign_keys", "true") }).also { PantryDatabase.Schema.create(it) },
    )
    private val categories = CategoryRepo(db).apply { seedIfEmpty() }
    private val products = ProductRepo(db)
    private val stock = StockRepo(db)
    private val today = LocalDate(2026, 11, 29)
    private val now = 1_800_000_000_000L
    private val dir = Files.createTempDirectory("pantry-room-bin").toFile()
    @AfterTest fun cleanUp() { dir.deleteRecursively() }
    private fun cat(name: String) = categories.all().first { it.name == name }.id

    private fun item(name: String, zone: Zone, order: Long): Long =
        stock.add(products.insert(name, cat(CategoryNames.DAIRY)), today, location = zone, shelfOrder = order)

    private fun room() = roomLayout(runBlocking { stock.observeEntries().first() }, today)
    private fun tileOf(id: Long) = room().tiles.firstOrNull { it.entry.stock.id == id }

    @Test fun aRestoredItemSaysWhereItWentWhenItsShelfFilledUp() {
        // Back to its own shelf: nothing extra to say.
        val jam = item("Jam", Zone.Fridge, 0)
        assertTrue(stock.moveToBin(jam, now))
        val same = stock.restoreReporting(jam)!!
        assertEquals(app.mypantry.fridge.domain.RestoredSpot.Shelf(0, 0), same.spot)
        assertNull(app.mypantry.fridge.domain.restoredText(same.name, Zone.Fridge, same.spot!!))

        // Its bottom shelf filled up while it was in the bin: it goes one up, and the snackbar says so.
        val milk = item("Milk", Zone.Fridge, 2 * SHELF_STRIDE + 5)
        assertTrue(stock.moveToBin(milk, now))
        (0 until 3).forEach { item("Bottom $it", Zone.Fridge, 2 * SHELF_STRIDE + it) }
        val moved = stock.restoreReporting(milk)!!
        assertEquals(Zone.Fridge, moved.zone)
        assertEquals(app.mypantry.fridge.domain.RestoredSpot.Shelf(1, 2), moved.spot)
        assertEquals("Restored Milk to Fridge, middle shelf (its old spot was taken).",
            app.mypantry.fridge.domain.restoredText(moved.name, Zone.Fridge, moved.spot!!))
        assertEquals(1, room().inZone(Zone.Fridge).count { it.entry.stock.id == milk }) // and that is where the room shows it

        // A full fridge: it goes behind "+N".
        assertTrue(stock.moveToBin(milk, now))
        (0 until 5).forEach { item("More $it", Zone.Fridge, 1 * SHELF_STRIDE + it) }
        val hidden = stock.restoreReporting(milk)!!
        assertTrue(hidden.spot is app.mypantry.fridge.domain.RestoredSpot.Hidden)
        assertTrue("(in +" in app.mypantry.fridge.domain.restoredText(hidden.name, Zone.Fridge, hidden.spot!!)!!)
        assertNull(stock.restoreReporting(milk)) // not in the bin any more
    }

    @Test fun aBinnedItemLeavesTheRoomAndComesBackToItsShelf() {
        val milk = item("Milk", Zone.Fridge, 1 * SHELF_STRIDE + 1) // middle shelf, second place
        val cheese = item("Cheddar", Zone.Fridge, 0)
        val yoghurt = item("Yoghurt", Zone.Fridge, 1 * SHELF_STRIDE)
        val before = tileOf(milk)!!.slot
        assertTrue(stock.moveToBin(milk, now))
        assertNull(tileOf(milk)) // gone from the room
        // While it's away the fridge is rearranged (Put away, a drop): the binned line keeps its place and takes no slot.
        stock.putAway()
        assertEquals(listOf(cheese, yoghurt), room().inZone(Zone.Fridge).map { it.entry.stock.id })
        assertEquals("fridge" to (1 * SHELF_STRIDE + 1), stock.byId(milk)!!.let { it.location to it.shelfOrder })

        assertTrue(stock.restore(milk))
        val back = tileOf(milk)!!
        assertEquals(Zone.Fridge, back.zone)
        assertEquals(before, back.slot) // same shelf, same place
    }

    @Test fun putAwayAndResetNeverMoveBinnedItems() {
        val milk = item("Milk", Zone.Bag, 0)
        stock.moveToBin(milk, now)
        assertNull(stock.putAway()) // nothing in the room to put away
        assertNull(stock.resetRoom())
        assertEquals("bag", stock.byId(milk)!!.location)
    }

    @Test fun aFullShelfOnRestoreUsesTheNextOneDown() {
        val ids = (0 until 3).map { item("Item $it", Zone.Fridge, it.toLong()) } // top shelf full
        stock.moveToBin(ids[0], now)
        val newcomer = item("New", Zone.Fridge, 0) // takes the free top slot meanwhile
        stock.moveToSpot(newcomer, Zone.Fridge, products, RoomGeometry.slot(Zone.Fridge, 0).x + 5, RoomGeometry.slot(Zone.Fridge, 0).y + 5)
        stock.restore(ids[0])
        val back = tileOf(ids[0])!!
        assertEquals(Zone.Fridge, back.zone) // its zone, never lost; next free shelf when its own is full
        assertEquals(4, room().inZone(Zone.Fridge).size)
    }

    @Test fun clearAllDataAlsoClearsTheRoom() {
        val milk = item("Milk", Zone.Freezer, 0)
        stock.moveToSpot(milk, Zone.Counter, products) // remembers a home
        item("Bread", Zone.Bag, 0)
        val photos = object : PhotoStore {
            override fun read(path: String): ByteArray? = null
            override fun save(bytes: ByteArray, extension: String) = "x"
            override fun delete(path: String) {}
        }
        DataWipe(db, photos).clearAll()
        assertTrue(room().tiles.isEmpty())
        assertTrue(db.productQueries.selectAllProducts().executeAsList().none { it.home != null })
        assertEquals(0, stock.placeUnplaced())
    }

    // ---------- Upgrades to v5 ----------

    private fun snapshot(version: Int): File = File(dir, "v$version.db").also { File("src/commonMain/sqldelight/databases/$version.db").copyTo(it) }

    private fun upgrade(file: File, from: Long, fill: (JdbcSqliteDriver) -> Unit): PantryDatabase {
        val d = JdbcSqliteDriver("jdbc:sqlite:${file.path}", Properties().apply { put("foreign_keys", "true") })
        fill(d)
        d.execute(null, "PRAGMA user_version = $from", 0)
        PantryDatabase.Schema.migrate(d, from, PantryDatabase.Schema.version)
        d.execute(null, "PRAGMA user_version = ${PantryDatabase.Schema.version}", 0)
        return createDatabase(d)
    }

    private fun JdbcSqliteDriver.seed(withDeleted: Boolean) {
        execute(null, "INSERT INTO Category(id, name, emoji, sortOrder) VALUES (3, 'Dairy & eggs', '🥛', 2), (6, 'Frozen', '🧊', 5)", 0)
        execute(null, "INSERT INTO Product(id, name, brand, variant, barcode, categoryId, officialImageUrl) VALUES " +
            "(1, 'Milk', 'Tesco', '2L', '5000128', 3, NULL), (2, 'Peas', '', 'Frozen 1kg', NULL, 6, NULL)", 0)
        val cols = "id, productId, qty, unit, addedOn, useByDays, useByDate, userPhotoPath, note, showOwnPhoto" + if (withDeleted) ", deletedAt" else ""
        val del = if (withDeleted) ", NULL" else ""
        val del2 = if (withDeleted) ", $now" else ""
        execute(null, "INSERT INTO StockItem($cols) VALUES " +
            "(7, 1, 1.5, 'bottles', ${today.toEpochDays()}, 5, NULL, '/photos/m.jpg', 'Top shelf', 1$del), " +
            "(8, 2, 1.0, NULL, ${today.toEpochDays()}, NULL, NULL, NULL, '', 0$del2)", 0)
    }

    @Test fun aVersion3DatabaseGoesToVersion5WithNothingLost() {
        val up = upgrade(snapshot(3), 3) { it.seed(withDeleted = false) }
        val s = StockRepo(up)
        val milk = s.byId(7)!!
        assertEquals(listOf(1.5, "bottles", 5L, "/photos/m.jpg", "Top shelf", true), listOf(milk.qty, milk.unit, milk.useByDays, milk.userPhotoPath, milk.note, milk.showOwnPhoto))
        assertNull(milk.deletedAt) // the bin column is there, everything is in the pantry
        assertNull(milk.location) // room columns are there; placed on first launch
        assertEquals(2, s.placeUnplaced())
        assertEquals(listOf("fridge", "freezer"), listOf(s.byId(7)!!.location, s.byId(8)!!.location))
        assertEquals("5000128", ProductRepo(up).byId(1)!!.barcode)
        assertNull(ProductRepo(up).byId(1)!!.home)
    }

    @Test fun aVersion4BinDatabaseGoesToVersion5KeepingTheBin() {
        val up = upgrade(snapshot(4), 4) { it.seed(withDeleted = true) }
        val s = StockRepo(up)
        assertNull(s.byId(7)!!.deletedAt)
        assertEquals(now, s.byId(8)!!.deletedAt) // still in Recently deleted
        assertEquals(2, s.placeUnplaced()) // binned lines get a place too, ready for Restore
        assertEquals(listOf("Milk"), runBlocking { s.observeEntries().first() }.map { it.product.name })
        assertEquals(listOf("Peas"), runBlocking { s.observeBin().first() }.map { it.product.name })
        assertTrue(s.restore(8))
        assertEquals("freezer", s.byId(8)!!.location)
    }
}
