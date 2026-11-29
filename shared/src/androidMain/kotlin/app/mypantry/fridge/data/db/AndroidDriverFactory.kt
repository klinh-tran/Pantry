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
private fun stockColumns(db: SQLiteDatabase): Set<String> = columns(db, "StockItem")

private fun columns(db: SQLiteDatabase, table: String): Set<String> =
    db.rawQuery("PRAGMA table_info($table)", null).use { c ->
        val name = c.getColumnIndexOrThrow("name")
        buildSet { while (c.moveToNext()) add(c.getString(name)) }
    }

/**
 * Repairs a database saved by a Room build from before the v1.1 merge ([PreMergeRoomRepair]), in
 * one transaction, before anything else opens it. Checks read-only first, so any other database is
 * never opened for writing here. Returns true if it repaired one. A failed repair changes nothing.
 */
fun repairPreMergeRoomDatabase(context: Context): Boolean {
    val file = context.getDatabasePath(DB_NAME)
    if (!file.isFile) return false
    val needed = runCatching {
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            PreMergeRoomRepair.needed(db.version.toLong(), columns(db, "StockItem"), columns(db, "Product"))
        }
    }.getOrDefault(false)
    if (!needed) return false
    return runCatching {
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.beginTransaction()
            try {
                PreMergeRoomRepair.statements.forEach { db.execSQL(it) }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
        true
    }.getOrDefault(false)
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
