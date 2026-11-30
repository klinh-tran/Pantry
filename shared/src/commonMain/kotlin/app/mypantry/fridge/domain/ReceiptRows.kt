package app.mypantry.fridge.domain

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan

/** A point in the photo, in pixels (y down). */
data class Pt(val x: Float, val y: Float)

/**
 * One recognised line of text and where it sits in the photo. [corners] are clockwise from the
 * top-left, as ML Kit gives them (rotated with the text). [block] and [line] are ML Kit's own
 * order; [angle] its reported angle in degrees. Only the corners are used for rows.
 */
data class TextPiece(
    val text: String,
    val corners: List<Pt>,
    val block: Int = 0,
    val line: Int = 0,
    val angle: Float? = null,
    /** The reader's confidence 0–1, when it gives one (packs drop unsure lines). */
    val confidence: Float? = null,
)

/** What the text reader saw: the plain text, and the pieces with their positions when it has them. */
data class TextLayout(
    val text: String,
    val pieces: List<TextPiece> = emptyList(),
    /** The upright photo's size in the pieces' units, or 0 when unknown (then the text's own box is the frame). */
    val width: Int = 0,
    val height: Int = 0,
)

/**
 * Rebuilds a receipt's printed rows from where the pieces are. ML Kit reads a receipt in blocks,
 * often one per column (names, then prices, then VAT letters), so its plain text never has a name
 * and its price on one line. Here pieces at the same height become one row, left to right:
 * "Snack Peppers 007135 x" + "£1.29" + "2.58 A" → "Snack Peppers 007135 x £1.29 2.58 A".
 *
 * A tilted photo is straightened first (the median angle of the wide pieces); curved or creased
 * paper is followed by each row's own slope. A piece belongs to the row it overlaps most (at least
 * 40% of the smaller height, 20% for a narrow price or VAT letter; a tie goes to the upper row, so a price centred on a checkout screen's
 * two-line row joins the name, not the "1 x £0.56" sub-line).
 *
 * A lone 1–3 digit piece is an item-count badge when it is above the first item row or the page is
 * a self-checkout screen (it has "1 x £" sub-lines), and is dropped. Anywhere else it is a quantity
 * column, written "3 x" so the parser uses it.
 */
object ReceiptRows {
    /** More pieces than any photo of a receipt has; the rest are ignored. */
    const val MAX_PIECES = 3000

    /** Least vertical overlap (of the smaller height) for a piece to join a row. */
    private const val MIN_OVERLAP = 0.4f
    /** For a narrow piece (a price, a VAT letter), which is never an item row on its own. */
    private const val NARROW_OVERLAP = 0.2f

    private class Box(val piece: TextPiece, val left: Float, val right: Float, val top: Float, val bottom: Float, val slope: Float) {
        /** Words (2+ letters): names start rows; prices, VAT letters, counts and "1 x £0.56" join them. */
        val wide get() = piece.text.count(Char::isLetter) >= 2
        val cx get() = (left + right) / 2
        val cy get() = (top + bottom) / 2
        val h get() = max(bottom - top, 1f)
        val text get() = piece.text.trim()
    }

    private class Row(val anchor: Box) {
        val members = mutableListOf(anchor)
        /** Where this row's middle is at [x], following the anchor's slope. */
        fun centreAt(x: Float) = anchor.cy + anchor.slope * (x - anchor.cx)
        fun overlap(b: Box): Float {
            val c = centreAt(b.cx)
            val half = anchor.h / 2
            val ov = min(b.bottom, c + half) - max(b.top, c - half)
            return ov / min(b.h, anchor.h)
        }
    }

    /**
     * The rows, and on a self-checkout screen its "Total price" and item count. [screen]: the page
     * was read as a checkout screen (only its item list is in [rows]).
     */
    data class Result(val rows: List<String>, val total: Double? = null, val count: Int? = null, val screen: Boolean = false)

    /** The rows, top to bottom, each its pieces left to right joined with spaces. Empty when there's nothing usable. */
    fun rows(pieces: List<TextPiece>): List<String> = layout(pieces).rows

    /**
     * [rows], and on a self-checkout screen: only its item list (from the first item row to the last
     * priced row and its "1x £" sub-line; nothing right of the price column, so the side panel's
     * buttons stay out), its total (the amount just above "Total price") and its item count
     * ("Item registration 11)"). In the price column, and in a "1x £…" sub-line's amount, the usual
     * slips are mended: E or f for £, O for 0, a space for the decimal point.
     */
    fun layout(pieces: List<TextPiece>): Result {
        val usable = pieces.asSequence()
            .filter { p -> p.text.isNotBlank() && p.corners.size == 4 && p.corners.all { it.x.isFinite() && it.y.isFinite() } }
            .take(MAX_PIECES).toList()
        if (usable.isEmpty()) return Result(emptyList())

        // Straighten: the median angle of the wide pieces (names), or of all of them.
        val angles = usable.map(::angleOf)
        val wide = usable.indices.filter { width(usable[it]) >= 3 * height(usable[it]) }
        val theta = median((if (wide.isNotEmpty()) wide.map { angles[it] } else angles)).coerceIn(-MAX_TILT, MAX_TILT)
        val c = cos(theta); val s = sin(theta)
        val boxes = usable.mapIndexed { i, p ->
            val xs = p.corners.map { it.x * c + it.y * s }
            val ys = p.corners.map { -it.x * s + it.y * c }
            // Only a wide piece's own angle is reliable enough to follow (curved paper).
            val local = if (width(p) >= 3 * height(p)) tan((angles[i] - theta).coerceIn(-MAX_LOCAL, MAX_LOCAL)) else 0f
            Box(p, xs.min(), xs.max(), ys.min(), ys.max(), local)
        }

        // Group: pieces with words (names, whose slope can be followed) first, then the narrow ones
        // (prices, VAT letters, counts); in order from the top, each joins the row it overlaps most, or starts one.
        val rows = mutableListOf<Row>()
        val rowOf = HashMap<Box, Row>()
        val (wideBoxes, narrow) = boxes.partition { it.wide }
        val byTop = compareBy<Box>({ it.top }, { it.left })
        for (b in wideBoxes.sortedWith(byTop) + narrow.sortedWith(byTop)) {
            val best = bestRow(rows, b)
            if (best != null) { best.members += b; rowOf[b] = best } else Row(b).also { rows += it; rowOf[b] = it }
        }
        // Second look, now every row exists: a piece moves to the row it overlaps most (ties: the upper).
        for (b in boxes) {
            val now = rowOf.getValue(b)
            if (now.anchor === b) continue
            val best = bestRow(rows, b) ?: continue
            if (best !== now) { now.members -= b; best.members += b; rowOf[b] = best }
        }
        var ordered = rows.sortedBy { it.anchor.cy }.map { r -> r.members.sortedBy { it.left } }

        // A self-checkout screen: only its item list.
        val textOf = HashMap<Box, String>()
        boxes.forEach { b -> mendSubLine(b.text)?.let { textOf[b] = it } }
        fun text(b: Box) = textOf[b] ?: b.text
        val screen = isScreen(boxes.map(::text))
        var total: Double? = null
        var count: Int? = null
        if (screen) {
            count = ReceiptText.countIn(boxes.map { it.text })
            val column = priceColumn(boxes.filter { mendPrice(it.text) != null })
            if (column.isNotEmpty()) {
                column.forEach { b -> textOf[b] = mendPrice(b.text)!! }
                val h = median(column.map { it.h })
                val right = column.maxOf { it.right } + h / 2
                val colLeft = column.minOf { it.left }
                // The total: the amount in "Total £2.64", else just above "Total price", else to its right.
                val label = boxes.firstOrNull { totalLabel.containsMatchIn(it.text) }
                var totalBox: Box? = null
                if (label != null) {
                    val inline = label.text.split(' ').mapNotNull(::mendPrice).lastOrNull()
                    if (inline != null) {
                        total = amountOf(inline)
                    } else {
                        val prices = boxes.filter { it !== label && mendPrice(it.text) != null }
                        totalBox = prices
                            .filter { it.bottom <= label.top + label.h / 2 && label.top - it.bottom < 3 * label.h && it.right > label.left && it.left < label.right }
                            .maxByOrNull { it.bottom }
                            ?: prices.filter { rowOf[it] === rowOf[label] && it.left > label.left }.minByOrNull { it.left }
                        total = totalBox?.let { amountOf(mendPrice(it.text)!!) }
                    }
                }
                val gone = boxes.filter { it.left > right }.toSet() + setOfNotNull(label, totalBox)
                ordered = ordered.map { r -> r.filter { it !in gone } }.filter { it.isNotEmpty() }
                val prices = column.toSet() - setOfNotNull(totalBox)
                fun item(r: List<Box>) = r.any { it in prices } && r.any { it.left < colLeft && it.text.count(Char::isLetter) >= 3 }
                val first = ordered.indexOfFirst(::item)
                if (first >= 0) {
                    var end = ordered.indexOfLast(::item)
                    while (end + 1 < ordered.size && ordered[end + 1].any { subLine.containsMatchIn(text(it)) }) end++
                    ordered = ordered.subList(first, end + 1)
                }
            }
        }

        // Item-count badges and quantity columns.
        val joined = ordered.map { r -> r.joinToString(" ") { text(it) } }
        val checkout = screen || joined.any { subLine.containsMatchIn(it) }
        val firstItem = joined.indexOfFirst { t -> price.containsMatchIn(t) && t.any(Char::isLetter) }
        val out = ordered.mapIndexedNotNull { i, members ->
            val parts = members.mapIndexedNotNull { k, b ->
                val t = text(b)
                if (!lone.matches(t)) return@mapIndexedNotNull t
                when {
                    checkout || firstItem < 0 || i < firstItem -> null // a badge
                    t.toInt() !in 1..99 -> t
                    // A quantity column: "3" → "3 x", unless an "x" or "@" already follows.
                    members.getOrNull(k + 1)?.let(::text)?.firstOrNull()?.let { it in "xX×@*" } == true -> t
                    else -> "$t x"
                }
            }
            parts.joinToString(" ").trim().ifEmpty { null }
        }
        return Result(out, total, count, screen)
    }

    /** Words only a self-checkout screen shows, a lone "PAY" button, or two "1x £…" sub-lines. */
    private fun isScreen(texts: List<String>): Boolean {
        val all = " " + texts.joinToString(" ") { ReceiptShops.words(it) } + " "
        if (screenWords.any { " $it " in all }) return true
        if (texts.any { it.trim() == "PAY" || it.trim() == "Pay" }) return true
        return texts.count { subLine.containsMatchIn(it) } >= 2
    }

    private val screenWords = listOf("item registration", "total price", "scan an item", "your basket", "finish & pay", "finish and pay")
    private val totalLabel = Regex("""(?i)^\s*total\b""")

    /**
     * The price column: amounts whose right edges line up (within 2.5 line heights, for a tilted
     * photo); the biggest such group of two or more, else none.
     */
    private fun priceColumn(prices: List<Box>): List<Box> {
        if (prices.size < 2) return emptyList()
        val tol = 2.5f * median(prices.map { it.h })
        val sorted = prices.sortedBy { it.right }
        var best = emptyList<Box>()
        var group = mutableListOf(sorted.first())
        for (b in sorted.drop(1)) {
            if (b.right - group.last().right <= tol) {
                group += b
            } else {
                if (group.size > best.size) best = group
                group = mutableListOf(b)
            }
        }
        if (group.size > best.size) best = group
        return if (best.size >= 2) best else emptyList()
    }

    private val priceSlip = Regex("""^([£EeFf])?\s?([0-9Oo]{1,3})(?:[.,]\s?|\s)([0-9Oo]{2})$""")

    /** A price as a checkout screen's price column shows it, slips mended ("E1.27", "fO 56" → "£1.27", "£0.56"); null if it isn't one. */
    internal fun mendPrice(t: String): String? {
        val m = priceSlip.matchEntire(t.trim()) ?: return null
        fun zero(d: String) = d.replace('O', '0').replace('o', '0')
        return "£" + zero(m.groupValues[2]) + "." + zero(m.groupValues[3])
    }

    private val subLineSlip = Regex("""^(\d{1,2}\s?[xX×]\s?)(.+)$""")

    /** A "1x £0.56" sub-line with its amount mended ("1x fO 56" → "1x £0.56"); null if it isn't one. */
    private fun mendSubLine(t: String): String? {
        val m = subLineSlip.matchEntire(t.trim()) ?: return null
        val p = mendPrice(m.groupValues[2]) ?: return null
        return m.groupValues[1] + p
    }

    private fun amountOf(p: String) = p.drop(1).toDoubleOrNull()

    private const val MAX_TILT = 0.6f // ~35°
    private const val MAX_LOCAL = 0.2f // ~11° more than the page

    private val subLine = Regex("""^\s*\d{1,2}\s?[xX×]\s?£\s?\d""")
    private val price = Regex("""\d[.,]\d{2}(?!\d)""")
    private val lone = Regex("""^\d{1,3}$""")

    private fun bestRow(rows: List<Row>, b: Box): Row? {
        var best: Row? = null
        var bestOv = if (b.wide) MIN_OVERLAP else NARROW_OVERLAP
        for (r in rows) {
            val ov = r.overlap(b)
            // Strictly more, or as much and higher up.
            if (ov > bestOv + 1e-4f || best != null && abs(ov - bestOv) <= 1e-4f && r.anchor.cy < best.anchor.cy) { best = r; bestOv = ov }
            else if (best == null && ov >= bestOv) { best = r; bestOv = ov }
        }
        return best
    }

    private fun angleOf(p: TextPiece): Float = atan2(p.corners[1].y - p.corners[0].y, p.corners[1].x - p.corners[0].x)
    private fun width(p: TextPiece) = dist(p.corners[0], p.corners[1])
    private fun height(p: TextPiece) = max(dist(p.corners[0], p.corners[3]), 1f)
    private fun dist(a: Pt, b: Pt): Float { val dx = a.x - b.x; val dy = a.y - b.y; return kotlin.math.sqrt(dx * dx + dy * dy) }
    private fun median(v: List<Float>): Float = v.sorted().let { s -> if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2 }
}
