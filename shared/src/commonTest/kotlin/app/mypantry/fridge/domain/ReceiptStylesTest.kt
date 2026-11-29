package app.mypantry.fridge.domain

import app.mypantry.fridge.ui.RECEIPT_ONE_SOURCE_HINT
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Receipt layouts of the common UK chains. Every receipt here is made up: only the chain's name in
 * the header is real (so the shop is detected); branches, addresses, numbers, items and prices are invented.
 */
class ReceiptStylesTest {
    private fun items(vararg pages: String) = ReceiptText.merge(pages.map(ReceiptText::read))
    private fun summary(vararg pages: String) = items(*pages).map { it.raw to it.qty }

    // ---------- The shops ----------

    @Test fun lidl() {
        val text = """
            LIDL
            Example Street Fakeville
            TRNS NO 0000-0000-0000
            App header 01/01/2001
            GBP
            Amount
            SALES
            Snap Peas 001234 x £1.10 2.20 A
            Oat Bars 5 Pack Weight2 x £0.99 1.98 A
            4 Grain Rolls Weight2 x £0.99 1.98 A
            Plum Tomatoes 000777 x £0.50 2.00 A
            Loose Carrots
            0.456 kg x £2.00/kg 0.91 A
            Lidl Plus discount -0.40
            Price cut -0.20
            Sweetcorn Tin 0.65 A
            TOTAL 7.14
            Card 7.14
            VAT A 20% 1.19
            Lidl Plus points 7
            Thank you for shopping
        """.trimIndent()
        assertEquals(
            listOf("Snap Peas" to 2.0, "Oat Bars 5 Pack Weight" to 2.0, "4 Grain Rolls Weight" to 2.0, "Plum Tomatoes" to 4.0, "Loose Carrots" to 1.0, "Sweetcorn Tin" to 1.0),
            summary(text),
        )
        assertTrue(items(text).none { it.check })
    }

    @Test fun tesco() {
        val text = """
            TESCO
            Example Extra
            TS WHOLE MILK 4PT        £1.55
            CASHEW NUTS 200G         £2.10
            Clubcard Price           -£0.60
            CARDAMOM PODS            £1.20
            2 x £1.20
            MULTIBUY SAVING          -£0.50
            SUBTOTAL                 £5.65
            CLUBCARD SAVINGS         -£1.10
            TOTAL                    £4.55
            VISA                     £4.55
            CHANGE DUE               £0.00
            Clubcard points 4
        """.trimIndent()
        assertEquals(listOf("TS WHOLE MILK 4PT" to 1.0, "CASHEW NUTS 200G" to 1.0, "CARDAMOM PODS" to 2.0), summary(text))
        val milk = ReceiptText.guess(items(text)[0])
        assertEquals("Tesco", milk.brand)
        assertEquals("", milk.variant) // "4PT" stays in Read as only
    }

    @Test fun sainsburys() {
        val text = """
            Sainsbury's
            Example Local
            JS FR RNG EGGS 6PK       2.10
            JS CHICKEN BREAST FILLETS 3.50
            NECTAR PRICE SAVING      -0.75
            SAINSBURY'S BASIL         0.80
            BALANCE DUE              6.40
            CONTACTLESS              6.40
            NECTAR POINTS 6
        """.trimIndent()
        assertEquals(listOf("JS FR RNG EGGS 6PK" to 1.0, "JS CHICKEN BREAST FILLETS" to 1.0, "SAINSBURY'S BASIL" to 1.0), summary(text))
        val g = items(text).map(ReceiptText::guess)
        assertEquals(ReceiptGuess("Free range eggs", "Sainsbury's", "", CategoryNames.DAIRY), g[0])
        assertEquals(CategoryNames.FRUIT_VEG, g[2].categoryName)
    }

    @Test fun aldi() {
        val text = """
            ALDI STORES LTD
            Example Road Fakeville
            123456 WHOLE MILK 2 PINTS 1.15 A
            234567 PLAIN FLOUR 1.5KG
             2 x 0.89 1.78 A
            345678 GREEK STYLE YOGURT 1.29 A
            PRICE MATCH -0.10
            TOTAL 4.12
            CARD 4.12
        """.trimIndent()
        assertEquals(listOf("WHOLE MILK 2 PINTS" to 1.0, "PLAIN FLOUR 1.5KG" to 2.0, "GREEK STYLE YOGURT" to 1.0), summary(text))
    }

    @Test fun asda() {
        val text = """
            ASDA
            Example Superstore
            ASDA SEMI SKIMMED MILK   £1.10
            CHANGEABLE LUNCH TUB     £2.00
            ROLLBACK                 -£0.20
            CHEDDAR 400G 2 @ £2.50   £5.00
            BALANCE DUE              £7.90
            CHANGE                   £2.10
            ASDA REWARDS CASHPOT     £0.15
        """.trimIndent()
        assertEquals(listOf("ASDA SEMI SKIMMED MILK" to 1.0, "CHANGEABLE LUNCH TUB" to 1.0, "CHEDDAR 400G" to 2.0), summary(text))
        assertEquals("Asda", ReceiptText.guess(items(text)[0]).brand)
    }

    @Test fun waitrose() {
        val text = """
            WAITROSE & PARTNERS
            Example Branch
            WR BRITISH BACON 300G    3.25
            DILL 25G                 0.80
            CHIVES                   0.80
            MYWAITROSE SAVING       -0.40
            TOTAL                    4.45
            DEBIT CARD               4.45
        """.trimIndent()
        assertEquals(listOf("WR BRITISH BACON 300G" to 1.0, "DILL 25G" to 1.0, "CHIVES" to 1.0), summary(text))
        val g = items(text).map(ReceiptText::guess)
        assertEquals("Waitrose", g[0].brand)
        assertEquals(CategoryNames.FRUIT_VEG, g[1].categoryName)
        assertEquals("", g[1].variant)
        assertEquals(CategoryNames.FRUIT_VEG, g[2].categoryName)
    }

    @Test fun marksAndSpencer() {
        val text = """
            M&S
            MARKS & SPENCER
            Example Simply Food
            M&S STRAWBERRIES 400G    £3.00
            FRUIT GUMS 170G          £2.00
            SPARKS OFFER            -£0.50
            BALANCE TO PAY           £4.50
            VISA CONTACTLESS         £4.50
        """.trimIndent()
        assertEquals(listOf("M&S STRAWBERRIES 400G" to 1.0, "FRUIT GUMS 170G" to 1.0), summary(text))
        assertEquals("M&S", ReceiptText.guess(items(text)[0]).brand)
    }

    @Test fun morrisons() {
        val text = """
            MORRISONS
            Example Way Fakeville
            MORR BAKED BEANS 4X400G  £1.80
            PARSLEY                  £0.65
            MORE CARD SAVING        -£0.30
            BANANAS LOOSE
            0.82 kg @ £0.90/kg       £0.74
            TOTAL                    £2.89
            CASH                     £5.00
            CHANGE                   £2.11
        """.trimIndent()
        assertEquals(listOf("MORR BAKED BEANS 4X400G" to 1.0, "PARSLEY" to 1.0, "BANANAS LOOSE" to 1.0), summary(text))
        val g = items(text).map(ReceiptText::guess)
        assertEquals(ReceiptGuess("Baked beans", "Morrisons", "", CategoryNames.CUPBOARD), g[0])
        assertEquals(CategoryNames.FRUIT_VEG, g[1].categoryName)
    }

    @Test fun coop() {
        val text = """
            Co-op
            Example Food Store
            CO OP CHEDDAR 400G       £3.50
            CORIANDER                £0.70
            MINT                     £0.70
            MEMBER PRICE            -£0.50
            TOTAL TO PAY             £4.40
            APPLE PAY                £4.40
            MEMBERSHIP REWARD        £0.10
        """.trimIndent()
        assertEquals(listOf("CO OP CHEDDAR 400G" to 1.0, "CORIANDER" to 1.0, "MINT" to 1.0), summary(text))
        val g = items(text).map(ReceiptText::guess)
        assertEquals("Co-op", g[0].brand)
        assertEquals(CategoryNames.FRUIT_VEG, g[1].categoryName)
        assertEquals(CategoryNames.FRUIT_VEG, g[2].categoryName)
    }

    @Test fun everyChainIsDetectedFromItsHeader() {
        val headers = mapOf(
            "LIDL GB" to "Lidl", "TESCO STORES LTD" to "Tesco", "Sainsbury's Local" to "Sainsbury's", "ALDI" to "Aldi",
            "ASDA Superstore" to "Asda", "Waitrose & Partners" to "Waitrose", "MARKS & SPENCER" to "M&S", "Morrisons" to "Morrisons",
            "Co-op Food" to "Co-op",
        )
        headers.forEach { (h, shop) -> assertEquals(shop, ReceiptShops.detect(listOf(h))?.name, h) }
        assertNull(ReceiptShops.detect(listOf("HAPPY BASKET GROCERS")))
        assertEquals(9, ReceiptShops.all.size)
    }

    // ---------- Stop and start markers are whole words ----------

    @Test fun itemsThatStartLikeAStopWordAreKept() {
        val text = """
            HAPPY BASKET GROCERS
            CASHEW NUTS              £2.10
            CARDAMOM PODS            £1.20
            CASH & CARRY BASMATI RICE £9.00
            CHANGEABLE NOODLE CUPS   £1.50
            TOTALLY TROPICAL JUICE   £1.40
            VISAGE BEETROOT CRISPS   £1.00
            CARD
            TOTAL                    £16.20
            CASH                     £20.00
            CHANGE                   £3.80
        """.trimIndent()
        assertEquals(
            listOf("CASHEW NUTS", "CARDAMOM PODS", "CASH & CARRY BASMATI RICE", "CHANGEABLE NOODLE CUPS", "TOTALLY TROPICAL JUICE", "VISAGE BEETROOT CRISPS"),
            items(text).map { it.raw },
        )
    }

    @Test fun readingStopsAtTheTotalAndSkipsTheHeader() {
        val text = """
            HAPPY BASKET GROCERS
            Welcome to Example Branch
            Description        Price
            Oat Milk           £1.20
            SUB TOTAL          £1.20
            Rice Cakes         £0.90
            TOTAL              £1.20
            Survey prize draw  £100.00
            Free Coffee        £0.00
        """.trimIndent()
        assertEquals(listOf("Oat Milk"), items(text).map { it.raw })
    }

    // ---------- Quantities ----------

    @Test fun quantityFromLineTotalAndUnitPrice() {
        assertEquals(listOf("Rice Cakes" to 3.0), summary("Rice Cakes 3 x £0.90 £2.70"))
        assertEquals(listOf("Rice Cakes" to 2.0), summary("Rice Cakes 2 x £0.99")) // no total: the printed count
        assertEquals(listOf("Rice Cakes" to 4.0), summary("Rice Cakes\n4 @ £0.50 £2.00"))
        assertEquals(listOf("Rice Cakes" to 2.0), summary("Rice Cakes x£0.99 1.98 A")) // glued "x£"
    }

    @Test fun quantityThatDoesNotDivideIsOneAndChecked() {
        val list = items("Rice Cakes 012345 x £0.99 2.50 A")
        assertEquals(listOf("Rice Cakes" to 1.0), list.map { it.raw to it.qty })
        assertTrue(list[0].check)
        assertTrue(ReceiptText.guess(list[0]).uncertain)
    }

    @Test fun weighedLines() {
        val ok = items("Pak Choi 0.82 kg @ £3.50/kg 2.87 Z")
        assertEquals(listOf("Pak Choi" to 1.0), ok.map { it.raw to it.qty })
        assertFalse(ok[0].check)
        val wrong = items("Loose Onions\n0.456 kg @ £2.00/kg £1.50")
        assertEquals(listOf("Loose Onions" to 1.0), wrong.map { it.raw to it.qty })
        assertTrue(wrong[0].check) // 0.456 × 2.00 isn't 1.50
        assertEquals(listOf("Loose Onions" to 1.0), summary("Loose Onions\n0.456 kg @ £2.00/kg")) // no total
    }

    @Test fun discountsAndMultibuysAreNeverItems() {
        val text = """
            Oat Milk           £1.20
            Oat Milk           £1.20
            MULTIBUY 2 FOR £2   -£0.40
            Meal deal saving    0.50-
            Promo -0.10
            2 FOR £3.00
            Special offer       £0.30
            Reduced fat hummus £1.00
            Reduced to clear   -£0.25
        """.trimIndent()
        assertEquals(listOf("Oat Milk" to 2.0, "Reduced fat hummus" to 1.0), summary(text))
    }

    // ---------- Self-checkout screen ----------

    @Test fun selfCheckoutOneRowPerUnit() {
        val text = """
            Your basket
            4
            Bananas            £0.48
            1 x £0.48
            Bananas            £0.48
            1 x £0.48
            Oat Milk 1L        £1.20
            1 x £1.20
            Bananas            £0.48
            1 x £0.48
            Items 4
            Total £2.64
            Pay
        """.trimIndent()
        assertEquals(listOf("Bananas" to 3.0, "Oat Milk 1L" to 1.0), summary(text))
    }

    // ---------- UK Asian supermarkets ----------

    @Test fun asianSupermarketEnglishOnly() {
        val text = """
            GOLDEN LOTUS ORIENTAL MARKET
            Unit 0 Example Park
            JASMINE RICE 5KG          12.99 Z
            £1.85 LIGHT SOY SAUCE 500ML
            PAK CHOI 0.82 kg @ £3.50/kg 2.87 Z
            INSTANT NOODLES 5PK  2 x 2.40  4.80 Z
            TOFU 400G   1.20 Z
            SUBTOTAL                  23.71
            CARD                      23.71
        """.trimIndent()
        assertEquals(
            listOf("JASMINE RICE 5KG" to 1.0, "LIGHT SOY SAUCE 500ML" to 1.0, "PAK CHOI" to 1.0, "INSTANT NOODLES 5PK" to 2.0, "TOFU 400G" to 1.0),
            summary(text),
        )
    }

    @Test fun asianSupermarketBilingual() {
        val text = """
            金莲 GOLDEN LOTUS ORIENTAL MARKET
            茉莉香米 JASMINE RICE 5KG £12.99 Z
            生抽 LIGHT SOY SAUCE 500ML £1.85 A
            고추장 GOCHUJANG PASTE 500G £3.20 A
            辛 ~ 拉面 ,/ SHIN NOODLES 120G 2 x £1.10 £2.20 A
            白菜 PAK CHOI 0.82kg @ £3.50/kg £2.87 Z
            合计 TOTAL £22.11
        """.trimIndent()
        assertEquals(
            listOf("JASMINE RICE 5KG" to 1.0, "LIGHT SOY SAUCE 500ML" to 1.0, "GOCHUJANG PASTE 500G" to 1.0, "SHIN NOODLES 120G" to 2.0, "PAK CHOI" to 1.0),
            summary(text),
        )
    }

    @Test fun lineWithOnlyNonLatinTextIsKeptForTheUserToName() {
        val text = """
            GOLDEN LOTUS ORIENTAL MARKET
            JASMINE RICE 5KG   £12.99 Z
            豆腐               £1.20 A
            泡菜 2 x £2.50 £5.00 A
            TOTAL £19.19
        """.trimIndent()
        val list = items(text)
        assertEquals(listOf("JASMINE RICE 5KG" to 1.0, "豆腐 £1.20 A" to 1.0, "泡菜 2 x £2.50 £5.00 A" to 2.0), list.map { it.raw to it.qty })
        assertTrue(list[1].noName && list[1].check)
        assertTrue(list[2].noName)
        val g = ReceiptText.guess(list[1])
        assertEquals("", g.name) // left for the user to type; "Read as" shows the line
        assertTrue(g.uncertain)
    }

    // ---------- Never silently dropped ----------

    @Test fun unreadablePricedLinesStayAsCheckThis() {
        val text = """
            HAPPY BASKET GROCERS
            Oat Milk   £1.20
            ?? %%      £0.85 A
            XQ         £2.00
            TOTAL      £4.05
        """.trimIndent()
        val list = items(text)
        assertEquals(3, list.size)
        assertEquals("Oat Milk", list[0].raw)
        assertTrue(list.drop(1).all { it.noName && it.check })
        assertEquals("?? %% £0.85 A", list[1].raw) // "Read as" keeps the price to match against the paper
        assertEquals("XQ £2.00", list[2].raw)
    }

    @Test fun pricedLinesThatLookLikeHeaderTextStayAsCheckThis() {
        val text = """
            HAPPY BASKET GROCERS
            Oat Milk             £1.20
            VITAMIN B12 2PK      £3.00
            BREAD BASKET ROLLS   £1.20
            Customer copy
            TOTAL                £5.40
        """.trimIndent()
        val list = items(text)
        assertEquals(listOf("Oat Milk", "VITAMIN B12 2PK", "BREAD BASKET ROLLS"), list.map { it.raw })
        assertFalse(list[0].check)
        assertTrue(list[1].check && list[2].check)
    }

    @Test fun firstItemSplitOverTwoLines() {
        val text = """
            HAPPY BASKET GROCERS
            OAT MILK BARISTA
            1L                   £1.40
            HOVIS WHLML
            BRD 800G             £1.40
            TOTAL                £2.80
        """.trimIndent()
        assertEquals(listOf("OAT MILK BARISTA 1L" to 1.0, "HOVIS WHLML BRD 800G" to 1.0), summary(text))
        assertFalse(items(text)[0].noName)
    }

    /**
     * What the phone's Latin-only text reader tends to make of Chinese or Korean characters: a few
     * symbols and letters in the same place. The symbols go; a short stray word can be left over.
     */
    @Test fun bilingualReceiptReadAsLatinNoise() {
        val text = """
            GOLDEN LOTUS ORIENTAL MARKET
            #E JASMINE RICE 5KG £12.99 Z
            Ai! ~ LIGHT SOY SAUCE 500ML £1.85 A
            |~^ GOCHUJANG PASTE 500G £3.20 A
            TOTAL £18.04
        """.trimIndent()
        assertEquals(listOf("JASMINE RICE 5KG", "Ai LIGHT SOY SAUCE 500ML", "GOCHUJANG PASTE 500G"), items(text).map { it.raw })
    }

    @Test fun herbsAreFruitAndVeg() {
        listOf("Dill", "Parsley", "Basil", "Coriander", "Mint", "Chives").forEach {
            assertEquals(CategoryNames.FRUIT_VEG, suggestCategory(it), it)
        }
        assertEquals(CategoryNames.SNACKS, suggestCategory("Mint chocolate"))
    }

    @Test fun sizesStayOutOfFlavour() {
        val g = ReceiptText.guess(ReceiptItem("NISSIN CUP NDL CHKN 64G"))
        assertEquals("Chicken", g.variant)
        assertEquals("Cup noodles", g.name)
        assertEquals("", ReceiptText.guess(ReceiptItem("GREEK YOGURT 500G")).variant)
    }

    @Test fun captureScreenWarnsAgainstReadingBoth() {
        assertEquals("Use the final receipt or the checkout screen, not both, or items will be counted twice.", RECEIPT_ONE_SOURCE_HINT)
    }
}
