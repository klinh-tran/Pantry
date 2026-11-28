package app.mypantry.fridge.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.mypantry.fridge.data.db.createDatabase
import app.mypantry.fridge.data.repo.CategoryRepo
import app.mypantry.fridge.data.repo.NewStock
import app.mypantry.fridge.data.repo.ProductRepo
import app.mypantry.fridge.data.repo.StockRepo
import app.mypantry.fridge.db.PantryDatabase
import kotlinx.datetime.LocalDate
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** Typed, scanned and restored text is saved without control or bidi characters (checked in the repositories). */
class SafeTextRepoTest {
    private val db = createDatabase(
        JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties().apply { put("foreign_keys", "true") }).also { PantryDatabase.Schema.create(it) },
    )
    private val cat = CategoryRepo(db).also { it.seedIfEmpty() }.all().first().id
    private val products = ProductRepo(db)
    private val stock = StockRepo(db)
    private val today = LocalDate(2026, 11, 27)

    @Test fun namesBrandsVariantsAndNotesAreCleaned() {
        val id = products.insert("‮Milk\u0000x‏", cat, "Tes\u0085co", "2L⁦⁩")
        val p = products.byId(id)!!
        assertEquals(listOf("Milk x", "Tes co", "2L"), listOf(p.name, p.brand, p.variant))
        products.update(p.copy(name = "Oat‫milk"))
        assertEquals("Oatmilk", products.byId(id)!!.name)
        val s = stock.add(id, today, unit = "pk\u0007", note = "Top\nshelf‮\u0001")
        assertEquals("pk", stock.byId(s)!!.unit)
        assertEquals("Top\nshelf ", stock.byId(s)!!.note) // line breaks stay in notes
    }

    @Test fun aNameOfOnlyInvisibleCharactersIsRefused() {
        assertFailsWith<IllegalArgumentException> { products.insert("‮\u0000‎", cat) }
    }

    @Test fun theAddFlowFindsTheSameProductWithOrWithoutHiddenCharacters() {
        stock.addAll(listOf(NewStock("Milk", cat), NewStock("Mi‎lk", cat)), today, products)
        assertEquals(1, db.productQueries.selectAllProducts().executeAsList().size)
    }
}
