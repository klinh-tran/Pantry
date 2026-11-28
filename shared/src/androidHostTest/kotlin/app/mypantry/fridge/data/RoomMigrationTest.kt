package app.mypantry.fridge.data

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.mypantry.fridge.data.db.SeedCategories
import app.mypantry.fridge.data.db.createDatabase
import app.mypantry.fridge.data.repo.ProductRepo
import app.mypantry.fridge.data.repo.SettingsRepo
import app.mypantry.fridge.data.repo.StockRepo
import app.mypantry.fridge.db.PantryDatabase
import app.mypantry.fridge.domain.Zone
import kotlinx.datetime.LocalDate
import java.io.File
import java.nio.file.Files
import java.util.Properties
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Upgrading a real version-1 database (the released snapshot, with real-looking rows) to the
 * current schema keeps every row and value, then the fill-in pass gives each item its suggested home.
 */
class RoomMigrationTest {
    private val dir = Files.createTempDirectory("pantry-room").toFile()
    @AfterTest fun cleanUp() { dir.deleteRecursively() }

    private val v1Snapshot = File("src/commonMain/sqldelight/databases/1.db")
    private val added = LocalDate(2026, 11, 20)

    private fun JdbcSqliteDriver.exec(sql: String) { execute(null, sql, 0) }

    private fun JdbcSqliteDriver.count(sql: String): Long =
        executeQuery(null, sql, { c -> c.next(); QueryResult.Value(c.getLong(0)!!) }, 0).value

    /** A v1 file as an older app left it: categories, products (one with a barcode and image), stock, alias, settings. */
    private fun v1Database(): JdbcSqliteDriver {
        assertTrue(v1Snapshot.isFile, "missing ${v1Snapshot.absolutePath}")
        val file = File(dir, "pantry.db").also { v1Snapshot.copyTo(it) }
        val d = JdbcSqliteDriver("jdbc:sqlite:${file.path}", Properties().apply { put("foreign_keys", "true") })
        SeedCategories.forEachIndexed { i, c -> d.exec("INSERT INTO Category(name, emoji, sortOrder) VALUES ('${c.name}', '${c.emoji}', $i)") }
        fun cat(name: String) = "(SELECT id FROM Category WHERE name = '$name')"
        d.exec("""INSERT INTO Product(name, brand, variant, barcode, categoryId, officialImageUrl) VALUES
            ('Semi-skimmed milk', 'Cravendale', '2L', '5000128', ${cat("Dairy & eggs")}, 'https://images.openfoodfacts.org/images/products/500/0128/front_en.jpg'),
            ('Chopped tomatoes', 'Napolina', 'Tinned 400g', NULL, ${cat("Cupboard")}, NULL),
            ('Frozen peas', 'Birds Eye', '', NULL, ${cat("Fruit & veg")}, NULL),
            ('Bananas', '', '', NULL, ${cat("Fruit & veg")}, NULL),
            ('Baking potatoes', '', '4 pack', NULL, ${cat("Fruit & veg")}, NULL),
            ('Fresh orange juice', 'Tropicana', 'Smooth', NULL, ${cat("Drinks")}, NULL),
            ('Orange squash', 'Robinsons', 'No added sugar', NULL, ${cat("Drinks")}, NULL),
            ('Sourdough', 'Gail''s', '', NULL, ${cat("Bakery")}, NULL),
            ('Chicken thighs', '', 'Skin on', NULL, ${cat("Meat & fish")}, NULL)""")
        val day = added.toEpochDays()
        d.exec("""INSERT INTO StockItem(productId, qty, unit, addedOn, useByDays, useByDate, userPhotoPath, note) VALUES
            (1, 1.0, NULL, $day, 5, NULL, '/photos/milk.jpg', 'Top shelf'),
            (2, 3.0, 'tins', $day, NULL, ${LocalDate(2028, 1, 1).toEpochDays()}, NULL, ''),
            (2, 1.0, 'tins', ${day - 30}, NULL, ${LocalDate(2027, 6, 1).toEpochDays()}, NULL, 'Older batch'),
            (3, 0.5, 'bags', $day, NULL, NULL, NULL, ''),
            (4, 6.0, NULL, $day, 4, NULL, NULL, '🍌 for smoothies'),
            (5, 4.0, NULL, $day, 14, NULL, NULL, ''),
            (6, 1.0, 'cartons', $day, 7, NULL, NULL, ''),
            (7, 1.0, NULL, $day, NULL, NULL, NULL, ''),
            (8, 1.0, NULL, $day, 3, NULL, NULL, ''),
            (9, 0.0, NULL, $day, 2, NULL, NULL, 'Used, buy more')""")
        d.exec("INSERT INTO ReceiptAlias(rawText, productId) VALUES ('tsc ssk milk 2l', 1)")
        d.exec("INSERT INTO Setting(key, value) VALUES ('theme', 'christmas'), ('streak', '3|2026-11-19'), ('savedCount', '12')")
        return d
    }

    private fun upgrade(d: JdbcSqliteDriver): PantryDatabase {
        PantryDatabase.Schema.migrate(d, 1, PantryDatabase.Schema.version)
        return createDatabase(d)
    }

    @Test fun v1DataSurvivesAndEveryItemGetsItsSuggestedHome() {
        val d = v1Database()
        val before = d.count("SELECT COUNT(*) FROM StockItem") to d.count("SELECT COUNT(*) FROM Product")
        val db = upgrade(d)
        val stock = StockRepo(db)

        // Nothing lost or changed by the migration itself.
        assertEquals(before, d.count("SELECT COUNT(*) FROM StockItem") to d.count("SELECT COUNT(*) FROM Product"))
        val lines = stock.all().sortedBy { it.id }
        assertEquals(listOf(1.0, 3.0, 1.0, 0.5, 6.0, 4.0, 1.0, 1.0, 1.0, 0.0), lines.map { it.qty })
        assertEquals("/photos/milk.jpg", lines[0].userPhotoPath)
        assertEquals("🍌 for smoothies", lines[4].note)
        assertEquals(LocalDate(2027, 6, 1), lines[2].useByDate)
        assertTrue(lines.all { !it.showOwnPhoto && it.location == null && it.shelfOrder == 0L })
        val milk = assertNotNull(ProductRepo(db).byBarcode("5000128"))
        assertEquals("Cravendale" to "2L", milk.brand to milk.variant)
        assertNull(milk.home)
        assertEquals(1L, d.count("SELECT COUNT(*) FROM ReceiptAlias"))
        assertEquals("12", SettingsRepo(db).get("savedCount"))

        // The fill-in pass (run on launch).
        assertEquals(10, stock.placeUnplaced())
        val placed = stock.all().sortedBy { it.id }.map { it.location to it.shelfOrder }
        assertEquals(
            listOf(
                "fridge" to 0L,        // milk
                "cupboard" to 0L,      // chopped tomatoes: "Tinned" is in the variant
                "cupboard" to 1L,      // older batch of the same: next slot
                "freezer" to 0L,       // frozen peas (category Fruit & veg)
                "counter" to 0L,       // bananas
                "under-counter" to 0L, // baking potatoes
                "fridge" to 1L,        // fresh orange juice
                "cupboard" to 2L,      // orange squash
                "counter" to 1L,       // sourdough (Bakery)
                "fridge" to 2L,        // chicken thighs
            ),
            placed,
        )
        assertEquals(0, stock.placeUnplaced()) // running again changes nothing
        assertEquals(placed, stock.all().sortedBy { it.id }.map { it.location to it.shelfOrder })
    }

    @Test fun killedHalfWayLeavesNothingHalfDone() {
        val db = upgrade(v1Database())
        val stock = StockRepo(db)
        // The pass is one transaction: a crash inside it (here: an exception after it ran, in an outer
        // transaction) rolls every placement back, and the next launch simply runs it again.
        assertFailsWith<IllegalStateException> {
            db.transaction {
                stock.placeUnplaced()
                error("app killed")
            }
        }
        assertTrue(stock.all().all { it.location == null })
        assertEquals(10, stock.placeUnplaced())
        assertTrue(stock.all().all { it.location != null })
    }

    @Test fun theUsersChoiceWinsAndIsRemembered() {
        val db = upgrade(v1Database())
        val stock = StockRepo(db)
        val products = ProductRepo(db)
        // Moved by hand before the pass ran: never overridden.
        assertTrue(stock.moveTo(5, Zone.Fridge, products = products)) // bananas in the fridge
        stock.placeUnplaced()
        assertEquals("fridge", stock.byId(5)!!.location)
        assertEquals("fridge", products.byId(4)!!.home)

        // A new batch lands in the bag; "Put away" would use the remembered home.
        val newBananas = stock.add(4, added)
        assertEquals("bag", stock.byId(newBananas)!!.location)
        assertEquals(0, stock.placeUnplaced())
        assertEquals(Zone.Fridge, app.mypantry.fridge.domain.homeFor(products.byId(4)!!.home, "Fruit & veg", "Bananas"))

        // Moving into the bag doesn't change the remembered home; moving a gone item does nothing.
        assertTrue(stock.moveTo(5, Zone.Bag, products = products))
        assertEquals("fridge", products.byId(4)!!.home)
        assertEquals(false, stock.moveTo(9_999, Zone.Fridge, products = products))
        assertFailsWith<IllegalArgumentException> { stock.moveTo(5, Zone.Fridge, shelfOrder = -1, products = products) }
        assertFailsWith<IllegalArgumentException> { products.setHome(4, Zone.Bag) }
    }

    @Test fun undoPutsAUsedUpItemBackInItsPlace() {
        val db = upgrade(v1Database())
        val stock = StockRepo(db)
        val settings = SettingsRepo(db)
        stock.placeUnplaced()
        val before = stock.byId(7)!!
        val used = stock.useUpWithUndo(7, added, settings)!!
        stock.undoUseUp(used, settings)
        assertEquals(before, stock.byId(7))
        assertEquals("fridge" to 1L, before.location to before.shelfOrder)
    }

    @Test fun editingAnItemKeepsItsPlace() {
        val db = upgrade(v1Database())
        val stock = StockRepo(db)
        stock.placeUnplaced()
        val s = stock.byId(1)!!
        stock.update(s.copy(qty = 2.0, note = "Opened"))
        assertEquals("fridge" to 0L, stock.byId(1)!!.let { it.location to it.shelfOrder })
    }
}
