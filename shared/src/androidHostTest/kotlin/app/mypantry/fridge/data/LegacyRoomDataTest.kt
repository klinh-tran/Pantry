package app.mypantry.fridge.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.mypantry.fridge.data.db.DataVersion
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
}
