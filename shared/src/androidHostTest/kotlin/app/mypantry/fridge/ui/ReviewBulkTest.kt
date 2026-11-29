package app.mypantry.fridge.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Review: ×, "Remove lines marked Check this", "Clear all lines" and their Undo; the row and field layout rules. Made-up text only. */
class ReviewBulkTest {
    private fun line(name: String, qty: Double = 1.0) = ItemForm(name = name, categoryId = 1, qty = qty)

    /** A receipt line read as uncertain, not touched since: shows "Check this". */
    private fun unsure(name: String, raw: String) =
        ItemForm(name = name, categoryId = 1, receiptRaw = raw, receiptNote = RECEIPT_CHECK).let { it.copy(receiptGuess = it.receiptFingerprint()) }

    private val a = line("Zibble crisps")
    private val b = unsure("Plonk bar", "PLNK BR")
    private val c = line("Wumbo juice", qty = 2.0)
    private val d = unsure("Grizzle bites", "GRZL BTS")
    private val all = listOf(a, b, c, d)

    @Test fun singleRemoveSaysTheNameAndUndoPutsItBackInPlace() {
        val (left, r) = assertNotNull(ReviewBulk.removeAt(all, 2))
        assertEquals(listOf(a, b, d), left)
        assertEquals("Removed Wumbo juice.", r.text)
        assertEquals(all, ReviewBulk.restore(left, r))
    }

    @Test fun singleRemoveOfAnUnnamedLineAndAMissingOne() {
        assertEquals("Removed 1 line.", assertNotNull(ReviewBulk.removeAt(listOf(line("  ")), 0)).second.text)
        assertNull(ReviewBulk.removeAt(all, 9))
    }

    @Test fun singleUndoKeepsEditsMadeSince() {
        val (left, r) = assertNotNull(ReviewBulk.removeAt(all, 0))
        val edited = left.toMutableList().also { it[1] = it[1].copy(qty = 5.0) } // c changed while the bar showed
        assertEquals(listOf(a, b, c.copy(qty = 5.0), d), ReviewBulk.restore(edited, r))
    }

    @Test fun removesOnlyLinesStillShowingCheckThis() {
        val corrected = d.copy(name = "Grizzle bites mini") // the user fixed it: no longer "Check this"
        val lines = listOf(a, b, c, corrected)
        assertTrue(b.showsCheckThis())
        assertTrue(!corrected.showsCheckThis() && !a.showsCheckThis())
        val (left, r) = assertNotNull(ReviewBulk.removeCheckThis(lines))
        assertEquals(listOf(a, c, corrected), left)
        assertEquals("Removed 1 line marked Check this.", r.text)
        assertEquals(lines, ReviewBulk.restore(left, r))
    }

    @Test fun removeCheckThisCountsAndIsNullWhenNoneShow() {
        assertEquals("Removed 2 lines marked Check this.", assertNotNull(ReviewBulk.removeCheckThis(all)).second.text)
        assertNull(ReviewBulk.removeCheckThis(listOf(a, c)))
    }

    @Test fun clearAllAndUndo() {
        val (left, r) = assertNotNull(ReviewBulk.clearAll(all))
        assertEquals(emptyList(), left)
        assertEquals("Cleared 4 lines.", r.text)
        assertEquals(all, ReviewBulk.restore(left, r))
        assertEquals("Cleared 1 line.", assertNotNull(ReviewBulk.clearAll(listOf(a))).second.text)
        assertNull(ReviewBulk.clearAll(emptyList()))
    }

    @Test fun undoAfterLinesWereAddedPutsTheRemovedOnesBackInTheirPlaces() {
        val (left, r) = assertNotNull(ReviewBulk.removeCheckThis(all)) // a, c left
        val added = left + line("Fizzbo cola")
        assertEquals(listOf(a, b, c, d, line("Fizzbo cola")), ReviewBulk.restore(added, r))
        // Fewer lines than before (another one removed since): places past the end go at the end, nothing is lost.
        assertEquals(listOf(b, d), ReviewBulk.restore(emptyList(), r))
    }

    @Test fun nothingIsSavedOnlyTheListChanges() {
        // The helper only returns lists; the inputs are never changed.
        val before = all.toList()
        ReviewBulk.clearAll(all); ReviewBulk.removeCheckThis(all); ReviewBulk.removeAt(all, 0)
        assertEquals(before, all)
    }

    @Test fun buttonsAreAtLeast48dp() {
        assertTrue(ReviewSpace.TOUCH_DP >= 48)
        assertTrue(ReviewSpace.STEPPER_GROUP_DP >= 3 * 48 + 44) // −, count, +, ×
    }

    @Test fun rowWrapsInsteadOfPushingButtonsOff() {
        // dp at 1x on a 360 dp phone: card and screen padding leave about 300 dp for the row.
        assertEquals(1, reviewRowLines(chipDp = 96, rowDp = 300))   // "Dairy ▾"
        assertEquals(2, reviewRowLines(chipDp = 240, rowDp = 300))  // "Fridge ready meals & salad · Suggested ▾"
        assertEquals(2, reviewRowLines(chipDp = 300, rowDp = 300))  // same at 200% font: the chip takes the row
        // Even the narrowest row still fits the whole group on its own line.
        assertTrue(ReviewSpace.STEPPER_GROUP_DP <= 220)
    }

    @Test fun brandAndFlavourStackWhenTheLabelWouldWrap() {
        // "Flavour / type · Suggested" is about 190 dp at 100% font: two half-width boxes of ~165 dp can't hold it.
        assertTrue(stackBrandAndFlavour(rowDp = 336f, labelDp = 190f))
        assertTrue(!stackBrandAndFlavour(rowDp = 336f, labelDp = 100f)) // "Flavour / type" alone fits side by side
        assertTrue(stackBrandAndFlavour(rowDp = 336f, labelDp = 200f))  // "Flavour / type" at 200% font
    }

    @Test fun talkBackCounts() {
        assertEquals("1 line", linesText(1))
        assertEquals("3 lines", linesText(3))
    }
}
