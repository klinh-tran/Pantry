package app.mypantry.fridge.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.mypantry.fridge.data.db.createDatabase
import app.mypantry.fridge.data.lookup.BarcodeAnswer
import app.mypantry.fridge.data.lookup.BarcodeLookupService
import app.mypantry.fridge.data.lookup.answerBarcode
import app.mypantry.fridge.data.lookup.HttpReply
import app.mypantry.fridge.data.lookup.LookupResult
import app.mypantry.fridge.data.lookup.OffFetcher
import app.mypantry.fridge.data.repo.CategoryRepo
import app.mypantry.fridge.data.repo.NewStock
import app.mypantry.fridge.data.repo.ProductRepo
import app.mypantry.fridge.data.repo.StockRepo
import app.mypantry.fridge.db.PantryDatabase
import app.mypantry.fridge.domain.SaveResult
import app.mypantry.fridge.ui.ItemForm
import app.mypantry.fridge.ui.ItemFormSaver
import app.mypantry.fridge.ui.LOOKUP_FIXED
import app.mypantry.fridge.ui.LOOKUP_NONE
import app.mypantry.fridge.ui.LOOKUP_OFF
import app.mypantry.fridge.ui.needsName
import app.mypantry.fridge.ui.notThisProduct
import app.mypantry.fridge.ui.skippedLinesText
import app.mypantry.fridge.ui.withoutLookedUpPhoto
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import java.io.IOException
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Scanned lines: your own product wins, corrections keep the barcode, nameless lines. Made-up items only. */
class ScannedLineTest {
    private val db = createDatabase(
        JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties().apply { put("foreign_keys", "true") })
            .also { PantryDatabase.Schema.create(it) },
    )
    private val categories = CategoryRepo(db).also { it.seedIfEmpty() }
    private val products = ProductRepo(db)
    private val stock = StockRepo(db)
    private val today = LocalDate(2026, 11, 30)
    private val cupboard get() = categories.all().first { it.name == "Cupboard" }.id
    private val code = "12345670"
    private val img = "https://images.openfoodfacts.org/images/products/123/front_en.jpg"

    @Test fun correctingAScannedLineMovesTheBarcodeToWhatYouSaved() {
        // First time: the looked-up (wrong) record was saved as it was.
        assertIs<SaveResult.Saved>(stock.tryAddAll(listOf(NewStock("Snackgurken", cupboard, "Made Up Brand", barcode = code, imageUrl = img, claimBarcode = true)), today, products))
        val wrong = products.byBarcode(code)!!
        // Next scan finds that product (yours wins); you correct the name and save again.
        assertIs<SaveResult.Saved>(stock.tryAddAll(listOf(NewStock("Crunchy gherkins", cupboard, "Pickle Co", barcode = code, claimBarcode = true)), today, products))
        val now = products.byBarcode(code)!!
        assertEquals("Crunchy gherkins", now.name)
        assertNull(products.byId(wrong.id)!!.barcode) // taken off the old one: the unique rule holds
        // Saving the corrected product again changes nothing.
        assertIs<SaveResult.Saved>(stock.tryAddAll(listOf(NewStock("Crunchy gherkins", cupboard, "Pickle Co", barcode = code, claimBarcode = true)), today, products))
        assertEquals(now.id, products.byBarcode(code)!!.id)
    }

    @Test fun aTypedBarcodeNeverMovesOffAnotherProduct() {
        stock.tryAddAll(listOf(NewStock("Oat bar", cupboard, barcode = code, claimBarcode = true)), today, products)
        // Not scanned in this flow (typed or restored): the old rule, the owner keeps it.
        stock.tryAddAll(listOf(NewStock("Rice cakes", cupboard, barcode = code)), today, products)
        assertEquals("Oat bar", products.byBarcode(code)!!.name)
    }

    @Test fun yourOwnProductWinsOverACachedRecord() = runBlocking {
        var asked = 0
        val fetcher = OffFetcher { asked++; HttpReply(200, """{"status":1,"product":{"product_name":"Snackgurken","lang":"de","countries_tags":["en:germany"]}}""") }
        val lookup = BarcodeLookupService(db, fetcher) { today }
        // Nothing of yours yet: Open Food Facts answers (and is cached).
        assertIs<BarcodeAnswer.Off>(answerBarcode(code, { products.byBarcode(it) }, lookup::lookup))
        assertEquals(1, asked)
        stock.tryAddAll(listOf(NewStock("Crunchy gherkins", cupboard, barcode = code, claimBarcode = true)), today, products)
        // Now yours wins, through the same function the view model uses; the record isn't even read.
        val again = assertIs<BarcodeAnswer.Mine>(answerBarcode(code, { products.byBarcode(it) }, lookup::lookup))
        assertEquals("Crunchy gherkins", again.product.name)
        assertEquals(1, asked)
    }

    @Test fun anUnchangedScanNeverTakesAProductsOwnBarcode() {
        // You have the product with barcode Y; another barcode X's record matches it exactly.
        val y = "87654325"
        stock.tryAddAll(listOf(NewStock("Oat bar", cupboard, "Made Up Brand", "4 x 30 g", barcode = y, claimBarcode = true)), today, products)
        stock.tryAddAll(listOf(NewStock("Oat bar", cupboard, "Made Up Brand", "4 x 30 g", barcode = code, claimBarcode = true)), today, products)
        assertEquals("Oat bar", products.byBarcode(y)!!.name) // Y stays yours
        assertNull(products.byBarcode(code)) // X belonged to no one: not forced onto it
    }

    @Test fun twoScannedLinesWithTheSameBarcodeStillMakeOneProduct() {
        val line = NewStock("Greek style yogurt", cupboard, "Made Up Brand", "500 g", barcode = code, imageUrl = img, claimBarcode = true)
        assertIs<SaveResult.Saved>(stock.tryAddAll(listOf(line, line), today, products))
        val p = products.byBarcode(code)!!
        assertEquals(listOf(p.id, p.id), stock.all().map { it.productId })
    }

    @Test fun cachedRecordsKeepTheirNoteAndOldRowsAreAskedOnce() = runBlocking {
        var asked = 0
        var offline = false
        val body = """{"status":1,"product":{"product_name":"Gurken mit Dill","lang":"de","countries_tags":["en:germany"]}}"""
        val lookup = BarcodeLookupService(db, { asked++; if (offline) throw IOException("offline") else HttpReply(200, body) }) { today }
        val first = assertIs<LookupResult.Found>(lookup.lookup(code)).product
        val second = assertIs<LookupResult.Found>(lookup.lookup(code)).product
        assertEquals(1, asked)
        assertEquals(first.note, second.note)
        assertTrue(second.note!!.startsWith("Check this:"))
        // A row cached by an older version (no facts): asked once more, then kept with facts.
        db.barcodeLookupQueries.put("87654325", 1, "Old row", "", "", "pickles", null, today.toEpochDays())
        val fresh = assertIs<LookupResult.Found>(lookup.lookup("87654325")).product
        assertEquals(2, asked)
        assertTrue(fresh.facts != null)
        // If that extra ask fails, the old answer is still used.
        db.barcodeLookupQueries.put("11111115", 1, "Old row", "", "", "pickles", null, today.toEpochDays())
        offline = true
        assertEquals("Old row", assertIs<LookupResult.Found>(lookup.lookup("11111115")).product.name)
    }

    @Test fun notThisProductClearsTheLookedUpDetailsButKeepsTheBarcode() {
        val f = ItemForm(name = "Snackgurken", brand = "Made Up Brand", variant = "370 ml", imageUrl = img, barcode = code, categoryId = cupboard,
            lookupSource = LOOKUP_OFF, lookupNote = "Listed in German. Check the name.")
        val n = f.notThisProduct()
        assertEquals(listOf("", "", ""), listOf(n.name, n.brand, n.variant))
        assertNull(n.imageUrl)
        assertNull(n.lookupNote)
        assertEquals(code, n.barcode)
        assertEquals(LOOKUP_FIXED, n.lookupSource)
        assertTrue(n.needsName)
        // Remove photo keeps the details; your own photo, if any, then shows.
        val p = f.copy(photoPath = "/photos/mine.jpg").withoutLookedUpPhoto()
        assertNull(p.imageUrl)
        assertEquals("Snackgurken", p.name)
        assertTrue(p.showOwnPhoto)
    }

    @Test fun skippedLinesWording() {
        assertNull(skippedLinesText(0, done = true))
        assertEquals("1 line without a name will be skipped.", skippedLinesText(1, done = false))
        assertEquals("2 lines without a name were skipped.", skippedLinesText(2, done = true))
    }

    @Test fun newFormFieldsSurviveRotationAndOldStateStillRestores() {
        val f = ItemForm(name = "Oat bar", barcode = code, lookupSource = LOOKUP_OFF, lookupNote = "Listed in Dutch. Check the name.")
        val saved = with(ItemFormSaver) { androidx.compose.runtime.saveable.SaverScope { true }.save(f)!! }
        assertEquals(f, ItemFormSaver.restore(saved))
        val old = saved.take(24) // saved by the previous version
        assertEquals(f.copy(lookupSource = LOOKUP_NONE, lookupNote = null), ItemFormSaver.restore(old))
    }
}
