package app.mypantry.fridge.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.mypantry.fridge.data.db.createDatabase
import app.mypantry.fridge.data.repo.CategoryRepo
import app.mypantry.fridge.data.repo.ProductRepo
import app.mypantry.fridge.data.repo.StockRepo
import app.mypantry.fridge.db.PantryDatabase
import app.mypantry.fridge.ui.ItemForm
import app.mypantry.fridge.ui.ItemFormSaver
import androidx.compose.runtime.saveable.SaverScope
import kotlinx.datetime.LocalDate
import java.util.Properties
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class DataSafetyTest {
    private lateinit var categories: CategoryRepo
    private lateinit var products: ProductRepo
    private lateinit var stock: StockRepo
    private val today = LocalDate(2026, 11, 27)

    @BeforeTest fun setUp() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties().apply { put("foreign_keys", "true") })
        PantryDatabase.Schema.create(driver)
        val db = createDatabase(driver)
        categories = CategoryRepo(db).also { it.seedIfEmpty() }
        products = ProductRepo(db)
        stock = StockRepo(db)
    }

    private fun catId() = categories.all().first().id

    @Test fun blankProductNameRejected() {
        assertFailsWith<IllegalArgumentException> { products.insert("   ", catId()) }
        assertFailsWith<IllegalArgumentException> { products.findOrCreate("", catId()) }
        val p = products.insert("Milk", catId())
        assertFailsWith<IllegalArgumentException> { products.update(products.byId(p)!!.copy(name = " ")) }
        assertEquals("Milk", products.byId(p)!!.name)
    }

    @Test fun negativeQtyOrUseByDaysRejected() {
        val p = products.insert("Eggs", catId())
        assertFailsWith<IllegalArgumentException> { stock.add(p, today, qty = -1.0) }
        assertFailsWith<IllegalArgumentException> { stock.add(p, today, useByDays = -1) }
        val s = stock.add(p, today, qty = 2.0, useByDays = 0)
        assertFailsWith<IllegalArgumentException> { stock.update(stock.byId(s)!!.copy(qty = -0.5)) }
        assertFailsWith<IllegalArgumentException> { stock.update(stock.byId(s)!!.copy(useByDays = -3)) }
        assertEquals(2.0, stock.byId(s)!!.qty)
        assertEquals(1, stock.all().size)
    }

    @Test fun adjustQtyIsRelativeAndNeverNegative() {
        val s = stock.add(products.insert("Ham", catId()), today, qty = 1.0)
        repeat(5) { stock.adjustQty(s, 1.0) }
        assertEquals(6.0, stock.byId(s)!!.qty)
        repeat(10) { stock.adjustQty(s, -1.0) }
        assertEquals(0.0, stock.byId(s)!!.qty)
    }

    @Test fun formSaverRoundTrips() {
        val f = ItemForm(7, 3, "Yogurt", "Yeo Valley", "Vanilla", 2, 2.5, null, null, "https://x/y.jpg", "🥛")
        val scope = SaverScope { true }
        val saved = with(ItemFormSaver) { scope.save(f) }!!
        assertEquals(f, ItemFormSaver.restore(saved))
        val dated = f.copy(useByDays = null, addedOn = LocalDate(2026, 11, 20), useByDate = LocalDate(2026, 11, 18), categoryGuessed = true)
        assertEquals(dated, ItemFormSaver.restore(with(ItemFormSaver) { scope.save(dated) }!!))
        val own = f.copy(photoPath = "/photos/a.jpg", showOwnPhoto = true)
        assertEquals(own, ItemFormSaver.restore(with(ItemFormSaver) { scope.save(own) }!!))
    }
}
