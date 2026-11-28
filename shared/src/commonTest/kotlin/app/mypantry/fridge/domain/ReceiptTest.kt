package app.mypantry.fridge.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReceiptTest {
    private fun items(text: String) = ReceiptText.merge(listOf(ReceiptText.read(text)))
    private fun summary(text: String) = items(text).map { it.raw to it.qty }

    /** Fictional shop, address, VAT, card, store and operator numbers; only the product lines matter. */
    private val paperReceipt = """
        HAPPY BASKET GROCERS
        Example Branch
        1 Nowhere Lane
        Faketown ZZ9 9ZZ
        VAT No 000 0000 00
        SEMI SKIM MLK 2L           £1.45
        NISSIN CUP NDL CHKN
          2 @ £1.00                £2.00
        NISSIN CUP NDL SEAFD       £1.00
        INDOMIE MI GRNG            £0.45
        INDOMIE MI GRNG            £0.45
        INDOMIE MI GRNG            £0.45
        BANANAS LOOSE              £0.83
        FAGE TOTAL 0% 500G         £2.50
        MEMBER PRICE              -£0.50
        SUBTOTAL                   £6.63
        TOTAL                      £6.13
        VISA                       £6.13
        MEMBER POINTS 6
        01/01/2001 12:00  ST:0000 OP:00
        THANK YOU FOR SHOPPING
    """.trimIndent()

    @Test fun paperReceipt() {
        assertEquals(
            listOf(
                "SEMI SKIM MLK 2L" to 1.0, "NISSIN CUP NDL CHKN" to 2.0, "NISSIN CUP NDL SEAFD" to 1.0, "INDOMIE MI GRNG" to 3.0,
                "BANANAS LOOSE" to 1.0, "FAGE TOTAL 0% 500G" to 1.0, // "TOTAL" inside a product name isn't a totals line
            ),
            summary(paperReceipt),
        )
    }

    @Test fun suggestionsForPaperReceiptLines() {
        val g = items(paperReceipt).map(ReceiptText::guess)
        assertEquals(ReceiptGuess("Semi skimmed milk", "", "2 l", CategoryNames.DAIRY), g[0])
        assertEquals(ReceiptGuess("Cup noodles", "Nissin", "Chicken", CategoryNames.CUPBOARD), g[1])
        assertEquals("Seafood", g[2].variant)
        assertEquals(ReceiptGuess("Mi goreng", "Indomie", "", CategoryNames.CUPBOARD), g[3])
        assertEquals(ReceiptGuess("Bananas", "", "", CategoryNames.FRUIT_VEG), g[4])
        assertEquals("Fage", g[5].brand)
        assertEquals(CategoryNames.DAIRY, g[5].categoryName)
    }

    /** ML Kit often reads the name column and the price column as separate blocks. */
    @Test fun sainsburysWithPricesInASeparateColumn() {
        val text = """
            Sainsbury's
            SAINSBURYS SUPERMARKETS LTD
            JS WHL MLK 4PT
            JS FR RNG EGGS 6PK
            HOVIS WHLML BRD 800G
            2 x WALKERS CRSPS 6PK
            BALANCE DUE
            1.55
            2.10
            1.40
            3.00
            8.05
            NECTAR POINTS 8
        """.trimIndent()
        val list = items(text)
        assertEquals(
            listOf("JS WHL MLK 4PT" to 1.0, "JS FR RNG EGGS 6PK" to 1.0, "HOVIS WHLML BRD 800G" to 1.0, "WALKERS CRSPS 6PK" to 2.0),
            list.map { it.raw to it.qty },
        )
        val g = list.map(ReceiptText::guess)
        assertEquals(ReceiptGuess("Whole milk", "Sainsbury's", "4 pt", CategoryNames.DAIRY), g[0])
        assertEquals(ReceiptGuess("Free range eggs", "Sainsbury's", "6 pack", CategoryNames.DAIRY), g[1])
        assertEquals(ReceiptGuess("Wholemeal bread", "Hovis", "800 g", CategoryNames.BAKERY), g[2])
        assertEquals(ReceiptGuess("Crisps", "Walkers", "6 pack", CategoryNames.SNACKS), g[3])
    }

    @Test fun selfCheckoutScreen() {
        val text = """
            Your items
            Semi Skimmed Milk 2.27L    £1.65
            Bananas Loose x5           £0.75
            Heinz Baked Beanz 4x415g   £3.50
            Qty 2 Lurpak Spreadable 500g £9.00
            Items in basket: 9
            Total to pay £14.90
            Finish & Pay
            Help
        """.trimIndent()
        assertEquals(
            listOf("Semi Skimmed Milk 2.27L" to 1.0, "Bananas Loose" to 5.0, "Heinz Baked Beanz 4x415g" to 1.0, "Lurpak Spreadable 500g" to 2.0),
            summary(text),
        )
        val g = items(text).map(ReceiptText::guess)
        assertEquals("2.27 l", g[0].variant)
        assertEquals(ReceiptGuess("Baked beans", "Heinz", "4 x 415 g", CategoryNames.CUPBOARD), g[2])
        assertEquals(ReceiptGuess("Spreadable", "Lurpak", "500 g", CategoryNames.DAIRY), g[3])
    }

    @Test fun messyOcr() {
        val text = """
            TS SEMI SKIM MKL 2L   £1.45
            NlSSlN CUP NDL CHKN Z x  £2.00
            HOVIS WHLML
            BRD 800G   £1.40
            SNK BR MLTPK   £2.50
            0.765 kg @ £0.75/kg
            CEREAL BOX    £2.00
            BAG FOR LIFE   £0.10
        """.trimIndent()
        val list = items(text)
        assertEquals(
            listOf("TS SEMI SKIM MKL 2L" to 1.0, "NlSSlN CUP NDL CHKN" to 2.0, "HOVIS WHLML BRD 800G" to 1.0, "SNK BR MLTPK" to 1.0, "CEREAL BOX" to 1.0),
            list.map { it.raw to it.qty },
        )
        val g = list.map(ReceiptText::guess)
        assertEquals("Semi skimmed milk", g[0].name) // swapped letters mended…
        assertTrue(g[0].uncertain) // …so it says "Check this"
        assertEquals(ReceiptGuess("Cup noodles", "Nissin", "Chicken", CategoryNames.CUPBOARD, uncertain = true), g[1]) // l for I, Z for 2
        assertEquals("Wholemeal bread", g[2].name) // split line joined
        assertTrue(g[3].uncertain) // "BR" is unknown shorthand
        assertFalse(g[2].uncertain)
    }

    @Test fun categoryFromTheLinesOtherWordsWhenTheNameHasNone() {
        // "Mi goreng" alone means nothing to the keyword list; the brand still says Cupboard.
        assertEquals(CategoryNames.CUPBOARD, ReceiptText.guess(ReceiptItem("INDOMIE MI GRNG")).categoryName)
        assertEquals(CategoryNames.DAIRY, ReceiptText.guess(ReceiptItem("LURPAK SPREADABLE 500G")).categoryName)
    }

    @Test fun missingQuantitiesAreOne() {
        assertEquals(listOf("Tea bags" to 1.0, "Oat milk" to 1.0), summary("Tea bags\nOat milk"))
    }

    @Test fun longReceiptInTwoOverlappingPhotos() {
        val top = ReceiptText.read("TS SEMI SKIM MLK 2L £1.45\nINDOMIE MI GRNG £0.45\nINDOMIE MI GRNG £0.45\nBANANAS LOOSE £0.83")
        val bottom = ReceiptText.read("INDOMIE MI GRNG £0.45\nBANANAS LOOSE £0.83\nHOVIS WHLML BRD 800G £1.40\nTOTAL £4.58")
        assertEquals(
            listOf("TS SEMI SKIM MLK 2L" to 1.0, "INDOMIE MI GRNG" to 2.0, "BANANAS LOOSE" to 1.0, "HOVIS WHLML BRD 800G" to 1.0),
            ReceiptText.merge(listOf(top, bottom)).map { it.raw to it.qty },
        )
    }

    @Test fun nothingButTotalsGivesNoLines() {
        assertTrue(items("TOTAL £4.00\nVISA £4.00\nCHANGE £0.00\n12/11/2026 10:01").isEmpty())
        assertTrue(items("").isEmpty())
    }

    @Test fun aliasKeyIgnoresCaseSpacingAndLookAlikes() {
        assertEquals(ReceiptText.key("NISSIN CUP NDL CHKN"), ReceiptText.key(" nlssln  cup ndl chkn "))
    }
}
