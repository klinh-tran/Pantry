package app.mypantry.fridge.domain

import app.mypantry.fridge.ui.ItemForm
import app.mypantry.fridge.ui.receiptBanner
import app.mypantry.fridge.ui.receiptCheckOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Self-checkout screen photos. The geometry (corner points, angles, block and line order) is copied
 * from two real debug dumps; every item name, price and item code is made up. The OCR slips stay
 * where they were (E for £, "fO 36", a stray letter after a code, a garbled top row), and so do the
 * screen's own pieces: the side panel, the scale readout, the item count and "Total price".
 */
class CheckoutScreenTest {

    private fun p(block: Int, line: Int, angle: Float, c: IntArray, text: String) = TextPiece(
        text, listOf(Pt(c[0].toFloat(), c[1].toFloat()), Pt(c[2].toFloat(), c[3].toFloat()), Pt(c[4].toFloat(), c[5].toFloat()), Pt(c[6].toFloat(), c[7].toFloat())),
        block, line, angle,
    )

    private fun layout(pieces: List<TextPiece>) =
        TextLayout(pieces.sortedWith(compareBy({ it.block }, { it.line })).joinToString("\n") { it.text }, pieces)

    /** Photo 1: the list zoomed in (tilted 1–2.5°), with two stray side-panel pieces ("Sc", "V"). */
    private val zoomed = layout(listOf(
        p(0, 0, 2.4981937f, intArrayOf(136, 76, 939, 111, 935, 193, 132, 158), "8 Dappled Moon Buns"),
        p(1, 0, 0.78915024f, intArrayOf(150, 211, 426, 214, 424, 289, 148, 286), "1x £0.89"),
        p(2, 0, 2.6083696f, intArrayOf(137, 396, 931, 432, 927, 516, 133, 480), "8 Dappled Moon Buns"),
        p(2, 1, 0.97414243f, intArrayOf(158, 527, 422, 531, 420, 608, 156, 604), "1x £0.89"),
        p(3, 0, 1.8105942f, intArrayOf(175, 715, 1081, 743, 1078, 820, 172, 792), "Snack Peppers 0071352l"),
        p(4, 0, 1.3122202f, intArrayOf(151, 838, 389, 843, 387, 919, 149, 914), "1x £1.29"),
        p(5, 0, 1.5273454f, intArrayOf(138, 1023, 986, 1045, 984, 1108, 136, 1086), "Snack Peppers 0071352"),
        p(6, 0, 0.62317884f, intArrayOf(151, 1143, 385, 1145, 384, 1220, 150, 1218), "1x £1.29"),
        p(7, 0, 2.0844896f, intArrayOf(136, 1321, 810, 1345, 807, 1418, 133, 1394), "Plover Ribbons 5% 400g"),
        p(8, 0, 0.5728259f, intArrayOf(146, 1442, 418, 1444, 417, 1518, 145, 1516), "1x £2.49"),
        p(9, 0, 1.4256272f, intArrayOf(138, 1618, 867, 1636, 865, 1700, 136, 1682), "Fresh Cut Chervil 0073046"),
        p(10, 0, 0.6670294f, intArrayOf(131, 1735, 416, 1738, 415, 1799, 130, 1796), "1x fO 36"),
        p(11, 0, 0.0f, intArrayOf(1460, 132, 1652, 132, 1652, 200, 1460, 200), "£0.89"),
        p(12, 0, 0.8673312f, intArrayOf(1446, 451, 1635, 453, 1634, 516, 1445, 514), "£0.89"),
        p(13, 0, 0.5753777f, intArrayOf(1492, 754, 1611, 755, 1610, 840, 1491, 839), "E1.29"),
        p(14, 0, 1.2279019f, intArrayOf(1444, 1067, 1599, 1070, 1597, 1131, 1442, 1128), "£1.29"),
        p(15, 0, 0.0f, intArrayOf(1414, 1368, 1588, 1368, 1588, 1430, 1414, 1430), "£2.49"),
        p(16, 0, 1.0152872f, intArrayOf(1392, 1661, 1573, 1664, 1571, 1720, 1390, 1717), "£0.36"),
        p(17, 0, 1.420226f, intArrayOf(1795, 558, 1881, 560, 1878, 666, 1792, 664), "Sc"),
        p(18, 0, 0.0f, intArrayOf(1806, 1346, 1830, 1346, 1830, 1394, 1806, 1394), "V"),
    ))

    /** Photo 2: the whole screen, scrolled down; its first row is cut by the list's top edge. */
    private fun fullScreen(firstRow: String = "Fresh Cut ChervU OUS3046") = layout(listOf(
        p(0, 0, 0.0f, intArrayOf(33, 3660, 330, 3660, 330, 3739, 33, 3739), "ere"),
        p(1, 0, -0.537687f, intArrayOf(424, 532, 1017, 526, 1018, 706, 425, 712), "0.000 k9"),
        p(2, 0, 0.99063647f, intArrayOf(431, 895, 1505, 913, 1503, 1023, 429, 1005), "Item registration 11)"),
        p(3, 0, 1.2315714f, intArrayOf(446, 1075, 1163, 1090, 1161, 1148, 444, 1133), firstRow),
        p(4, 0, 0.5532512f, intArrayOf(460, 1188, 731, 1190, 730, 1267, 459, 1265), "1x £0.36"),
        p(5, 0, 1.1674975f, intArrayOf(456, 1369, 1166, 1383, 1164, 1447, 454, 1433), "Fresh Cut Chervil 0073046"),
        p(5, 1, 0.0f, intArrayOf(473, 1488, 736, 1488, 736, 1558, 473, 1558), "1x £0.36"),
        p(6, 0, 0.6913732f, intArrayOf(467, 1660, 1175, 1668, 1174, 1741, 466, 1733), "Fresh Cut Chervil 0073046"),
        p(6, 1, 0.0f, intArrayOf(463, 1779, 725, 1779, 725, 1850, 463, 1850), "1x £0.36"),
        p(7, 0, 0.0f, intArrayOf(473, 1951, 1179, 1951, 1179, 2021, 473, 2021), "Fresh Cut Chervil 0073046"),
        p(7, 1, 0.0f, intArrayOf(485, 2054, 732, 2054, 732, 2124, 485, 2124), "1x £0.36"),
        p(8, 0, 0.0f, intArrayOf(477, 2236, 1075, 2236, 1075, 2294, 477, 2294), "Quibberroots 0074417"),
        p(9, 0, 0.0f, intArrayOf(496, 2341, 750, 2341, 750, 2406, 496, 2406), "1x £0.79"),
        p(10, 0, -0.5118642f, intArrayOf(485, 2508, 1071, 2502, 1071, 2559, 485, 2565), "Quibberroots 0074417"),
        p(11, 0, 0.0f, intArrayOf(499, 2610, 753, 2610, 753, 2675, 499, 2675), "1x £0.79"),
        p(12, 0, 3.1714506f, intArrayOf(1223, 592, 1396, 601, 1392, 662, 1219, 653), "Min 40g"),
        p(12, 1, 0.87149423f, intArrayOf(1225, 668, 1399, 670, 1398, 732, 1224, 730), "e 2/5g"),
        p(13, 0, 0.8191784f, intArrayOf(503, 2983, 844, 2987, 842, 3059, 501, 3055), "3Club Plus"),
        p(14, 0, 0.0f, intArrayOf(1675, 1110, 1851, 1110, 1851, 1163, 1675, 1163), "E0.36"),
        p(15, 0, 0.0f, intArrayOf(1667, 1396, 1841, 1396, 1841, 1458, 1667, 1458), "£0.36"),
        p(16, 0, 0.5134069f, intArrayOf(1661, 1687, 1831, 1688, 1830, 1743, 1660, 1742), "£0.36"),
        p(17, 0, 0.0f, intArrayOf(1654, 1967, 1822, 1967, 1822, 2022, 1654, 2022), "£0.36"),
        p(18, 0, -0.72657466f, intArrayOf(1648, 2239, 1812, 2236, 1812, 2291, 1648, 2294), "£0.79"),
        p(19, 0, 0.0f, intArrayOf(1644, 2509, 1809, 2509, 1809, 2561, 1644, 2561), "£0.79"),
        p(20, 0, 0.0f, intArrayOf(1408, 2960, 1828, 2960, 1828, 3080, 1408, 3080), "£9.87"),
        p(21, 0, 0.0f, intArrayOf(1533, 3099, 1830, 3099, 1830, 3171, 1533, 3171), "Total price"),
        p(22, 0, 1.086663f, intArrayOf(1957, 1571, 3001, 1590, 2999, 1669, 1955, 1650), "Scan an item or use one of"),
        p(23, 0, 0.0f, intArrayOf(2059, 2198, 2257, 2198, 2257, 2244, 2059, 2244), "FRUIT &"),
        p(23, 1, 0.0f, intArrayOf(2030, 2272, 2307, 2272, 2307, 2328, 2030, 2328), "VEGETABLES"),
        p(24, 0, 2.4060895f, intArrayOf(2057, 2549, 2256, 2557, 2251, 2670, 2052, 2662), "%"),
        p(25, 0, -0.6694492f, intArrayOf(2017, 2769, 2268, 2766, 2268, 2813, 2017, 2816), "DISCOUNT"),
        p(26, 0, 0.0f, intArrayOf(2327, 3090, 2443, 3090, 2443, 3150, 2327, 3150), "PAY"),
        p(27, 0, 0.0f, intArrayOf(2592, 2203, 2780, 2203, 2780, 2248, 2592, 2248), "BAKERY"),
    ))

    /** Review lines as the receipt gives them (name = what was read, for the test). */
    private fun forms(page: ReceiptPage) = page.items.map { ItemForm(name = it.raw, qty = it.qty, receiptRaw = it.raw) }

    @Test fun zoomedPhotoRows() {
        val r = ReceiptRows.layout(zoomed.pieces)
        assertTrue(r.screen)
        assertEquals(
            listOf(
                "8 Dappled Moon Buns £0.89", "1x £0.89", "8 Dappled Moon Buns £0.89", "1x £0.89",
                "Snack Peppers 0071352l £1.29", "1x £1.29", "Snack Peppers 0071352 £1.29", "1x £1.29",
                "Plover Ribbons 5% 400g £2.49", "1x £2.49", "Fresh Cut Chervil 0073046 £0.36", "1x £0.36",
            ),
            r.rows, // "Sc" and "V" (right of the price column) left out; "E1.29" and "fO 36" mended
        )
        assertNull(r.total)
        assertEquals(
            listOf("8 Dappled Moon Buns" to 2.0, "Snack Peppers" to 2.0, "Plover Ribbons 5% 400g" to 1.0, "Fresh Cut Chervil" to 1.0),
            ReceiptText.mergePages(listOf(ReceiptText.readPage(zoomed))).items.map { it.raw to it.qty },
        )
    }

    @Test fun fullScreenRowsTotalAndCount() {
        val r = ReceiptRows.layout(fullScreen().pieces)
        assertTrue(r.screen)
        assertEquals(
            listOf(
                "Fresh Cut ChervU OUS3046 £0.36", "1x £0.36", "Fresh Cut Chervil 0073046 £0.36", "1x £0.36",
                "Fresh Cut Chervil 0073046 £0.36", "1x £0.36", "Fresh Cut Chervil 0073046 £0.36", "1x £0.36",
                "Quibberroots 0074417 £0.79", "1x £0.79", "Quibberroots 0074417 £0.79", "1x £0.79",
            ),
            r.rows, // no scale readout, heading, side panel, loyalty badge, total or Pay
        )
        assertEquals(9.87, r.total)
        assertEquals(11, r.count)
        val page = ReceiptText.readPage(fullScreen())
        assertTrue(page.items.first().edge && page.items.first().check) // the cut-off top row says "Check this"
    }

    @Test fun bothPhotosTogether() {
        val page = ReceiptText.mergePages(listOf(ReceiptText.readPage(zoomed), ReceiptText.readPage(fullScreen())))
        assertEquals(
            listOf(
                "8 Dappled Moon Buns" to 2.0, "Snack Peppers" to 2.0, "Plover Ribbons 5% 400g" to 1.0,
                "Fresh Cut Chervil" to 4.0, "Quibberroots" to 2.0,
            ),
            page.items.map { it.raw to it.qty }, // the garbled top row of photo 2 is photo 1's last row, counted once
        )
        assertEquals(9.87, page.total)
        assertEquals(11, page.count)
        assertEquals(
            "Lines add up to £9.87, matching the total. 11 items, matching the screen's count.",
            receiptBanner(forms(page), receiptCheckOf(page)),
        )
    }

    @Test fun aCleanRepeatedRowIsCountedTwiceAndTheBannerSaysSo() {
        // Photo 2 starts with a clean row exactly like photo 1's last one: it may be another one, so it counts.
        val page = ReceiptText.mergePages(listOf(ReceiptText.readPage(zoomed), ReceiptText.readPage(fullScreen("Fresh Cut Chervil 0073046"))))
        assertEquals(5.0, page.items.single { it.raw == "Fresh Cut Chervil" }.qty)
        assertEquals(
            "Lines add up to £10.23 but the total is £9.87. A line may be missing, doubled or misread. 12 items found but the screen shows 11.",
            receiptBanner(forms(page), receiptCheckOf(page)),
        )
    }

    @Test fun bannerFollowsTheEditedLines() {
        val page = ReceiptText.mergePages(listOf(ReceiptText.readPage(zoomed), ReceiptText.readPage(fullScreen())))
        val lines = forms(page).filter { it.receiptRaw != "Quibberroots" } // removed on Review
        assertEquals(
            "Lines add up to £8.29 but the total is £9.87. A line may be missing, doubled or misread. 9 items found but the screen shows 11.",
            receiptBanner(lines, receiptCheckOf(page)),
        )
        val more = forms(page).map { if (it.receiptRaw == "Quibberroots") it.copy(qty = 3.0) else it }
        assertTrue(receiptBanner(more, receiptCheckOf(page))!!.startsWith("Lines add up to £10.66 but the total is £9.87."))
    }

    @Test fun priceSlipsAreOnlyMendedInThePriceColumn() {
        assertEquals("£1.27", ReceiptRows.mendPrice("E1.27"))
        assertEquals("£0.56", ReceiptRows.mendPrice("fO 56"))
        assertEquals("£12.34", ReceiptRows.mendPrice("£12.34"))
        assertNull(ReceiptRows.mendPrice("0.000 k9"))
        assertNull(ReceiptRows.mendPrice("Min 40g"))
        // On a paper receipt (no price column) a name like "Eat 12 34" is left alone.
        assertEquals(listOf("Eat 12 34"), ReceiptRows.rows(listOf(p(0, 0, 0f, intArrayOf(0, 0, 400, 0, 400, 40, 0, 40), "Eat 12 34"))))
    }

    // ---------- Paper receipts: the TOTAL check ----------

    private fun paperBanner(text: String): String? {
        val page = ReceiptText.mergePages(listOf(ReceiptText.readPage(text)))
        return receiptBanner(forms(page), receiptCheckOf(page))
    }

    @Test fun paperTotalMatches() {
        assertEquals(
            "Lines add up to £3.00, matching the total.",
            paperBanner("HAPPY BASKET GROCERS\nOat Milk £1.20\nRice Cakes 2 x £0.90 £1.80\nSUBTOTAL £3.00\nTOTAL £3.00\nCARD £3.00"),
        )
    }

    @Test fun paperTotalWithADiscount() {
        assertEquals(
            "Lines add up to £2.50 after £0.50 off, matching the total.",
            paperBanner("HAPPY BASKET GROCERS\nOat Milk £1.20\nRice Cakes 2 x £0.90 £1.80\nMEMBER PRICE -£0.50\nTOTAL £2.50\nCARD £2.50"),
        )
    }

    @Test fun paperTotalDoesNotMatch() {
        assertEquals(
            "Lines add up to £3.00 but the total is £4.20. A line may be missing, doubled or misread.",
            paperBanner("HAPPY BASKET GROCERS\nOat Milk £1.20\nRice Cakes 2 x £0.90 £1.80\nTOTAL £4.20\nCARD £4.20"),
        )
    }

    @Test fun noTotalNoBanner() {
        assertNull(paperBanner("HAPPY BASKET GROCERS\nOat Milk £1.20\nRice Cakes £0.90"))
    }

    @Test fun strayLetterAfterAnItemCodeIsDropped() {
        assertEquals(listOf("Snack Peppers" to 2.0), ReceiptText.merge(listOf(ReceiptText.read("Snack Peppers 0071352l £1.29\nSnack Peppers 0071352 £1.29"))).map { it.raw to it.qty })
    }
}
