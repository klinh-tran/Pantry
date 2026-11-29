package app.mypantry.fridge.domain

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * Receipts as ML Kit really returns them: one block per column (names, then unit prices, then line
 * totals, then VAT letters), each line with its corner points, in ML Kit's block order. The geometry
 * follows that layout; every word, price and number is made up.
 */
class ReceiptRowsTest {

    // ---------- Fixture building ----------

    /** One ML Kit line: a box from [left],[top] to [right],[bottom], corners clockwise from the top-left. */
    private fun piece(text: String, left: Int, top: Int, right: Int, bottom: Int, block: Int, line: Int = 0) = TextPiece(
        text,
        listOf(Pt(left.toFloat(), top.toFloat()), Pt(right.toFloat(), top.toFloat()), Pt(right.toFloat(), bottom.toFloat()), Pt(left.toFloat(), bottom.toFloat())),
        block, line,
    )

    /** A layout whose plain text is ML Kit's: blocks in order, lines in order. */
    private fun layout(pieces: List<TextPiece>) =
        TextLayout(pieces.sortedWith(compareBy({ it.block }, { it.line })).joinToString("\n") { it.text }, pieces)

    /** Column pieces: each (text, row index) as its own line in [block], at x [left]..[right]. */
    private fun column(block: Int, left: Int, right: Int, rowTop: (Int) -> Int, h: Int, vararg cells: Pair<String, Int>) =
        cells.mapIndexed { i, (t, r) -> piece(t, left, rowTop(r), right, rowTop(r) + h, block, i) }

    /** The whole photo turned by [degrees] about its middle (a tilted photo). */
    private fun TextLayout.rotated(degrees: Double, cx: Float = 540f, cy: Float = 1200f): TextLayout {
        val a = degrees * PI / 180; val c = cos(a).toFloat(); val s = sin(a).toFloat()
        return copy(pieces = pieces.map { p ->
            p.copy(corners = p.corners.map { Pt(cx + (it.x - cx) * c - (it.y - cy) * s, cy + (it.x - cx) * s + (it.y - cy) * c) })
        })
    }

    /** Curved paper: the slope drifts from 0 to [maxDegrees] and back down the page (each line stays straight). */
    private fun TextLayout.curved(maxDegrees: Double, pageHeight: Float = 2400f): TextLayout = copy(pieces = pieces.map { p ->
        val midY = p.corners.map { it.y }.average()
        val t = tan(maxDegrees * PI / 180 * sin(PI * midY / pageHeight)).toFloat()
        p.copy(corners = p.corners.map { Pt(it.x, it.y + it.x * t) })
    })

    /** ML Kit's blocks and lines in another order. */
    private fun TextLayout.shuffled(seed: Int) = copy(pieces = pieces.shuffled(Random(seed)))

    private fun items(vararg pages: TextLayout) = ReceiptText.merge(pages.map { ReceiptText.read(it) }).map { it.raw to it.qty }

    /** Straight, tilted both ways, curved and shuffled: always the same items. */
    private fun assertEveryVariant(expected: List<Pair<String, Double>>, l: TextLayout) {
        assertEquals(expected, items(l), "straight")
        for (deg in listOf(3.0, -3.0, 6.0, -6.0, 10.0, -10.0)) assertEquals(expected, items(l.rotated(deg)), "rotated $deg°")
        assertEquals(expected, items(l.curved(4.0)), "curved")
        assertEquals(expected, items(l.curved(-4.0).rotated(5.0)), "curved and tilted")
        for (seed in 1..5) assertEquals(expected, items(l.shuffled(seed)), "shuffled $seed")
    }

    // ---------- A digital receipt in columns (Lidl-style app screenshot, 1080 px wide) ----------

    private val columnsReceipt: TextLayout by lazy {
        val top = { r: Int -> 700 + r * 64 }
        val h = 38
        val header = listOf(
            piece("LIDL", 440, 120, 640, 200, 0),
            piece("Example Street Fakeville", 280, 240, 800, 280, 1),
            piece("01/01/2001 12:00", 60, 330, 420, 368, 2),
            piece("TRNS NO 0000-0000", 600, 330, 1020, 368, 3),
            piece("GBP", 880, 560, 960, 598, 4),
            piece("Amount", 60, 620, 260, 658, 5, 0),
            piece("SALES", 60, 560, 220, 598, 5, 1),
        )
        val names = column(
            10, 60, 600, top, h,
            "Snap Peas 001234 x" to 0, "4 Grain Rolls Weight2 x" to 1, "Plum Tomatoes 000777 x" to 2, "Sweetcorn Tin" to 3,
            "Loose Carrots" to 4, "0.456 kg x £2.00/kg" to 5, "Lidl Plus discount" to 6, "TOTAL" to 8, "Card" to 9,
        )
        val unitPrices = column(11, 640, 760, top, h, "£1.10" to 0, "£0.99" to 1, "£0.50" to 2)
        val totals = column(12, 860, 960, top, h, "2.20" to 0, "1.98" to 1, "2.00" to 2, "0.65" to 3, "0.91" to 5, "-0.40" to 6, "7.34" to 8, "7.34" to 9)
        val vat = column(13, 990, 1020, top, h, "A" to 0, "A" to 1, "A" to 2, "A" to 3, "A" to 5)
        layout(header + names + unitPrices + totals + vat)
    }

    @Test fun columnsBecomeRows() {
        assertEquals(
            listOf(
                "LIDL", "Example Street Fakeville", "01/01/2001 12:00 TRNS NO 0000-0000", "SALES GBP", "Amount",
                "Snap Peas 001234 x £1.10 2.20 A", "4 Grain Rolls Weight2 x £0.99 1.98 A", "Plum Tomatoes 000777 x £0.50 2.00 A",
                "Sweetcorn Tin 0.65 A", "Loose Carrots", "0.456 kg x £2.00/kg 0.91 A", "Lidl Plus discount -0.40", "TOTAL 7.34", "Card 7.34",
            ),
            ReceiptRows.rows(columnsReceipt.pieces),
        )
    }

    @Test fun columnsReceiptItems() {
        val expected = listOf("Snap Peas" to 2.0, "4 Grain Rolls Weight" to 2.0, "Plum Tomatoes" to 4.0, "Sweetcorn Tin" to 1.0, "Loose Carrots" to 1.0)
        assertEveryVariant(expected, columnsReceipt)
        // What the plain text alone gave (names, then prices): junk lines and quantity 1.
        assertNotEquals(expected, ReceiptText.merge(listOf(ReceiptText.read(columnsReceipt.text))).map { it.raw to it.qty })
    }

    // ---------- A self-checkout screen photo (two-line rows, item-count badges) ----------

    private val checkoutScreen: TextLayout by lazy {
        val pieces = mutableListOf(
            piece("Your basket", 60, 120, 400, 170, 0),
            piece("4", 430, 120, 470, 170, 1), // the item-count badge
        )
        val names = listOf("Bananas", "Bananas", "Oat Milk 1L", "Bananas")
        val prices = listOf("£0.48", "£0.48", "£1.20", "£0.48")
        names.forEachIndexed { i, n ->
            val y = 300 + i * 150
            pieces += piece(n, 140, y, 520, y + 44, 10 + i, 0)
            pieces += piece("1 x ${prices[i]}", 140, y + 56, 380, y + 90, 10 + i, 1) // the sub-line
            pieces += piece(prices[i], 860, y + 10, 1000, y + 56, 30 + i) // between the two lines, nearer the name
            pieces += piece("1", 60, y + 20, 92, y + 52, 50 + i) // a count badge on the thumbnail
        }
        pieces += piece("Items 4", 60, 960, 300, 1004, 60)
        pieces += piece("Total £2.64", 640, 960, 1000, 1004, 61)
        pieces += piece("Pay", 440, 1100, 560, 1150, 62)
        layout(pieces)
    }

    @Test fun checkoutScreenRowsAndBadges() {
        assertEquals(
            // Only the item list: the heading, the count, the total and the Pay button are left out.
            listOf("Bananas £0.48", "1 x £0.48", "Bananas £0.48", "1 x £0.48", "Oat Milk 1L £1.20", "1 x £1.20", "Bananas £0.48", "1 x £0.48"),
            ReceiptRows.rows(checkoutScreen.pieces),
        )
        val r = ReceiptRows.layout(checkoutScreen.pieces)
        assertEquals(2.64, r.total)
        assertEquals(4, r.count)
        assertEveryVariant(listOf("Bananas" to 3.0, "Oat Milk 1L" to 1.0), checkoutScreen)
    }

    @Test fun priceExactlyBetweenTwoLinesGoesToTheUpperOne() {
        val l = layout(listOf(
            piece("Bananas", 140, 300, 520, 340, 0, 0),
            piece("1 x £0.48", 140, 360, 380, 400, 0, 1),
            piece("£0.48", 860, 330, 1000, 370, 1), // overlaps both lines by 10 px
        ))
        assertEquals(listOf("Bananas £0.48", "1 x £0.48"), ReceiptRows.rows(l.pieces))
    }

    // ---------- Lone digits: badge above the items, quantity column inside them ----------

    private val quantityColumn: TextLayout by lazy {
        val top = { r: Int -> 400 + r * 60 }
        layout(
            listOf(
                piece("HAPPY BASKET GROCERS", 200, 100, 880, 160, 0),
                piece("7", 960, 220, 1000, 260, 1), // a till or item-count badge above the first item row
            ) +
                column(10, 60, 100, top, 36, "3" to 0, "2" to 2) +
                column(11, 140, 600, top, 36, "Rice Cakes" to 0, "Hummus Pot" to 1, "Oat Milk" to 2, "TOTAL" to 4) +
                column(12, 860, 960, top, 36, "2.70" to 0, "1.00" to 1, "2.40" to 2, "6.10" to 4),
        )
    }

    @Test fun loneDigitAboveTheItemsIsABadge() {
        val rows = ReceiptRows.rows(quantityColumn.pieces)
        assertEquals("HAPPY BASKET GROCERS", rows[0])
        assertTrue(rows.none { it.trim() == "7" })
    }

    @Test fun loneDigitInsideTheItemsIsTheQuantity() {
        assertEquals(listOf("3 x Rice Cakes 2.70", "Hummus Pot 1.00", "2 x Oat Milk 2.40"), ReceiptRows.rows(quantityColumn.pieces).subList(1, 4))
        assertEveryVariant(listOf("Rice Cakes" to 3.0, "Hummus Pot" to 1.0, "Oat Milk" to 2.0), quantityColumn)
    }

    @Test fun loneDigitOnACheckoutScreenIsABadgeEvenAmongTheItems() {
        val rows = ReceiptRows.rows(checkoutScreen.pieces)
        assertTrue(rows.none { r -> r.split(' ').first() == "1" && "£" !in r }, rows.toString())
        assertTrue(rows.none { it == "4" || it.startsWith("4 ") })
    }

    // ---------- Fallbacks ----------

    @Test fun plainTextWhenThereIsNoLayout() {
        assertEquals(listOf("Oat Milk" to 1.0), items(TextLayout("HAPPY BASKET GROCERS\nOat Milk £1.20\nTOTAL £1.20")))
    }

    @Test fun plainTextWhenTheRowsGiveNoItems() {
        // Positions that make no sense (every piece on one spot): the rows give nothing, the text still does.
        val junk = listOf("Oat Milk £1.20", "TOTAL £1.20").mapIndexed { i, t -> piece(t, 0, 0, 1, 1, 0, i) }
        val l = TextLayout("Oat Milk £1.20\nRice Cakes £0.90\nTOTAL £2.10", junk.map { it.copy(text = "TOTAL") })
        assertEquals(listOf("Oat Milk" to 1.0, "Rice Cakes" to 1.0), items(l))
    }

    @Test fun nothingUsableGivesNoRows() {
        assertEquals(emptyList(), ReceiptRows.rows(emptyList()))
        assertEquals(emptyList(), ReceiptRows.rows(listOf(TextPiece(" ", emptyList()), TextPiece("x", listOf(Pt(Float.NaN, 0f), Pt(1f, 0f), Pt(1f, 1f), Pt(0f, 1f))))))
    }

    @Test fun manyPiecesStayQuick() {
        val many = (0 until ReceiptRows.MAX_PIECES + 500).map { i -> piece("Item $i 1.00", 60, i * 40, 600, i * 40 + 30, 0, i) }
        val start = kotlin.time.TimeSource.Monotonic.markNow()
        val rows = ReceiptRows.rows(many)
        assertEquals(ReceiptRows.MAX_PIECES, rows.size)
        assertTrue(start.elapsedNow().inWholeSeconds < 30) // a blow-up guard, not a speed test
    }
}
