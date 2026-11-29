package app.mypantry.fridge.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.mypantry.fridge.data.db.SeedCategories
import app.mypantry.fridge.data.db.createDatabase
import app.mypantry.fridge.data.repo.CategoryRepo
import app.mypantry.fridge.data.repo.ProductRepo
import app.mypantry.fridge.data.repo.StockRepo
import app.mypantry.fridge.db.PantryDatabase
import app.mypantry.fridge.domain.SauceOffer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** The Sauces category on phones that had the 10 older ones, and the one-time "Move them?". */
class SaucesCategoryTest {
    private val db: PantryDatabase = createDatabase(
        JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties().apply { put("foreign_keys", "true") }).also { PantryDatabase.Schema.create(it) },
    )
    private val categories = CategoryRepo(db)
    private val products = ProductRepo(db)
    private val stock = StockRepo(db)
    private val day = LocalDate(2026, 11, 29)

    /** A phone set up by an older version: the 10 old categories, plus one the user's backup brought. */
    private fun olderPhone() {
        SeedCategories.filter { it.name != "Sauces" }.forEachIndexed { i, c -> db.categoryQueries.insert(c.name, c.emoji, i.toLong()) }
        db.categoryQueries.insert("Baby food", "🍼", 10)
    }

    private fun id(name: String) = categories.all().first { it.name == name }.id

    @Test fun anOlderPhoneGetsSaucesAfterCupboardOnceAndNothingMoves() {
        olderPhone()
        val ketchup = products.insert("Tomato ketchup", id("Cupboard"))
        categories.seedIfEmpty() // launch
        assertEquals(SeedCategories.map { it.name } + "Baby food", categories.all().map { it.name })
        assertEquals((0L..11L).toList(), categories.all().map { it.sortOrder })
        assertEquals("🫙", categories.all().first { it.name == "Sauces" }.emoji)
        assertEquals(id("Cupboard"), db.productQueries.selectById(ketchup).executeAsOne().categoryId) // not moved
        assertEquals(0, categories.ensureBuiltIns()) // the next launch adds nothing
        assertEquals(12, categories.all().size)
    }

    @Test fun aFreshPhoneHasAll11InOrder() {
        categories.seedIfEmpty()
        assertEquals(SeedCategories.map { it.name }, categories.all().map { it.name })
        assertEquals(11, SeedCategories.size)
    }

    @Test fun aCategoryAlreadyNamedSaucesIsKept() {
        olderPhone()
        db.categoryQueries.insert("sauces", "🍅", 11)
        assertEquals(0, categories.ensureBuiltIns())
        assertEquals(1, categories.all().count { it.name.equals("Sauces", ignoreCase = true) })
    }

    @Test fun offerListsSauceLookingItemsInBuiltInCategoriesOnly() = runBlocking {
        olderPhone()
        categories.ensureBuiltIns()
        val ketchup = products.insert("Tomato ketchup", id("Cupboard"), "Squeezy Co")
        val mayo = products.insert("Mayonnaise", id("Dairy & eggs"))
        val babyGravy = products.insert("Gravy granules", id("Baby food")) // a category the user made: left alone
        val sauce = products.insert("Brown sauce", id("Sauces")) // already there
        val pan = products.insert("Sauce pan", id("Other"))
        val crisps = products.insert("Chocolate sauce flavoured crisps", id("Snacks"))
        listOf(ketchup, ketchup, mayo, babyGravy, sauce, pan, crisps).forEach { stock.add(it, day) }
        val offer = SauceOffer.candidates(stock.observeEntries().first())
        assertEquals(listOf("Mayonnaise", "Tomato ketchup"), offer.map { it.name }) // once each, in pantry order
        assertEquals("2 items look like sauces. Move them?", SauceOffer.question(offer.size))
        assertEquals("1 item looks like a sauce. Move it?", SauceOffer.question(1))
    }

    @Test fun movingIsOneStepAndUndoPutsBackOnlyWhatsStillInSauces() {
        olderPhone()
        categories.ensureBuiltIns()
        val ketchup = products.insert("Tomato ketchup", id("Cupboard"))
        val mayo = products.insert("Mayonnaise", id("Dairy & eggs"))
        val pesto = products.insert("Green pesto", id("Fridge ready meals & salad"))
        stock.add(ketchup, day); stock.add(ketchup, day); stock.add(mayo, day)
        val before = products.moveToCategory(setOf(ketchup, mayo, pesto), id("Sauces"))
        assertEquals(mapOf(ketchup to id("Cupboard"), mayo to id("Dairy & eggs"), pesto to id("Fridge ready meals & salad")), before)
        fun catOf(p: Long) = db.productQueries.selectById(p).executeAsOne().categoryId
        assertEquals(listOf(id("Sauces")), listOf(ketchup, mayo, pesto).map(::catOf).distinct())
        // Moved again by hand since: Undo leaves it where it is now.
        products.update(db.productQueries.selectById(pesto).executeAsOne().copy(categoryId = id("Other")))
        assertEquals(2, products.restoreCategories(before, id("Sauces")))
        assertEquals(listOf(id("Cupboard"), id("Dairy & eggs"), id("Other")), listOf(ketchup, mayo, pesto).map(::catOf))
        assertEquals(3, stock.all().size) // every line stays
        assertFailsWith<IllegalArgumentException> { products.moveToCategory(setOf(ketchup), 9999) }
    }
}
