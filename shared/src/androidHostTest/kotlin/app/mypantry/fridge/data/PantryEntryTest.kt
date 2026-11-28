package app.mypantry.fridge.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.mypantry.fridge.data.db.createDatabase
import app.mypantry.fridge.data.repo.CategoryRepo
import app.mypantry.fridge.data.repo.ProductRepo
import app.mypantry.fridge.data.repo.StockRepo
import app.mypantry.fridge.db.PantryDatabase
import app.mypantry.fridge.domain.formatQty
import app.mypantry.fridge.domain.HaveAmount
import app.mypantry.fridge.domain.haveAmounts
import app.mypantry.fridge.domain.label
import app.mypantry.fridge.domain.Stamp
import app.mypantry.fridge.domain.stampFor
import app.mypantry.fridge.domain.matches
import kotlin.test.assertNull
import app.mypantry.fridge.domain.sortedForEatSoonEntries
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import java.util.Properties
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class PantryEntryTest {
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

    private fun cat(name: String) = categories.all().first { it.name == name }.id
    private fun entries() = runBlocking { stock.observeEntries().first() }

    @Test fun entriesGroupedInSupermarketOrderThenName() {
        stock.add(products.insert("Crisps", cat("Snacks")), today)
        stock.add(products.insert("milk", cat("Dairy & eggs")), today)
        stock.add(products.insert("Apples", cat("Fruit & veg")), today)
        stock.add(products.insert("Butter", cat("Dairy & eggs")), today)
        val e = entries()
        assertEquals(listOf("Apples", "Butter", "milk", "Crisps"), e.map { it.product.name })
        assertEquals("Dairy & eggs", e[1].categoryName)
        assertEquals("🥛", e[1].categoryEmoji)
    }

    @Test fun findOrCreateReusesSameIdentityOnly() {
        val dairy = cat("Dairy & eggs")
        val a = products.findOrCreate("Yogurt", dairy, "Yeo Valley", "Strawberry")
        val b = products.findOrCreate(" yogurt ", dairy, "yeo valley", "STRAWBERRY")
        val c = products.findOrCreate("Yogurt", dairy, "Yeo Valley", "Vanilla")
        assertEquals(a, b)
        assertEquals(2, products.search("yogurt").size)
        assertNotEquals(a, c)
    }

    @Test fun haveCountSumsStockAndDropsToZeroAfterUseUp() {
        val p = products.insert("Eggs", cat("Dairy & eggs"))
        val s1 = stock.add(p, today, qty = 6.0)
        val s2 = stock.add(p, today, qty = 4.0)
        assertEquals(listOf(HaveAmount(10.0, null)), entries().haveAmounts("egg"))
        assertEquals(emptyList(), entries().haveAmounts("   "))
        stock.useUp(s1); stock.useUp(s2)
        assertEquals(emptyList(), entries().haveAmounts("eggs")) // product row survives, but nothing in stock
    }

    @Test fun stampMatchesWholeWordsOnly() {
        stock.add(products.insert("Sirloin steak", cat("Meat & fish")), today, qty = 2.0)
        stock.add(products.insert("Tea bags", cat("Drinks"), brand = "Yorkshire"), today, qty = 1.0)
        assertEquals(listOf(HaveAmount(1.0, null)), entries().haveAmounts("tea")) // not the steak
        assertEquals(listOf(HaveAmount(2.0, null)), entries().haveAmounts("Steaks"))
        assertEquals(listOf(HaveAmount(1.0, null)), entries().haveAmounts("yorkshire tea"))
        assertEquals(emptyList(), entries().haveAmounts("ste"))
        assertEquals(emptyList(), entries().haveAmounts("tea sirloin")) // every word must be on the same item
    }

    @Test fun stampHasThreeStates() {
        stock.add(products.insert("Eggs", cat("Dairy & eggs")), today, qty = 6.0)
        stock.add(products.insert("Semi-skimmed milk", cat("Dairy & eggs")), today, qty = 0.0)
        assertEquals(Stamp.Have(listOf(HaveAmount(6.0, null))), entries().stampFor("egg"))
        assertNull(entries().stampFor("mil")) // part-word: the list shows Milk, so no "not in pantry"
        assertEquals(Stamp.NotInPantry, entries().stampFor("milk")) // whole word, but none left
        assertEquals(Stamp.NotInPantry, entries().stampFor("xyz"))
        assertNull(entries().stampFor("  "))
    }

    @Test fun stampKeepsUnitsApart() {
        val rice = products.insert("Rice", cat("Cupboard"))
        stock.add(rice, today, qty = 2.0)
        stock.add(rice, today, qty = 500.0, unit = "g")
        stock.add(rice, today, qty = 250.0, unit = "G ")
        stock.add(rice, today, qty = 0.0, unit = "kg") // nothing left: not shown
        val amounts = entries().haveAmounts("rice")
        assertEquals(listOf(HaveAmount(2.0, null), HaveAmount(750.0, "g")), amounts)
        assertEquals("2 and 750 g", amounts.label())
    }

    @Test fun stampAddsWeightsAndVolumesAcrossSpellings() {
        val rice = products.insert("Rice", cat("Cupboard"))
        stock.add(rice, today, qty = 500.0, unit = "g")
        stock.add(rice, today, qty = 1.0, unit = "Kg")
        stock.add(rice, today, qty = 2.0, unit = "pack")
        stock.add(rice, today, qty = 3.0, unit = "x") // a count, like no unit
        val milk = products.insert("Milk", cat("Dairy & eggs"))
        stock.add(milk, today, qty = 1.0, unit = "litre")
        stock.add(milk, today, qty = 500.0, unit = "ml")
        assertEquals("3 and 1.5 kg and 2 packs", entries().haveAmounts("rice").label())
        assertEquals("1.5 l", entries().haveAmounts("milk").label())
        assertEquals("1.5 l", entries().haveAmounts("milk 2l").label()) // amounts typed in the search are ignored
        assertEquals("1.5 l", entries().haveAmounts("2 x Milk").label())
    }

    @Test fun listMatchesWholeWordsAndTheWordBeingTyped() {
        val meat = cat("Meat & fish")
        stock.add(products.insert("Steak", meat), today)
        stock.add(products.insert("Tea", cat("Drinks"), brand = "Yorkshire"), today)
        stock.add(products.insert("Milk", cat("Dairy & eggs")), today)
        fun listed(q: String) = entries().filter { it.matches(q) }.map { it.product.name }.sorted()
        assertEquals(listOf("Tea"), listed("tea")) // never the sTEAk
        assertEquals(listOf("Milk"), listed("mil")) // still typing: start of a word is fine
        assertEquals(emptyList(), listed("mil ")) // finished word must be whole
        assertEquals(emptyList(), listed("ilk")) // never the middle of a word
        assertEquals(listOf("Tea"), listed("yorkshire te"))
        assertEquals(listOf("Steak"), listed("steaks"))
        assertEquals(3, listed("  ").size)
    }

    @Test fun searchWorksInAnyScriptAndFoldsVietnameseAccents() {
        val cupboard = cat("Cupboard")
        stock.add(products.insert("신라면", cupboard, brand = "Nongshim"), today)
        stock.add(products.insert("Bánh chưng", cat("Other")), today)
        stock.add(products.insert("Milk", cat("Dairy & eggs")), today)
        fun listed(q: String) = entries().filter { it.matches(q) }.map { it.product.name }
        assertEquals(listOf("신라면"), listed("신라면")) // not everything, as before
        assertEquals(listOf("신라면"), listed("신라")) // still typing
        assertEquals(emptyList(), listed("라면 ")) // middle of a word, finished
        assertEquals(listOf("Bánh chưng"), listed("banh chung"))
        assertEquals(listOf("Bánh chưng"), listed("bánh"))
        assertEquals(Stamp.Have(listOf(HaveAmount(1.0, null))), entries().stampFor("신라면"))
        assertEquals(Stamp.NotInPantry, entries().stampFor("김치"))
    }

    @Test fun eatSoonOrderOnEntries() {
        val p = products.insert("Ham", cat("Meat & fish"))
        stock.add(p, today, useByDays = 5)
        stock.add(p, today)
        stock.add(p, today.minusDays(3), useByDays = 1)
        val days = entries().sortedForEatSoonEntries().map { it.stock.useByDays }
        assertEquals(listOf(1L, 5L, null), days)
    }

    @Test fun editingOneBatchFlavourLeavesOtherBatchAlone() {
        val dairy = cat("Dairy & eggs")
        val p = products.findOrCreate("Yogurt", dairy, "Yeo Valley", "Strawberry")
        val s1 = stock.add(p, today)
        val s2 = stock.add(p, today)
        val vanilla = products.findOrCreate("Yogurt", dairy, "Yeo Valley", "Vanilla")
        stock.update(stock.byId(s1)!!.copy(productId = vanilla))
        val byId = entries().associateBy { it.stock.id }
        assertEquals("Vanilla", byId[s1]!!.product.variant)
        assertEquals("Strawberry", byId[s2]!!.product.variant)
    }

    @Test fun findOrCreateMovesReusedProductToChosenCategory() {
        val p = products.findOrCreate("Peas", cat("Fruit & veg"))
        assertEquals(p, products.findOrCreate("Peas", cat("Frozen")))
        assertEquals(cat("Frozen"), products.byId(p)!!.categoryId)
    }

    @Test fun formatsQty() {
        assertEquals("6", formatQty(6.0))
        assertEquals("0.5", formatQty(0.5))
    }

    private fun LocalDate.minusDays(n: Int) = LocalDate.fromEpochDays(toEpochDays() - n)
}
