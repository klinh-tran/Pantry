package app.mypantry.fridge.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.mypantry.fridge.data.db.createDatabase
import app.mypantry.fridge.data.repo.CategoryRepo
import app.mypantry.fridge.data.repo.NewStock
import app.mypantry.fridge.data.repo.ProductRepo
import app.mypantry.fridge.data.repo.SettingsRepo
import app.mypantry.fridge.data.repo.StockRepo
import app.mypantry.fridge.db.PantryDatabase
import app.mypantry.fridge.domain.SaveResult
import app.mypantry.fridge.domain.Streak
import kotlin.test.assertIs
import kotlinx.datetime.LocalDate
import java.util.Properties
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AddAndUseUpTest {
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

    private fun cat() = categories.all().first().id

    @Test fun addAllSavesEveryLineAndReusesProducts() {
        val ids = stock.addAll(
            listOf(
                NewStock("Milk", cat(), qty = 2.0, useByDays = 5),
                NewStock("Noodles", cat(), brand = "Nissin", variant = "Chicken"),
                NewStock(" milk ", cat()),
            ),
            today, products,
        )
        assertEquals(3, ids.size)
        assertEquals(3, stock.all().size)
        assertEquals(2, products.search("").size) // "milk" matched the same product
        assertEquals(5L, stock.byId(ids[0])!!.useByDays)
    }

    @Test fun addAllRollsBackWhenOneLineIsInvalid() {
        assertFailsWith<IllegalArgumentException> {
            stock.addAll(listOf(NewStock("Milk", cat()), NewStock("  ", cat())), today, products)
        }
        assertFailsWith<IllegalArgumentException> {
            stock.addAll(listOf(NewStock("Milk", cat()), NewStock("Eggs", cat(), qty = 0.0)), today, products)
        }
        assertFailsWith<IllegalArgumentException> { stock.addAll(emptyList(), today, products) }
        assertTrue(stock.all().isEmpty())
        assertTrue(products.search("").isEmpty())
    }

    @Test fun addAllRollsBackOnDatabaseError() {
        // Unknown category breaks the foreign key on the second line: the first must not stay.
        assertFailsWith<Exception> {
            stock.addAll(listOf(NewStock("Milk", cat()), NewStock("Eggs", 9_999)), today, products)
        }
        assertTrue(stock.all().isEmpty())
    }

    @Test fun useUpDeletesAndBumpsStreakTogether() {
        val pid = products.insert("Milk", cat())
        val a = stock.add(pid, today)
        val b = stock.add(pid, today)
        settings.put(Streak.KEY, Streak(2, LocalDate(2026, 11, 26)).stored)

        assertEquals(Streak(3, today), stock.useUpWithStreak(a, today, settings))
        assertNull(stock.byId(a))
        assertEquals(Streak(3, today), stock.useUpWithStreak(b, today, settings)) // same day: no double count
        assertEquals(Streak(3, today), Streak.fromStored(settings.get(Streak.KEY)))
    }

    @Test fun useUpOfMissingItemChangesNothing() {
        assertNull(stock.useUpWithStreak(42, today, settings))
        assertNull(settings.get(Streak.KEY))
    }

    @Test fun failedSaveKeepsNothingAndRetrySucceeds() {
        val lines = listOf(NewStock("Milk", cat(), qty = 2.0), NewStock("Eggs", 9_999)) // bad category id: DB error
        val first = stock.tryAddAll(lines, today, products)
        assertIs<SaveResult.Failed>(first)
        assertTrue("try again" in first.message.lowercase())
        assertTrue("constraint" !in first.message.lowercase()) // no raw database text
        assertTrue(stock.all().isEmpty())
        assertTrue(products.search("").isEmpty())

        // The review screen kept the lines; the user fixes one and retries.
        val retry = stock.tryAddAll(lines.map { it.copy(categoryId = cat()) }, today, products)
        assertEquals(SaveResult.Saved(2), retry)
        assertEquals(2, stock.all().size)
    }

    @Test fun invalidLineFailsWithReasonInsteadOfThrowing() {
        assertIs<SaveResult.Failed>(stock.tryAddAll(listOf(NewStock("  ", cat())), today, products))
        assertTrue(stock.all().isEmpty())
    }

    @Test fun useUpCountsSavedFromTheBin() {
        val pid = products.insert("Milk", cat())
        stock.useUpWithStreak(stock.add(pid, today), today, settings)
        stock.useUpWithStreak(stock.add(pid, today), today, settings)
        stock.useUpWithStreak(12_345, today, settings) // missing: not counted
        assertEquals(2L, Streak.savedFromStored(settings.get(Streak.SAVED_KEY)))
        assertEquals(0L, Streak.savedFromStored("-4"))
        assertEquals(0L, Streak.savedFromStored("lots"))
    }

    @Test fun corruptStoredStreakStartsAgain() {
        val id = stock.add(products.insert("Milk", cat()), today)
        settings.put(Streak.KEY, "garbage")
        assertEquals(Streak(1, today), stock.useUpWithStreak(id, today, settings))
    }
}
