package app.mypantry.fridge.domain

import app.mypantry.fridge.data.lookup.OffSearch
import app.mypantry.fridge.ui.ItemForm
import app.mypantry.fridge.ui.PhotoSuggestUi
import app.mypantry.fridge.ui.packPhoto
import app.mypantry.fridge.ui.photoQuery
import app.mypantry.fridge.ui.withPackPhoto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Receipt photo suggestions: what is sent, and nothing rather than the wrong pack. */
class PhotoSuggestTest {
    private fun img(n: Int) = "https://images.openfoodfacts.org/images/products/$n/front_en.jpg"
    private fun c(name: String, brands: String, qty: String = "", n: Int = 1, image: String? = img(n)) = OffCandidate(name, brands, qty, image)
    private fun q(name: String, brand: String = "", variant: String = "", raw: String? = null) = PhotoSuggest.queryFor(name, brand, variant, raw)
    private fun pick(name: String, brand: String, vararg cs: OffCandidate, variant: String = "") =
        PhotoSuggest.pick(assertNotNull(q(name, brand, variant)), cs.toList())

    // ---- What leaves the phone ----

    @Test fun sizesCountsPricesAndPromotionsAreNeverSent() {
        val query = assertNotNull(q("Pepsi Max 4x330ml offer £3.50 x2", raw = "PEPSI MAX 4X330ML 3.50"))
        assertEquals("pepsi max", query.key)
        assertEquals(listOf("pepsi", "max"), query.words)
        assertEquals(1320.0, query.size)
    }

    @Test fun accentsAndPunctuationAreFoldedAndAtMostSixWordsAreSent() {
        assertEquals("sainsburys creme fraiche", q("Crème fraîche", "Sainsbury's")!!.key)
        val long = q("Tesco finest chunky triple cooked chips with sea salt rosemary garlic")!!
        assertEquals(PhotoSuggest.MAX_WORDS, long.words.size)
        assertEquals("tesco", long.words.first())
    }

    @Test fun genericLinesWithNoBrandGetNoSearch() {
        assertNull(q("Milk"))
        assertNull(q("Bananas", raw = "BANANAS LOOSE 0.98"))
        assertNull(q("Semi skimmed milk 2L"))
        assertNull(q(""))
    }

    @Test fun aKnownBrandInTheNameCounts() {
        assertEquals(listOf("coca", "cola"), q("Coca Cola 2L")!!.brand)
        assertEquals(listOf("cadbury"), q("Cadbury Dairy Milk")!!.brand)
        assertEquals(2000.0, q("Coca Cola 2L")!!.size)
    }

    @Test fun theUrlHasOnlyTheWordsAndFixedParameters() {
        val url = OffSearch.url(q("Pepsi Max", raw = "PEPSI MAX 2L £2.15 CLUBCARD PRICE")!!)
        assertTrue(url.startsWith("https://world.openfoodfacts.org/cgi/search.pl?search_terms=pepsi+max&"))
        listOf("2.15", "clubcard", "2l", "£").forEach { assertFalse(it in url.lowercase(), it) }
    }

    // ---- The match table ----

    @Test fun cokeIsNeverPepsi() =
        assertNull(pick("Coca Cola", "", c("Pepsi", "Pepsi"), c("Pepsi Cola", "Pepsi")))

    @Test fun cokeIsNeverDietCokeOrZero() {
        assertNull(pick("Coca Cola", "", c("Diet Coke", "Coca-Cola"), c("Coca-Cola Zero Sugar", "Coca-Cola")))
        assertNull(pick("Coca Cola", "Coca-Cola", c("Coca-Cola Zero", "Coca-Cola")))
        val ok = pick("Coca Cola", "", c("Diet Coke", "Coca-Cola", n = 1), c("Coca-Cola Original Taste", "Coca-Cola", n = 2))
        assertEquals(img(2), ok?.imageUrl)
    }

    @Test fun pepsiIsNeverPepsiMaxAndPepsiMaxIsNeverCherry() {
        assertNull(pick("Pepsi", "", c("Pepsi Max", "Pepsi"), c("Pepsi Max Cherry", "Pepsi")))
        assertNull(pick("Pepsi Max", "", c("Pepsi Max Cherry", "Pepsi"), c("Pepsi", "Pepsi")))
        assertEquals(img(3), pick("Pepsi Max", "", c("Pepsi Max Cherry", "Pepsi", n = 2), c("Pepsi Max", "Pepsi", n = 3))?.imageUrl)
    }

    @Test fun dairyMilkIsNeverCaramelOrGalaxy() {
        assertNull(pick("Cadbury Dairy Milk", "", c("Dairy Milk Caramel", "Cadbury"), c("Dairy Milk Oreo", "Cadbury")))
        assertNull(pick("Dairy Milk", "Cadbury", c("Smooth Milk Chocolate", "Galaxy"), c("Galaxy Milk", "Galaxy")))
        assertNull(pick("Cadbury Dairy Milk Caramel", "", c("Dairy Milk", "Cadbury")))
        assertEquals(img(5), pick("Cadbury Dairy Milk", "", c("Dairy Milk Caramel", "Cadbury", n = 4), c("Dairy Milk", "Cadbury", n = 5))?.imageUrl)
    }

    @Test fun semiSkimmedIsNeverSkimmedOrWhole() {
        assertNull(pick("Semi skimmed milk", "Tesco", c("Skimmed Milk", "Tesco"), c("Whole Milk", "Tesco")))
        assertNull(pick("Skimmed milk", "Tesco", c("Semi Skimmed Milk", "Tesco")))
        assertEquals(img(6), pick("Semi-skimmed milk", "Tesco", c("Skimmed Milk", "Tesco", n = 7), c("Semi Skimmed Milk", "Tesco", n = 6))?.imageUrl)
    }

    @Test fun storeBrandMustBeThatStore() {
        assertNull(pick("Semi skimmed milk", "Tesco", c("Semi Skimmed Milk", "Sainsbury's"), c("Semi Skimmed Milk", "Asda")))
        assertEquals(img(8), pick("Semi skimmed milk", "Tesco", c("Semi Skimmed Milk", "Asda", n = 9), c("Semi Skimmed Milk", "Tesco, Tesco Everyday", n = 8))?.imageUrl)
    }

    @Test fun pluralsAndNeutralWordsDontMatter() {
        assertNotNull(pick("Hula Hoops", "", c("Hula Hoop Original Multipack", "Hula Hoops")))
        assertNotNull(pick("Heinz baked beans", "", c("Baked Bean", "Heinz")))
    }

    @Test fun anythingAmbiguousShowsNothing() {
        assertNull(q("Cadbury Oreo bar"))                                  // two brands named: which?
        assertNull(pick("Coca Cola", "", c("Coke", "Coca-Cola")))          // "Coke" alone: not sure it's the same
        assertNull(pick("Pepsi Max", "", c("Pepsi Max", "Pepsi", "330 ml"), variant = "1.5L")) // only a can for a bottle
    }

    @Test fun tescoMilkGetsTheTescoPlainMilk() =
        assertEquals(img(1), pick("Tesco milk", "", c("Semi Skimmed Milk", "Tesco", n = 2), c("Milk", "Tesco", n = 1), c("Milk", "Asda", n = 3))?.imageUrl)

    @Test fun sizeTiesPickTheClosestPackAndRejectFarOnes() {
        val a = c("Pepsi Max", "Pepsi", "330 ml", n = 10)
        val b = c("Pepsi Max", "Pepsi", "2 l", n = 11)
        assertEquals(img(11), PhotoSuggest.pick(q("Pepsi Max 2L")!!, listOf(a, b))?.imageUrl)
        assertEquals(img(10), PhotoSuggest.pick(q("Pepsi Max 330ml")!!, listOf(b, a))?.imageUrl)
        assertNull(PhotoSuggest.pick(q("Pepsi Max 2L")!!, listOf(a))) // only a can: a different pack
        assertEquals("Pepsi Max, 2 l", PhotoSuggest.pick(q("Pepsi Max 2L")!!, listOf(b))?.label)
    }

    @Test fun noImageOrAnImageFromElsewhereShowsNothing() {
        assertNull(pick("Pepsi Max", "", c("Pepsi Max", "Pepsi", image = null)))
        assertNull(pick("Pepsi Max", "", c("Pepsi Max", "Pepsi", image = "https://evil.example/pepsi.jpg")))
        assertNull(pick("Pepsi Max", "", c("Pepsi Max", "Pepsi", image = "http://images.openfoodfacts.org/a.jpg")))
    }

    // ---- Parsing hostile replies ----

    @Test fun hostileRepliesNeverThrow() {
        val bodies = listOf("", "null", "[]", "{", "{\"products\":5}", "{\"products\":[1,\"x\",null,[]]}",
            "{\"products\":[{\"product_name\":42,\"brands\":{}}]}", "\u0000‮", "{\"products\":[{\"product_name\":\"\"}]}")
        bodies.forEach { b ->
            val r = OffSearch.parse(200, b)
            if (r is OffSearch.Reply.Results) assertTrue(r.candidates.isEmpty(), b)
        }
        assertIs<OffSearch.Reply.Failed>(OffSearch.parse(429, ""))
        assertIs<OffSearch.Reply.Failed>(OffSearch.parse(503, "{}"))
        assertEquals(OffSearch.Reply.Results(emptyList()), OffSearch.parse(404, "<html>"))
    }

    @Test fun parsedTextIsCleanedAndBadImagesDropped() {
        val body = """{"products":[{"product_name":"Pepsi‮ Max\u0007","brands":"Pepsi","quantity":"2 l",
            "image_front_url":"https://evil.example/x.jpg"},{"product_name_en":"Pepsi Max","product_name":"Pepsi Max FR",
            "brands":"Pepsi","image_front_url":"${img(1)}"}]}"""
        val r = assertIs<OffSearch.Reply.Results>(OffSearch.parse(200, body))
        assertEquals(listOf("Pepsi Max", "Pepsi Max"), r.candidates.map { it.name })
        assertNull(r.candidates[0].imageUrl)
        assertEquals(img(1), r.candidates[1].imageUrl)
    }

    // ---- Which lines show a suggestion ----

    private val line = ItemForm(name = "Pepsi Max", receiptRaw = "PEPSI MAX 2L")
    private val photo = PackPhoto(img(1), "Pepsi Max, 2 l")
    private val ui = PhotoSuggestUi(found = mapOf("pepsi max" to photo))

    @Test fun onlyReceiptLinesWithNoPictureAreAsked() {
        assertNotNull(line.photoQuery())
        assertNull(line.copy(receiptRaw = null).photoQuery())               // typed or scanned line
        assertNull(line.copy(photoPath = "/photos/mine.jpg").photoQuery())  // the user's photo wins
        assertNull(line.copy(imageUrl = img(2)).photoQuery())               // already has an image (scan or alias)
    }

    @Test fun shownUntilUsedDismissedOrRenamed() {
        assertEquals("pepsi max" to photo, line.packPhoto(ui))
        assertNull(line.packPhoto(ui.copy(dismissed = setOf("pepsi max"))))
        assertNull(line.copy(name = "Pepsi Max Cherry").packPhoto(ui))      // edited: that suggestion is gone
        val used = line.withPackPhoto(photo)
        assertEquals(img(1), used.imageUrl)
        assertNull(used.packPhoto(ui))
        assertEquals(line.copy(imageUrl = img(1)), used)                    // only the photo changes; no barcode
    }
}
