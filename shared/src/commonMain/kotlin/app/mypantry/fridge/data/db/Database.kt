package app.mypantry.fridge.data.db

import app.cash.sqldelight.ColumnAdapter
import app.cash.sqldelight.db.SqlDriver
import app.mypantry.fridge.db.PantryDatabase
import app.mypantry.fridge.db.StockItem
import kotlinx.datetime.LocalDate

/** Platform supplies a driver with foreign keys enabled. */
fun interface DriverFactory {
    fun create(): SqlDriver
}

const val DB_NAME = "pantry.db"

object LocalDateAdapter : ColumnAdapter<LocalDate, Long> {
    override fun decode(databaseValue: Long): LocalDate = LocalDate.fromEpochDays(databaseValue)
    override fun encode(value: LocalDate): Long = value.toEpochDays()
}

fun createDatabase(driver: SqlDriver): PantryDatabase = PantryDatabase(
    driver = driver,
    StockItemAdapter = StockItem.Adapter(
        addedOnAdapter = LocalDateAdapter,
        useByDateAdapter = LocalDateAdapter,
    ),
)
