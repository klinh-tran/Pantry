package app.mypantry.fridge.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.mypantry.fridge.data.db.createDatabase
import app.mypantry.fridge.data.repo.CategoryRepo
import app.mypantry.fridge.data.repo.NewStock
import app.mypantry.fridge.data.repo.ProductRepo
import app.mypantry.fridge.data.repo.StockRepo
import app.mypantry.fridge.db.PantryDatabase
import app.mypantry.fridge.domain.PantryEntry
import app.mypantry.fridge.domain.daysLeft
import app.mypantry.fridge.domain.eatSoon
import kotlinx.datetime.LocalDate
import java.util.Properties
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The 999 cap for typed quantities (a bigger one from an old backup stays editable) and typed use-by dates. Made-up items. */
class TypedQtyDateTest {
    private lateinit var categories: CategoryRepo
    private lateinit var products: ProductRepo
    private lateinit var stock: StockRepo
    private val today = LocalDate(2026, 11, 30)

    @BeforeTest fun setUp() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties().apply { put("foreign_keys", "true") })
        PantryDatabase.Schema.create(driver)
        val db = createDatabase(driver)
        categories = CategoryRepo(db).also { it.seedIfEmpty() }
        products = ProductRepo(db)
        stock = StockRepo(db)
    }

    private fun cat() = categories.all().first().id
    private fun pid(name: String = "Rice cakes") = products.insert(name, cat())
    private fun entry(s: app.mypantry.fridge.db.StockItem) = categories.all().first().let { c ->
        PantryEntry(s, products.byId(s.productId)!!, c.name, c.emoji, c.sortOrder)
    }

    @Test fun typedQuantityIsAtMost999() {
        val p = pid()
        stock.add(p, today, qty = 999.0, typed = true)
        assertFailsWith<IllegalArgumentException> { stock.add(p, today, qty = 1000.0, typed = true) }
        assertFailsWith<IllegalArgumentException> { stock.addAll(listOf(NewStock("Rice cakes", cat(), qty = 1000.0)), today, products) }
        stock.addAll(listOf(NewStock("Rice cakes", cat(), qty = 999.0)), today, products)
    }

    @Test fun oldBigQuantityStaysEditable() {
        val id = stock.add(pid(), today, qty = 1500.0) // as an old backup restores it
        val line = stock.byId(id)!!
        // Other fields change; the quantity stays as it was: no error.
        stock.update(line.copy(note = "Top shelf", useByDays = 4))
        assertEquals(1500.0, stock.byId(id)!!.qty)
        assertEquals("Top shelf", stock.byId(id)!!.note)
        // Coming down is fine, going up again over 999 isn't.
        stock.update(line.copy(qty = 1499.0))
        assertFailsWith<IllegalArgumentException> { stock.update(line.copy(qty = 1500.0)) }
        stock.update(line.copy(qty = 20.0))
        assertFailsWith<IllegalArgumentException> { stock.update(line.copy(qty = 1000.0)) }
        assertEquals(20.0, stock.byId(id)!!.qty)
    }

    @Test fun saveEditKeepsAnOldBigQuantity() {
        val p = pid()
        val id = stock.add(p, today, qty = 1500.0)
        stock.saveEdit(stock.byId(id)!!.copy(useByDate = LocalDate(2026, 12, 5), useByDays = null), p, null, products)
        assertEquals(1500.0, stock.byId(id)!!.qty)
        assertEquals(LocalDate(2026, 12, 5), stock.byId(id)!!.useByDate)
    }

    @Test fun stepperStopsAt999AndNeverBelowZero() {
        val id = stock.add(pid(), today, qty = 998.0)
        stock.adjustQty(id, 1.0); assertEquals(999.0, stock.byId(id)!!.qty)
        stock.adjustQty(id, 1.0); assertEquals(999.0, stock.byId(id)!!.qty)
        stock.adjustQty(id, -1.0); assertEquals(998.0, stock.byId(id)!!.qty)
        val big = stock.add(pid("Oat biscuits"), today, qty = 1500.0)
        stock.adjustQty(big, 1.0); assertEquals(1500.0, stock.byId(big)!!.qty) // + does nothing
        stock.adjustQty(big, -1.0); assertEquals(1499.0, stock.byId(big)!!.qty)
        val zero = stock.add(pid("Crumpets"), today, qty = 0.0)
        stock.adjustQty(zero, -1.0); assertEquals(0.0, stock.byId(zero)!!.qty)
    }

    @Test fun typedDateIsStoredAloneAndDrivesEatSoon() {
        val p = pid()
        val ids = stock.addAll(listOf(NewStock("Rice cakes", cat(), useByDate = LocalDate(2026, 12, 2))), today, products)
        val line = stock.byId(ids.single())!!
        assertEquals(LocalDate(2026, 12, 2), line.useByDate)
        assertNull(line.useByDays)
        assertEquals(2, line.daysLeft(today))
        assertTrue(entry(line).eatSoon(today))
        val later = stock.byId(stock.add(p, today, qty = 1.0, useByDate = LocalDate(2026, 12, 20), typed = true))!!
        assertFalse(entry(later).eatSoon(today))
    }

    @Test fun binnedLineKeepsItsTypedDate() {
        val id = stock.add(pid(), today, qty = 2.0, useByDate = LocalDate(2026, 12, 3), typed = true)
        assertTrue(stock.moveToBin(id, 1_000))
        assertTrue(stock.restore(id))
        assertEquals(LocalDate(2026, 12, 3), stock.byId(id)!!.useByDate)
        assertNull(stock.byId(id)!!.useByDays)
    }
}
