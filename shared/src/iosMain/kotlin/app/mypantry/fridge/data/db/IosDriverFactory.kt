package app.mypantry.fridge.data.db

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.native.NativeSqliteDriver
import app.mypantry.fridge.db.PantryDatabase

class IosDriverFactory : DriverFactory {
    override fun create(): SqlDriver = NativeSqliteDriver(
        schema = PantryDatabase.Schema,
        name = DB_NAME,
        onConfiguration = { it.copy(extendedConfig = it.extendedConfig.copy(foreignKeyConstraints = true)) },
    )
}
