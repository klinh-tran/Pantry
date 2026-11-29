package app.mypantry.fridge.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.mypantry.fridge.data.db.createDatabase
import app.mypantry.fridge.data.repo.CategoryRepo
import app.mypantry.fridge.data.repo.ProductRepo
import app.mypantry.fridge.data.repo.StockRepo
import app.mypantry.fridge.db.PantryDatabase
import kotlinx.datetime.LocalDate
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** QA gaps: what deleting a product or a category does to the rows that point at it. */
class ForeignKeyTest {
    private val db = createDatabase(
        JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties().apply { put("foreign_keys", "true") })
            .also { PantryDatabase.Schema.create(it) },
    )
    private val categories = CategoryRepo(db).also { it.seedIfEmpty() }
    private val products = ProductRepo(db)
    private val stock = StockRepo(db)

    @Test fun deletingAProductRemovesItsStockAndReceiptAliases() {
        val pid = products.insert("Milk", categories.all().first().id)
        stock.add(pid, LocalDate(2026, 11, 27))
        products.learnAlias("TS SEMI SKIM MLK", pid)
        products.delete(pid)
        assertEquals(0, stock.all().size)
        assertNull(products.productForAlias("TS SEMI SKIM MLK"))
    }

    @Test fun aCategoryInUseCannotBeDeleted() {
        products.insert("Milk", categories.all().first().id)
        assertFailsWith<Exception> { db.categoryQueries.deleteAll() }
        assertEquals(app.mypantry.fridge.data.db.SeedCategories.size, categories.all().size)
    }
}
