package app.mypantry.fridge.data.db

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import app.cash.sqldelight.db.SqlDriver
import app.mypantry.fridge.db.PantryDatabase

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
