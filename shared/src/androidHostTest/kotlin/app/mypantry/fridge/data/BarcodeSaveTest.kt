package app.mypantry.fridge.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.mypantry.fridge.data.db.createDatabase
import app.mypantry.fridge.data.repo.CategoryRepo
import app.mypantry.fridge.data.repo.NewStock
import app.mypantry.fridge.data.repo.ProductRepo
import app.mypantry.fridge.data.repo.StockRepo
import app.mypantry.fridge.db.PantryDatabase
import app.mypantry.fridge.domain.SaveResult
import kotlinx.datetime.LocalDate
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Scanned barcodes and images: one product per barcode, never a crash on the unique rule. */
class BarcodeSaveTest {
    private val db = createDatabase(
        JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties().apply { put("foreign_keys", "true") })
            .also { PantryDatabase.Schema.create(it) },
    )
    private val categories = CategoryRepo(db).also { it.seedIfEmpty() }
    private val products = ProductRepo(db)
    private val stock = StockRepo(db)
    private val today = LocalDate(2026, 11, 27)
    private val dairy get() = categories.all().first { it.name == "Dairy & eggs" }.id
    private val img = "https://images.openfoodfacts.org/images/products/520/front_en.jpg"

    @Test fun twoScannedLinesWithTheSameBarcodeMakeOneProduct() {
        val line = NewStock("Greek yoghurt", dairy, "Fage", "500 g", barcode = "5201054017289", imageUrl = img)
        assertIs<SaveResult.Saved>(stock.tryAddAll(listOf(line, line), today, products))
        val p = products.byBarcode("5201054017289")!!
        assertEquals(img, p.officialImageUrl)
        assertEquals(listOf(p.id, p.id), stock.all().map { it.productId })
    }

    @Test fun aPhotoFilledLineWithAScannedBarcodeIsRecognisedNextScan() {
        // Not on Open Food Facts: the manual form kept the barcode, the label filled the rest.
        val line = NewStock("Tangle pasta", dairy, "Samyang", "Creamy bulgogi · 105 g", photoPath = "/photos/a.jpg", barcode = "8801073142336")
        assertIs<SaveResult.Saved>(stock.tryAddAll(listOf(line), today, products))
        val p = products.byBarcode("8801073142336")!! // what the next scan looks up first
        assertEquals(listOf("Tangle pasta", "Samyang", "Creamy bulgogi · 105 g"), listOf(p.name, p.brand, p.variant))
        assertEquals("/photos/a.jpg", stock.all().single().userPhotoPath)
    }

    @Test fun aRenamedScanLineLeavesTheBarcodeWhereItIs() {
        val mine = products.insert("Yoghurt", dairy, barcode = "5201054017289")
        val r = stock.tryAddAll(listOf(NewStock("Greek yoghurt", dairy, "Fage", barcode = "5201054017289")), today, products)
        assertIs<SaveResult.Saved>(r) // no crash, nothing lost
        assertEquals(mine, products.byBarcode("5201054017289")!!.id)
    }

    @Test fun badImageLinkOnAScanLineIsRefusedWithAMessage() {
        val r = stock.tryAddAll(listOf(NewStock("Milk", dairy, imageUrl = "https://evil.example/a.jpg")), today, products)
        assertTrue("Open Food Facts" in assertIs<SaveResult.Failed>(r).message)
        assertTrue(stock.all().isEmpty())
    }

    @Test fun typingABarcodeAnotherProductHasIsAFriendlyError() {
        products.insert("Milk", dairy, barcode = "5000128000006")
        val jam = products.insert("Jam", dairy)
        val e = assertFailsWith<IllegalArgumentException> { products.setBarcode(jam, "5000128000006", strict = true) }
        assertTrue("Milk" in e.message!!)
        assertNull(products.byId(jam)!!.barcode)
    }

    private fun repoint(fromPid: Long, toPid: Long, sid: Long, barcode: String?) =
        stock.saveEdit(stock.byId(sid)!!.copy(productId = toPid), oldPid = fromPid, barcode = barcode, products = products)

    @Test fun repointMovesBarcodeAndImageWhenNothingElseUsesTheOldProduct() {
        val zero = products.insert("Greek yoghurt", dairy, "Fage", "Total 0%", barcode = "5201054017289", officialImageUrl = img)
        val five = products.insert("Greek yoghurt", dairy, "Fage", "Total 5%")
        val sid = stock.add(zero, today)
        repoint(zero, five, sid, "5201054017289")
        assertEquals(five, products.byBarcode("5201054017289")!!.id)
        assertEquals(img, products.byId(five)!!.officialImageUrl)
        assertNull(products.byId(zero)!!.barcode)
    }

    @Test fun repointKeepsTheBarcodeWhenOtherLinesStillUseTheOldProduct() {
        val zero = products.insert("Greek yoghurt", dairy, "Fage", "Total 0%", barcode = "5201054017289", officialImageUrl = img)
        val five = products.insert("Greek yoghurt", dairy, "Fage", "Total 5%")
        val sid = stock.add(zero, today)
        stock.add(zero, today) // another pot of the 0%
        repoint(zero, five, sid, "5201054017289")
        assertEquals(zero, products.byBarcode("5201054017289")!!.id)
        assertEquals(img, products.byId(five)!!.officialImageUrl) // the picture is still copied
        assertEquals(five, stock.byId(sid)!!.productId)
    }

    @Test fun editingTheBarcodeSetsItAndClearingItRemovesIt() {
        val milk = products.insert("Milk", dairy)
        val sid = stock.add(milk, today)
        repoint(milk, milk, sid, "5000128000006")
        assertEquals(milk, products.byBarcode("5000128000006")!!.id)
        repoint(milk, milk, sid, null)
        assertNull(products.byId(milk)!!.barcode)
    }
}
