package app.mypantry.fridge.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.mypantry.fridge.data.db.DataVersion
import app.mypantry.fridge.data.db.PreMergeRoomRepair
import app.mypantry.fridge.data.db.createDatabase
import app.mypantry.fridge.data.repo.StockRepo
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.util.Properties
import java.io.File
import java.nio.file.Files
import java.sql.DriverManager
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Room builds from before the v1.1 merge (v2 branch, versionCodes 10–28) saved their room columns as
 * schema "4", the number the bin uses since the merge. Pantry 1.1 refuses that data; Pantry 2 reads it
 * as Room data (and repairs it before opening, see the repair tests).
 */
class LegacyRoomDataTest {
    private val dir = Files.createTempDirectory("pantry-legacy").toFile()
    @AfterTest fun cleanUp() { dir.deleteRecursively() }

    // The fixture is the pre-merge build's schema snapshot with user_version 4, as a phone running that build has it.

    /** user_version and StockItem's columns, read the way the app's read-only check reads them. */
    private fun stored(file: File): Pair<Long, Set<String>> =
        DriverManager.getConnection("jdbc:sqlite:${file.path}").use { c ->
            val version = c.createStatement().executeQuery("PRAGMA user_version").use { it.next(); it.getLong(1) }
            val cols = c.createStatement().executeQuery("PRAGMA table_info(StockItem)").use { r ->
                buildSet { while (r.next()) add(r.getString("name")) }
            }
            version to cols
        }

    private fun copyOf(path: String, name: String) = File(path).copyTo(File(dir, name))

    @Test fun roomColumnsCountAsNewerWhateverTheNumber() {
        val bin = setOf("id", "qty", "deletedAt")
        val room = setOf("id", "qty", "location", "shelfOrder")
        assertEquals(4L, DataVersion.effective(4, bin))
        assertEquals(3L, DataVersion.effective(3, setOf("id", "qty")))
        assertEquals(5L, DataVersion.effective(4, room)) // pre-merge Room build
        assertEquals(5L, DataVersion.effective(5, room + "deletedAt")) // Pantry 2.1
        assertEquals(9L, DataVersion.effective(9, room)) // never lowered
        assertNull(DataVersion.effective(null, room))
        // Pantry 2 reads Room data: never "newer" here (a pre-merge "4" is repaired before opening).
        assertFalse(DataVersion.isNewer(DataVersion.effective(4, room), DataVersion.supported))
        assertFalse(DataVersion.isNewer(DataVersion.effective(4, bin), DataVersion.supported))
    }

    @Test fun aRealPreMergeRoomDatabaseIsRecognisedWithoutChangingIt() {
        val file = copyOf("src/androidHostTest/fixtures/room-v4-pre-merge.db", "pantry.db")
        JdbcSqliteDriver("jdbc:sqlite:${file.path}").use { d ->
            d.execute(null, "INSERT INTO Category(id, name, emoji, sortOrder) VALUES (1, 'Dairy & eggs', '🥛', 0)", 0)
            d.execute(null, "INSERT INTO Product(id, name, categoryId, home) VALUES (1, 'Milk', 1, 'fridge')", 0)
            d.execute(null, "INSERT INTO StockItem(id, productId, qty, addedOn, note, location, shelfOrder) VALUES (7, 1, 2.0, 20000, 'Top', 'fridge', 1001)", 0)
        }
        val before = file.readBytes()
        val (version, cols) = stored(file)
        assertEquals(4L, version)
        assertTrue("location" in cols && "deletedAt" !in cols)
        val effective = DataVersion.effective(version, cols)
        assertEquals(DataVersion.ROOM_MODE_VERSION, effective)
        assertFalse(DataVersion.isNewer(effective, DataVersion.supported)) // Pantry 2 data: not refused here
        assertContentEquals(before, file.readBytes()) // checking changed nothing
    }

    @Test fun thisAppsOwnVersion4DatabaseOpensNormally() {
        val file = copyOf("src/commonMain/sqldelight/databases/4.db", "own.db")
        JdbcSqliteDriver("jdbc:sqlite:${file.path}").use { it.execute(null, "PRAGMA user_version = 4", 0) } // as the app stores it
        val (version, cols) = stored(file)
        assertEquals(4L, DataVersion.effective(version, cols))
        assertFalse(DataVersion.isNewer(DataVersion.effective(version, cols), DataVersion.supported))
    }
    // ---------- The repair (Pantry 2 only) ----------

    private fun columns(file: File, table: String): List<String> =
        DriverManager.getConnection("jdbc:sqlite:${file.path}").use { c ->
            c.createStatement().executeQuery("PRAGMA table_info($table)").use { r -> buildList { while (r.next()) add(r.getString("name") + " " + r.getString("type")) } }
        }

    private fun needed(file: File): Boolean {
        val (version, stockCols) = stored(file)
        val productCols = columns(file, "Product").map { it.substringBefore(' ') }.toSet()
        return PreMergeRoomRepair.needed(version, stockCols, productCols)
    }

    /** Runs the repair the way the app does: every statement in one transaction. */
    private fun repair(file: File) = DriverManager.getConnection("jdbc:sqlite:${file.path}").use { c ->
        c.autoCommit = false
        try {
            c.createStatement().use { st -> PreMergeRoomRepair.statements.forEach { st.execute(it) } }
            c.commit()
        } catch (e: Exception) { c.rollback(); throw e }
    }

    @Test fun aRealPreMergeRoomDatabaseIsRepairedToVersion5WithEveryRowKept() {
        val file = copyOf("src/androidHostTest/fixtures/room-v4-pre-merge.db", "pantry.db")
        JdbcSqliteDriver("jdbc:sqlite:${file.path}", Properties().apply { put("foreign_keys", "true") }).use { d ->
            d.execute(null, "INSERT INTO Category(id, name, emoji, sortOrder) VALUES (1, 'Dairy & eggs', '🥛', 0)", 0)
            d.execute(null, "INSERT INTO Product(id, name, brand, variant, barcode, categoryId, officialImageUrl, home) VALUES (1, 'Milk', 'Cravendale', '2L', '5000128', 1, NULL, 'fridge')", 0)
            d.execute(null, "INSERT INTO StockItem(id, productId, qty, unit, addedOn, useByDays, useByDate, userPhotoPath, note, showOwnPhoto, location, shelfOrder) " +
                "VALUES (7, 1, 1.5, 'bottles', 20419, 5, NULL, '/photos/m.jpg', 'Top shelf', 1, 'fridge', 1001)", 0)
            d.execute(null, "INSERT INTO StockItem(id, productId, qty, addedOn, note, location, shelfOrder) VALUES (9, 1, 1.0, 20420, '', NULL, 0)", 0)
            d.execute(null, "INSERT INTO StockItem(id, productId, qty, addedOn, note) VALUES (40, 1, 1.0, 20420, '')", 0)
            d.execute(null, "DELETE FROM StockItem WHERE id = 40", 0) // the id counter is now ahead of the rows
        }
        assertTrue(needed(file))
        repair(file)

        // Exactly schema 5: same tables, columns, types and order as the snapshot, version 5, nothing broken.
        val snapshot = copyOf("src/commonMain/sqldelight/databases/5.db", "snapshot5.db")
        for (t in listOf("StockItem", "Product", "Category", "ReceiptAlias", "Setting", "BarcodeLookup")) {
            assertEquals(columns(snapshot, t), columns(file, t), t)
        }
        DriverManager.getConnection("jdbc:sqlite:${file.path}").use { c ->
            fun one(sql: String) = c.createStatement().executeQuery(sql).use { it.next(); it.getString(1) }
            assertEquals("5", one("PRAGMA user_version"))
            assertEquals("ok", one("PRAGMA integrity_check"))
            assertEquals("40", one("SELECT seq FROM sqlite_sequence WHERE name = 'StockItem'"))
            assertEquals("1", one("SELECT COUNT(*) FROM sqlite_master WHERE name = 'StockItem_productId'"))
            assertEquals("0", one("SELECT COUNT(*) FROM sqlite_master WHERE name LIKE '%repair%'"))
        }
        assertFalse(needed(file)) // never twice

        // The app reads it as normal schema 5 data: every field where it was, the bin works.
        JdbcSqliteDriver("jdbc:sqlite:${file.path}", Properties().apply { put("foreign_keys", "true") }).use { d ->
            val s = StockRepo(createDatabase(d))
            val milk = s.byId(7)!!
            assertEquals(listOf(1.5, "bottles", 5L, "/photos/m.jpg", "Top shelf", true, null, "fridge", 1001L),
                listOf(milk.qty, milk.unit, milk.useByDays, milk.userPhotoPath, milk.note, milk.showOwnPhoto, milk.deletedAt, milk.location, milk.shelfOrder))
            assertEquals(listOf(7L, 9L), runBlocking { s.observeEntries().first() }.map { it.stock.id }.sorted())
            assertTrue(s.moveToBin(9, 1_800_000_000_000L))
            assertEquals(listOf(9L), runBlocking { s.observeBin().first() }.map { it.stock.id })
            assertNull(s.byId(40))
        }
    }

    @Test fun aNormalVersion5AndABinOnlyVersion4AreNeverRepaired() {
        val v5 = copyOf("src/commonMain/sqldelight/databases/5.db", "v5.db")
        JdbcSqliteDriver("jdbc:sqlite:${v5.path}").use { it.execute(null, "PRAGMA user_version = 5", 0) }
        val v4 = copyOf("src/commonMain/sqldelight/databases/4.db", "v4.db")
        JdbcSqliteDriver("jdbc:sqlite:${v4.path}").use { it.execute(null, "PRAGMA user_version = 4", 0) }
        assertFalse(needed(v5))
        assertFalse(needed(v4))
        assertFalse(PreMergeRoomRepair.needed(null, emptySet(), emptySet())) // fresh install
        assertFalse(PreMergeRoomRepair.needed(5, setOf("location", "shelfOrder"), setOf("home")))
        assertFalse(PreMergeRoomRepair.needed(4, setOf("location", "shelfOrder", "deletedAt"), setOf("home")))
    }
}
