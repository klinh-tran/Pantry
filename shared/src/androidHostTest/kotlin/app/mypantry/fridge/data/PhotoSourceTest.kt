package app.mypantry.fridge.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.mypantry.fridge.data.db.createDatabase
import app.mypantry.fridge.data.repo.CategoryRepo
import app.mypantry.fridge.data.repo.NewStock
import app.mypantry.fridge.data.repo.ProductRepo
import app.mypantry.fridge.data.repo.StockRepo
import app.mypantry.fridge.db.PantryDatabase
import app.mypantry.fridge.ui.imageOrder
import app.mypantry.fridge.ui.toForm
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Photo source: the Open Food Facts image by default, or the user's own photo, stored per line. */
class PhotoSourceTest {
    private val db = createDatabase(
        JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties().apply { put("foreign_keys", "true") })
            .also { PantryDatabase.Schema.create(it) },
    )
    private val categories = CategoryRepo(db).also { it.seedIfEmpty() }
    private val products = ProductRepo(db)
    private val stock = StockRepo(db)
    private val today = LocalDate(2026, 11, 27)
    private val url = "https://images.openfoodfacts.org/images/products/500/0128/front_en.jpg"

    @Test fun defaultIsTheOfficialImageAndTheChoiceIsStored() {
        val dairy = categories.all().first { it.name == "Dairy & eggs" }.id
        val milk = products.insert("Milk", dairy, officialImageUrl = url)
        val id = stock.add(milk, today, userPhotoPath = "/photos/mine.jpg")
        assertFalse(stock.byId(id)!!.showOwnPhoto)

        stock.update(stock.byId(id)!!.copy(showOwnPhoto = true))
        assertTrue(stock.byId(id)!!.showOwnPhoto)
        val entry = runBlocking { stock.observeEntries().first() }.single()
        assertTrue(entry.stock.showOwnPhoto)
        assertTrue(entry.toForm().showOwnPhoto) // the edit sheet opens on the stored choice
    }

    @Test fun newLinesFromTheAddFlowKeepTheChoice() {
        val dairy = categories.all().first { it.name == "Dairy & eggs" }.id
        stock.addAll(listOf(NewStock("Milk", dairy, imageUrl = url, photoPath = "/photos/mine.jpg", showOwnPhoto = true)), today, products)
        assertTrue(stock.all().single().showOwnPhoto)
    }

    @Test fun chosenSourceFirstThenTheOtherAsFallback() {
        assertEquals(listOf(url, "/p.jpg"), imageOrder(url, "/p.jpg", showOwnPhoto = false))
        assertEquals(listOf("/p.jpg", url), imageOrder(url, "/p.jpg", showOwnPhoto = true))
        assertEquals(listOf(url), imageOrder(url, null, showOwnPhoto = true)) // no photo: the image still shows
        assertEquals(listOf("/p.jpg"), imageOrder(null, "/p.jpg", showOwnPhoto = false))
        assertEquals(emptyList(), imageOrder(null, null, showOwnPhoto = true))
    }
}
