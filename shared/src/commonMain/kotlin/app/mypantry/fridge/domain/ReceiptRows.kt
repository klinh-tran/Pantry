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
)

/** What the text reader saw: the plain text, and the pieces with their positions when it has them. */
data class TextLayout(val text: String, val pieces: List<TextPiece> = emptyList())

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

    /** The rows, top to bottom, each its pieces left to right joined with spaces. Empty when there's nothing usable. */
    fun rows(pieces: List<TextPiece>): List<String> {
        val usable = pieces.asSequence()
            .filter { p -> p.text.isNotBlank() && p.corners.size == 4 && p.corners.all { it.x.isFinite() && it.y.isFinite() } }
            .take(MAX_PIECES).toList()
        if (usable.isEmpty()) return emptyList()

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
        val ordered = rows.sortedBy { it.anchor.cy }.map { r -> r.members.sortedBy { it.left } }

        // Item-count badges and quantity columns.
        val joined = ordered.map { r -> r.joinToString(" ") { it.text } }
        val checkout = joined.any { subLine.containsMatchIn(it) }
        val firstItem = joined.indexOfFirst { t -> price.containsMatchIn(t) && t.any(Char::isLetter) }
        return ordered.mapIndexedNotNull { i, members ->
            val out = members.mapIndexedNotNull { k, b ->
                if (!lone.matches(b.text)) return@mapIndexedNotNull b.text
                when {
                    checkout || firstItem < 0 || i < firstItem -> null // a badge
                    b.text.toInt() !in 1..99 -> b.text
                    // A quantity column: "3" → "3 x", unless an "x" or "@" already follows.
                    members.getOrNull(k + 1)?.text?.firstOrNull()?.let { it in "xX×@*" } == true -> b.text
                    else -> "${b.text} x"
                }
            }
            out.joinToString(" ").trim().ifEmpty { null }
        }
    }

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
