package app.mypantry.fridge.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.mypantry.fridge.data.db.SeedCategories
import app.mypantry.fridge.data.db.createDatabase
import app.mypantry.fridge.data.repo.CategoryRepo
import app.mypantry.fridge.data.repo.ProductRepo
import app.mypantry.fridge.data.repo.SettingsRepo
import app.mypantry.fridge.data.repo.StockRepo
import app.mypantry.fridge.db.PantryDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import java.util.Properties
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class RepositoryTest {
    private lateinit var categories: CategoryRepo
    private lateinit var products: ProductRepo
    private lateinit var stock: StockRepo
    private lateinit var settings: SettingsRepo
    private val today = LocalDate(2026, 11, 27)

    @BeforeTest fun setUp() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties().apply { put("foreign_keys", "true") })
        PantryDatabase.Schema.create(driver)
        val db = createDatabase(driver)
        categories = CategoryRepo(db).also { it.seedIfEmpty() }
        products = ProductRepo(db)
        stock = StockRepo(db)
        settings = SettingsRepo(db)
    }

    private fun fruitId() = categories.all().first().id

    @Test fun seedsCategoriesInSupermarketOrderOnce() {
        categories.seedIfEmpty()
        val all = categories.all()
        assertEquals(SeedCategories.map { it.name }, all.map { it.name })
        assertEquals("🥦", all.first().emoji)
        assertEquals("Other", all.last().name)
    }

    @Test fun sameFoodDifferentFlavourIsSeparateProduct() {
        val a = products.insert("Yogurt", fruitId(), brand = "Yeo Valley", variant = "Strawberry")
        val b = products.insert("Yogurt", fruitId(), brand = "Yeo Valley", variant = "Vanilla")
        assertEquals(2, products.search("yogurt").size)
        assertEquals("Vanilla", products.byId(b)!!.variant)
        assertEquals(a + 1, b)
    }

    @Test fun barcodeLookupAndUniqueness() {
        products.insert("Milk", fruitId(), barcode = "5000128")
        assertEquals("Milk", products.byBarcode("5000128")!!.name)
        assertFailsWith<Exception> { products.insert("Other milk", fruitId(), barcode = "5000128") }
    }

    @Test fun stockQtyStepperUseUpAndTotals() {
        val p = products.insert("Eggs", fruitId())
        val s1 = stock.add(p, today, qty = 6.0, useByDays = 14)
        stock.add(p, today, qty = 6.0)
        assertEquals(12.0, stock.totalQty(p))
        stock.setQty(s1, -3.0)
        assertEquals(0.0, stock.byId(s1)!!.qty)
        assertEquals(today, stock.byId(s1)!!.addedOn)
        stock.useUp(s1)
        assertNull(stock.byId(s1))
        assertEquals(6.0, stock.totalQty(p))
    }

    @Test fun deletingProductCascadesToStock() {
        val p = products.insert("Bread", fruitId())
        stock.add(p, today)
        products.delete(p)
        assertEquals(0, stock.all().size)
    }

    @Test fun stockNeedsExistingProduct() {
        assertFailsWith<Exception> { stock.add(999, today) }
    }

    @Test fun receiptAliasLearnsAndNormalises() {
        val p = products.insert("Semi-skimmed milk", fruitId())
        products.learnAlias("  TESCO  SS MILK 2PT ", p)
        assertEquals(p, products.productForAlias("tesco ss milk 2pt"))
        assertNull(products.productForAlias("unknown"))
    }

    @Test fun settingsPutGetObserve() = runBlocking {
        assertNull(settings.get("pantryView"))
        settings.put("pantryView", "Scroll")
        settings.put("pantryView", "Pages")
        assertEquals("Pages", settings.observe("pantryView").first())
    }

    @Test fun observeStockEmits() = runBlocking {
        stock.add(products.insert("Ham", fruitId()), today)
        assertEquals(1, stock.observeAll().first().size)
    }
}
