package app.mypantry.fridge.ui

/** Review screen sizes (checked by ReviewBulkTest). */
object ReviewSpace {
    /** −, +, × and the bulk buttons: the touch minimum. */
    const val TOUCH_DP = 48
    /** The −, count, + and × group (48 + 44..52 + 48 + 48), kept together on one line. */
    const val STEPPER_GROUP_DP = 48 + 52 + 48 + 48
    /** Gap between the category chip and that group. */
    const val GAP_DP = 8
    /** Gap between the Brand and Flavour / type boxes. */
    const val FIELD_GAP_DP = 6
    /** An outlined box's label sits 16 dp in from each side. */
    const val FIELD_LABEL_PADDING_DP = 32
}

/**
 * How many lines the chip + stepper row takes ([chipDp] wide chip, [rowDp] wide row): 1, or 2 when
 * the −/+/× group moves under the chip. The group never splits, so every button stays on screen.
 */
fun reviewRowLines(chipDp: Int, rowDp: Int): Int =
    if (chipDp + ReviewSpace.GAP_DP + ReviewSpace.STEPPER_GROUP_DP <= rowDp) 1 else 2

/** Brand and Flavour / type go under each other when side by side either label ([labelDp], widest) wouldn't fit on one line. */
fun stackBrandAndFlavour(rowDp: Float, labelDp: Float): Boolean =
    (rowDp - ReviewSpace.FIELD_GAP_DP) / 2f < labelDp + ReviewSpace.FIELD_LABEL_PADDING_DP

/** "1 line", "3 lines". */
fun linesText(n: Int): String = if (n == 1) "1 line" else "$n lines"

/** The line still shows "Check this": flagged when read, and not changed since. */
fun ItemForm.showsCheckThis(): Boolean = receiptNote == RECEIPT_CHECK && receiptFingerprint() == receiptGuess

/** Lines taken off the review, each with the place it had, and the snackbar text. Undo puts them back. */
data class RemovedLines(val removed: List<Pair<Int, ItemForm>>, val text: String)

/** Removing review lines (one, the "Check this" ones, or all) and putting them back. Nothing here saves anything. */
object ReviewBulk {
    /** The line at [index] ("Removed Milk."); null if there's no such line. */
    fun removeAt(lines: List<ItemForm>, index: Int): Pair<List<ItemForm>, RemovedLines>? {
        val f = lines.getOrNull(index) ?: return null
        val text = if (f.name.isBlank()) "Removed 1 line." else "Removed ${f.name.trim()}."
        return lines.filterIndexed { i, _ -> i != index } to RemovedLines(listOf(index to f), text)
    }

    /** Every line still showing "Check this"; null when there are none. */
    fun removeCheckThis(lines: List<ItemForm>): Pair<List<ItemForm>, RemovedLines>? =
        removeWhere(lines, { it.showsCheckThis() }) { n -> if (n == 1) "Removed 1 line marked Check this." else "Removed $n lines marked Check this." }

    /** Every line; null when there are none. */
    fun clearAll(lines: List<ItemForm>): Pair<List<ItemForm>, RemovedLines>? =
        removeWhere(lines, { true }) { n -> if (n == 1) "Cleared 1 line." else "Cleared $n lines." }

    private fun removeWhere(lines: List<ItemForm>, pick: (ItemForm) -> Boolean, text: (Int) -> String): Pair<List<ItemForm>, RemovedLines>? {
        val removed = lines.withIndex().filter { pick(it.value) }.map { it.index to it.value }
        if (removed.isEmpty()) return null
        val gone = removed.map { it.first }.toSet()
        return lines.filterIndexed { i, _ -> i !in gone } to RemovedLines(removed, text(removed.size))
    }

    /**
     * Undo: puts the removed lines back where they were, in [current] (which keeps any edits made
     * since, and lines added since stay after them). A place past the end goes at the end.
     */
    fun restore(current: List<ItemForm>, r: RemovedLines): List<ItemForm> {
        val out = current.toMutableList()
        r.removed.sortedBy { it.first }.forEach { (i, f) -> out.add(i.coerceIn(0, out.size), f) }
        return out
    }
}
