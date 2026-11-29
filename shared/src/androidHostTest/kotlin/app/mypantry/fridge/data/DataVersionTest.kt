package app.mypantry.fridge.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.mypantry.fridge.data.db.DataVersion
import app.mypantry.fridge.db.PantryDatabase
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The downgrade guard: data saved by a newer app is recognised without changing it. */
class DataVersionTest {
    private val dir = Files.createTempDirectory("pantry-version").toFile()
    @AfterTest fun cleanUp() { dir.deleteRecursively() }

    private fun header(file: File) = ByteArray(100).also { b -> file.inputStream().use { it.read(b) } }

    @Test fun newerOnlyWhenStoredIsAhead() {
        assertFalse(DataVersion.isNewer(null, 3)) // fresh install
        assertFalse(DataVersion.isNewer(2, 3)) // older data: upgraded by migrations
        assertFalse(DataVersion.isNewer(3, 3))
        assertTrue(DataVersion.isNewer(4, 3))
        assertEquals(PantryDatabase.Schema.version, DataVersion.supported)
    }

    @Test fun readsTheVersionFromARealDatabaseFile() {
        val file = File(dir, "pantry.db")
        JdbcSqliteDriver("jdbc:sqlite:${file.path}").use { d ->
            PantryDatabase.Schema.create(d)
            d.execute(null, "PRAGMA user_version = ${PantryDatabase.Schema.version}", 0)
        }
        assertEquals(PantryDatabase.Schema.version, DataVersion.fromHeader(header(file)))

        // A newer app saved it: the check says so, and reading the header changed nothing.
        JdbcSqliteDriver("jdbc:sqlite:${file.path}").use { it.execute(null, "PRAGMA user_version = 99", 0) }
        val before = file.readBytes()
        val stored = DataVersion.fromHeader(header(file))
        assertEquals(99L, stored)
        assertTrue(DataVersion.isNewer(stored, DataVersion.supported))
        assertTrue(before.contentEquals(file.readBytes()))
    }

    @Test fun roomModeDataIsVersion5AndOlderBuildsShowTheNewerVersionScreen() {
        assertEquals(5L, DataVersion.supported) // this build: schema 5 (bin = 4, room mode = 5)
        val file = File(dir, "pantry.db")
        JdbcSqliteDriver("jdbc:sqlite:${file.path}").use { d ->
            PantryDatabase.Schema.create(d)
            d.execute(null, "PRAGMA user_version = ${PantryDatabase.Schema.version}", 0)
        }
        val stored = DataVersion.fromHeader(header(file))
        assertEquals(5L, stored)
        // v1.0.0 knows schema 3 and v1.1.0 schema 4: both must show the "newer version" screen, not open the data.
        val V1_0_0_SUPPORTED = 3L
        val V1_1_0_SUPPORTED = 4L
        assertTrue(DataVersion.isNewer(stored, V1_0_0_SUPPORTED))
        assertTrue(DataVersion.isNewer(stored, V1_1_0_SUPPORTED))
        assertFalse(DataVersion.isNewer(stored, DataVersion.supported)) // and this build opens it normally
    }

    @Test fun notADatabaseGivesNull() {
        assertNull(DataVersion.fromHeader(ByteArray(100)))
        assertNull(DataVersion.fromHeader("SQLite format 3\u0000".encodeToByteArray())) // too short
    }
}
