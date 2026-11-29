package app.mypantry.fridge.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import app.cash.sqldelight.db.SqlDriver
import app.mypantry.fridge.db.PantryDatabase

/**
 * The schema version the pantry was last saved with, or null when there's no database yet (or it
 * can't be read). Opened read-only, so checking never changes anything; the file header is the
 * fallback. Call before [AndroidDriverFactory.create], which would upgrade (or fail on a downgrade).
 * Room-mode data counts as newer whatever its number ([DataVersion.effective]).
 */
fun storedSchemaVersion(context: Context): Long? {
    val file = context.getDatabasePath(DB_NAME)
    if (!file.isFile) return null
    return runCatching {
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            DataVersion.effective(db.version.toLong(), stockColumns(db))
        }
    }.getOrNull() ?: runCatching {
        val header = ByteArray(100).also { b -> file.inputStream().use { it.read(b) } }
        DataVersion.fromHeader(header)
    }.getOrNull()
}

/** StockItem's column names (empty when there is no such table yet). Read-only. */
private fun stockColumns(db: SQLiteDatabase): Set<String> =
    db.rawQuery("PRAGMA table_info(StockItem)", null).use { c ->
        val name = c.getColumnIndexOrThrow("name")
        buildSet { while (c.moveToNext()) add(c.getString(name)) }
    }

class AndroidDriverFactory(private val context: Context) : DriverFactory {
    override fun create(): SqlDriver = AndroidSqliteDriver(
        schema = PantryDatabase.Schema,
        context = context,
        name = DB_NAME,
        callback = object : AndroidSqliteDriver.Callback(PantryDatabase.Schema) {
            override fun onOpen(db: SupportSQLiteDatabase) {
                db.setForeignKeyConstraintsEnabled(true)
            }
        },
    )
}
