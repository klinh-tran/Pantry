package app.mypantry.fridge.domain

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Reads a pack photo by layout: the name is the biggest, most central text that isn't a badge,
 * claim, origin, address, barcode, price or small print. Only ever a suggestion (marked
 * "Suggested"); the text read is never stored. Packs with no positions fall back to the flat text.
 *
 * Scoring for each candidate (lines joined into two- or three-line names first):
 *   0.65 × size (its text height ÷ the tallest text's) + 0.25 × central + 0.10 × looks like a name
 *   − 0.30 when tilted more than 12° from the pack's main angle (round badges, stickers)
 *   − 0.20 when it has small words of another European language (the English line wins on
 *     two-language packs).
 * Below [MIN_SCORE], or with nothing left after the filters: no name (better than a wrong one).
 */
object PackText {
    const val MIN_SCORE = 0.35
    /** Text smaller than this share of the tallest text is small print: never the name. */
    const val SMALL_PRINT = 0.4
    private const val TILT_DEGREES = 12.0

    // --- Lines that are never a name or flavour ---

    private val dropLine = listOf(
        // Awards and badges
        Regex("""\b(great taste|awards?|award winning|winner|medals?|voted|product of the year)\b"""),
        Regex("""\b\d ?stars?\b"""),
        // Recycling and serving notes
        Regex("""\b(widely recycled|recyclable|recycle|serving suggestion)\b"""),
        // Origin
        Regex("""\b(produce of|product of|made in|grown in|packed in|packed by|bottled in|origin|country of|imported by|distributed by)\b"""),
        // Addresses and links
        Regex("""\b(ltd|limited|plc|gmbh|llc|inc|po box|www|http|https)\b"""),
        Regex("""\b[a-z]{1,2}\d[a-z\d]? ?\d[a-z]{2}\b"""), // UK postcode shape
        // Storage, ingredients, nutrition
        Regex("""\b(best before|use by|display until|keep refrigerated|refrigerate|store in|once opened|storage|ingredients|nutrition|per 100|kcal|kj|allergens?|allergy|typical values|reference intake|contains)\b"""),
        Regex("""\d ?(kcal|kj)\b"""),
        // Barcodes and prices
        Regex("""\d{8,}"""),
        Regex("""£|€|\$|\b\d+ ?p\b|\bper ?kg\b"""),
    )

    private val countries = setOf(
        "uk", "united kingdom", "england", "scotland", "wales", "ireland", "northern ireland", "spain", "italy", "france",
        "germany", "netherlands", "holland", "belgium", "poland", "greece", "turkey", "morocco", "egypt", "kenya", "south africa",
        "peru", "chile", "brazil", "argentina", "mexico", "usa", "india", "china", "thailand", "vietnam", "korea", "japan",
        "new zealand", "australia", "portugal", "denmark",
    )

    /** Never part of a name: dropped from the line, the rest kept. */
    private val stripWords = Regex(
        """\b(new|improved|new recipe|improved recipe|new look|limited edition|class (i|ii|1|2)|gold|silver|bronze)\b|\d+ ?% ?(less|more|extra|free|off)\b( \w+)?""",
        RegexOption.IGNORE_CASE,
    )

    /** Claims: fine inside a longer title ("Low Fat Greek Style Yogurt"), but a line of only claims is no name. */
    private val claims = Regex(
        """\b(gluten free|dairy free|no added( sugar| salt)?|high in \w+|source of \w+|low fat|reduced fat|suitable for( vegans| vegetarians)?|fairtrade|rspca( assured)?|red tractor|organic|vegan|vegetarian)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val vowels = Regex("[aeiouy]", RegexOption.IGNORE_CASE)

    /**
     * The line without sizes, prices and "new/improved", or null when the line can't be part of a
     * name (badge, claim, origin, address, storage, barcode, price, garbled, or no real word left).
     */
    fun usableLine(line: String): String? {
        val low = normalise(line).replace(Regex(" +"), " ").trim()
        if (low.isEmpty()) return null
        if (dropLine.any { it.containsMatchIn(low) || it.containsMatchIn(line.lowercase()) }) return null
        if (low in countries) return null
        val kept = packSize.replace(line, " ").replace(stripWords, " ").replace(Regex("\\s+"), " ").trim()
        val letters = kept.count(Char::isLetter)
        if (letters < 3) return null
        if (claims.replace(kept, " ").count(Char::isLetter) < 3) return null // only claims
        val visible = kept.count { !it.isWhitespace() }
        if (letters < visible * 0.6) return null // mostly digits and symbols: shiny-pack noise
        // A long "word" with no vowel is broken reading ("Xbrtk"), not a name.
        if (words(kept).any { w -> w.length >= 5 && w.all(Char::isLetter) && !vowels.containsMatchIn(w) }) return null
        return kept
    }

    // --- Layout ---

    private class Line(val text: String, val cx: Double, val cy: Double, val h: Double, val left: Double, val right: Double, val top: Double, val bottom: Double, val tilt: Double, val foreign: Boolean)

    private class Group(val lines: List<Line>) {
        val text get() = lines.joinToString(" ") { it.text }
        val h get() = lines.map { it.h }.sorted()[lines.size / 2]
        val cx get() = lines.sumOf { it.cx } / lines.size
        val cy get() = lines.sumOf { it.cy } / lines.size
        val top get() = lines.minOf { it.top }
        val bottom get() = lines.maxOf { it.bottom }
        val tilt get() = lines.maxOf { it.tilt }
        val foreign get() = lines.any { it.foreign }
    }

    /** Suggests name, brand and flavour from a pack photo's text and positions. */
    fun suggest(layout: TextLayout): PhotoSuggestion? {
        val pieces = layout.pieces.filter { it.corners.size == 4 && (it.confidence ?: 1f) >= 0.5f }
        if (pieces.isEmpty()) return suggestFromPhotoText(layout.text)

        // Straighten by the main angle of the bigger text, as for receipts.
        val angles = pieces.map { angleDeg(it) }
        val heights = pieces.map { heightOf(it) }
        val hTop = heights.maxOrNull() ?: return null
        val main = median(pieces.indices.filter { heights[it] >= hTop * 0.5 }.map { angles[it] })
        val rad = -main * PI / 180
        fun rx(p: Pt) = p.x * cos(rad) - p.y * sin(rad)
        fun ry(p: Pt) = p.x * sin(rad) + p.y * cos(rad)

        // The frame: the photo when its size is known, else the box around all the text.
        val all = pieces.flatMap { it.corners }
        val (fx0, fy0, fx1, fy1) = if (layout.width > 0 && layout.height > 0) {
            listOf(0.0, 0.0, layout.width.toDouble(), layout.height.toDouble())
        } else listOf(all.minOf { it.x }.toDouble(), all.minOf { it.y }.toDouble(), all.maxOf { it.x }.toDouble(), all.maxOf { it.y }.toDouble())
        val midX = (fx0 + fx1) / 2
        val midY = (fy0 + fy1) / 2
        val halfW = max((fx1 - fx0) / 2, 1.0)
        val halfH = max((fy1 - fy0) / 2, 1.0)

        // Brand: a known brand anywhere; the one in the biggest text wins.
        var brand = ""
        var brandH = -1.0
        for ((i, p) in pieces.withIndex()) {
            val b = brandIn(p.text) ?: continue
            if (heights[i] > brandH) { brand = b; brandH = heights[i] }
        }

        val lines = pieces.mapIndexedNotNull { i, p ->
            val kept = usableLine(p.text) ?: return@mapIndexedNotNull null
            val xs = p.corners.map(::rx)
            val ys = p.corners.map(::ry)
            val c = p.corners
            Line(
                kept, c.sumOf { it.x.toDouble() } / 4, c.sumOf { it.y.toDouble() } / 4, heights[i],
                xs.min(), xs.max(), ys.min(), ys.max(), abs(angleDiff(angles[i], main)), OffCheck.hasForeignWords(kept),
            )
        }
        // A badge phrase split over two lines ("Great" / "Taste"): both lines go.
        val split = mutableSetOf<Line>()
        for (a in lines) {
            val b = lines.filter { it !== a && it.top >= a.top && it.top - a.bottom < 1.5 * a.h && min(it.right, a.right) > max(it.left, a.left) }
                .minByOrNull { it.top } ?: continue
            if (usableLine(a.text + " " + b.text) == null) { split += a; split += b }
        }
        val usable = lines.filter { it !in split }
        val hMax = usable.maxOfOrNull { it.h } ?: return brandOnly(brand)
        val big = usable.filter { it.h >= hMax * SMALL_PRINT }

        // Two- or three-line names: similar height, close below, overlapping, same language.
        val groups = mutableListOf<MutableList<Line>>()
        for (l in big.sortedBy { it.top }) {
            val g = groups.firstOrNull { g ->
                val last = g.last()
                g.size < 3 && abs(l.h - last.h) <= 0.25 * max(l.h, last.h) && l.top - last.bottom < 0.8 * last.h &&
                    l.top >= last.top && min(l.right, last.right) > max(l.left, last.left) && l.foreign == last.foreign &&
                    l.tilt <= TILT_DEGREES && last.tilt <= TILT_DEGREES
            }
            if (g != null) g += l else groups += mutableListOf(l)
        }

        fun withoutBrand(t: String): String {
            if (brand.isEmpty()) return t
            val bw = words(brand)
            val tw = t.split(Regex("\\s+")).filter { it.isNotEmpty() }
            val at = indexOfPhrase(tw.map { normalise(it).replace(" ", "") }, bw.map { it.replace(" ", "") })
            return if (at < 0) t else (tw.take(at) + tw.drop(at + bw.size)).joinToString(" ")
        }
        fun nameLike(t: String) = productTypes.any { it in words(t) } || suggestCategory(t, useModifiers = false) != null

        data class Scored(val g: Group, val text: String, val score: Double, val foodish: Boolean)
        val scored = groups.map(::Group).mapNotNull { g ->
            val t = withoutBrand(g.text).trim()
            if (words(t).none { w -> w.length >= 3 && w.any(Char::isLetter) && w !in filler }) return@mapNotNull null // brand only
            val size = g.h / hMax
            val dx = (g.cx - midX) / halfW
            val dy = (g.cy - midY) / halfH
            val central = 1 - min(1.0, sqrt((dx * dx + dy * dy) / 2))
            val food = nameLike(t)
            var s = 0.65 * size + 0.25 * central + 0.10 * (if (food) 1.0 else 0.4)
            if (g.tilt > TILT_DEGREES) s -= 0.30
            if (g.foreign) s -= 0.20
            Scored(g, t, s, food)
        }.sortedByDescending { it.score }

        var best = scored.firstOrNull()?.takeIf { it.score >= MIN_SCORE }
        // Close call: the one that names a food or product wins.
        scored.getOrNull(1)?.let { second -> if (best != null && !best!!.foodish && second.foodish && best!!.score - second.score < 0.08) best = second }

        var name = best?.text.orEmpty()
        var flavour = ""
        // "… flavour" inside the name: those words are the flavour.
        val nw = name.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val fAt = nw.indexOfFirst { normalise(it).trim() in flavourWords }
        if (fAt > 0) {
            flavour = nw.take(fAt).joinToString(" ")
            name = nw.drop(fAt + 1).joinToString(" ").ifBlank { name }
        }
        // Else a smaller line just below the name with flavour or taste words.
        if (flavour.isEmpty() && best != null) {
            val g = best!!.g
            scored.map { it.g }.filter { it !== g && it.top >= g.bottom - g.h * 0.2 && it.top - g.bottom < 2 * g.h && it.h < g.h }
                .minByOrNull { it.top }
                ?.let { under ->
                    val w = words(under.text)
                    if (w.any { it in flavourWords || it in tasteWords } || w.firstOrNull() == "with") {
                        flavour = under.text.split(Regex("\\s+")).filter { normalise(it).trim() !in flavourWords }.joinToString(" ")
                    }
                }
        }

        name = tidyCase(name).take(FieldLimits.TEXT)
        flavour = tidyCase(flavour).take(FieldLimits.TEXT)
        if (name.isEmpty() && flavour.isEmpty()) return brandOnly(brand)
        val everything = lines.joinToString(" ") { it.text }
        return PhotoSuggestion(
            name = name, brand = brand.take(FieldLimits.TEXT), variant = flavour,
            categoryName = suggestCategory(name).takeIf { name.isNotEmpty() } ?: suggestCategory(everything),
        )
    }

    private fun brandOnly(brand: String) = if (brand.isEmpty()) null else PhotoSuggestion(brand = brand.take(FieldLimits.TEXT))

    private fun brandIn(text: String): String? {
        val t = words(text)
        var best: String? = null
        var bestLen = 0
        for (b in KnownBrands) {
            val bw = words(b)
            if (indexOfPhrase(t, bw) >= 0 && bw.size > bestLen) { best = b; bestLen = bw.size }
        }
        return best
    }

    /** "CRUNCHY GHERKINS" → "Crunchy gherkins"; mixed case kept. Stray punctuation at the ends goes. */
    internal fun tidyCase(t: String): String {
        val s = t.trim().trim('-', '·', ',', '.', ':', ';', '|', '*', '/').trim().replace(Regex("\\s+"), " ")
        val letters = s.filter(Char::isLetter)
        return if (letters.length >= 3 && letters.all { it.isUpperCase() }) s.lowercase().capFirst() else s.capFirst()
    }

    private fun angleDeg(p: TextPiece): Double =
        atan2((p.corners[1].y - p.corners[0].y).toDouble(), (p.corners[1].x - p.corners[0].x).toDouble()) * 180 / PI

    private fun angleDiff(a: Double, b: Double): Double {
        var d = a - b
        while (d > 180) d -= 360
        while (d < -180) d += 360
        return d
    }

    private fun heightOf(p: TextPiece): Double {
        val a = p.corners[0]; val d = p.corners[3]
        return max(sqrt(((a.x - d.x) * (a.x - d.x) + (a.y - d.y) * (a.y - d.y)).toDouble()), 1.0)
    }

    private fun median(v: List<Double>): Double = v.sorted().let { s -> if (s.isEmpty()) 0.0 else if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2 }
}
