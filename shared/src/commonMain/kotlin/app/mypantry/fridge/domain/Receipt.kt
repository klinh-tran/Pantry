package app.mypantry.fridge.domain

/**
 * One item line read off a receipt or self-checkout screen. [raw] is the line as printed, without
 * price or quantity (shown as "Read as" and used for ReceiptAlias). [ocrFixed]: the quantity had
 * to be guessed from OCR look-alikes ("Z x" → 2). [check]: the quantity or weight didn't add up, so
 * the line says "Check this". [noName]: a priced line with no readable English name (left empty
 * for the user to type; [raw] keeps what was printed). [amount]: what the line costs as printed
 * (all of its quantity), null when it shows no price. [edge]: the first or last row of a photo that
 * reads as garbled (cut by the photo or the screen's scroll edge).
 */
data class ReceiptItem(
    val raw: String,
    val qty: Double = 1.0,
    val ocrFixed: Boolean = false,
    val check: Boolean = false,
    val noName: Boolean = false,
    val amount: Double? = null,
    val edge: Boolean = false,
)

/**
 * One photo read: its item lines, and what it says they should add up to. [total]: TOTAL on a
 * receipt, "Total price" on a checkout screen. [count]: the screen's item count ("Item registration
 * 11)"). [discounts]: negative amounts among the items (multibuy, loyalty prices), as a positive sum.
 */
data class ReceiptPage(
    val items: List<ReceiptItem>,
    val total: Double? = null,
    val count: Int? = null,
    val discounts: Double = 0.0,
)

/** Suggested fields for a receipt line, from the abbreviation list, PhotoText and the category keywords. */
data class ReceiptGuess(
    val name: String,
    val brand: String = "",
    val variant: String = "",
    val categoryName: String? = null,
    /** Show "Check this": unknown abbreviation, guessed letters, no category or a guessed quantity. */
    val uncertain: Boolean = false,
)

/**
 * Turns receipt text (paper or self-checkout screen, any OCR mess) into item lines. All local.
 *
 * Only the item section is read: from the first priced line to the first total or payment line
 * (TOTAL, SUBTOTAL, BALANCE DUE, CARD, CASH…, whole words at the start of a line with nothing but
 * payment words after them). Header, payment, VAT, points and footer text never become items, nor
 * do discounts. A priced line in the section that can't be understood stays, marked "Check this".
 */
object ReceiptText {

    // ---------- Reading one photo ----------

    /**
     * Every item line in one photo, read row by row from where the words are ([ReceiptRows]).
     * The plain text is the fallback: when there's no position data, or the rows give no items.
     */
    fun read(layout: TextLayout): List<ReceiptItem> = readPage(layout).items

    /** Every item line in one photo's text, in order, duplicates not yet merged. */
    fun read(text: String): List<ReceiptItem> = readPage(text).items

    /** [read] with the photo's total, item count and discounts. */
    fun readPage(layout: TextLayout): ReceiptPage {
        if (layout.pieces.isNotEmpty()) {
            val rows = ReceiptRows.layout(layout.pieces)
            val byRow = readPage(rows.rows.joinToString("\n"))
            if (byRow.items.isNotEmpty()) return byRow.copy(total = rows.total ?: byRow.total, count = rows.count ?: byRow.count)
        }
        return readPage(layout.text)
    }

    /** [read] with the text's total, item count and discounts. */
    fun readPage(text: String): ReceiptPage {
        val lines = text.lines().map(::normalise).filter { it.isNotEmpty() }
        val shop = ReceiptShops.detect(lines.takeWhile { !hasPrice(it) }.take(12))
        val rules = Rules(shop)

        // The item section: first priced line → first stop line after it.
        val firstPriced = lines.indexOfFirst { hasPrice(it) && !rules.stop(it) && !rules.skip(it) }
        val firstStop = lines.indexOfFirst { rules.stop(it) }
        var sectionEnd = -1
        val section: List<String> = when {
            firstPriced < 0 -> lines.subList(0, if (firstStop < 0) lines.size else firstStop) // no prices at all
            // Names first, prices after the total (ML Kit read the price column as a separate block).
            firstStop in 0 until firstPriced && lines.subList(0, firstStop).count { !hasPrice(it) && looksLikeItem(it) } >= 2 ->
                lines.subList(0, firstStop)
            else -> {
                val end = lines.withIndex().firstOrNull { (i, l) -> i > firstPriced && rules.stop(l) }?.index ?: lines.size
                sectionEnd = end
                // Unpriced lines above the first priced line are header text, except the first item's
                // name: when that priced line is only its weight or quantity ("0.456 kg @ £2.00/kg"), or
                // the second half of a split name ("OAT MILK BARISTA" / "1L £1.40").
                val above = lines.getOrNull(firstPriced - 1)
                val first = lineCand(lines[firstPriced], rules)
                val nameAbove = above != null && !hasPrice(above) && !rules.skip(above) && first != null &&
                    (first.subLine || looksLikeItem(cleanName(above, false)) && first.joinsAbove())
                val start = if (nameAbove) firstPriced - 1 else firstPriced
                lines.subList(start, end)
            }
        }

        val cands = mutableListOf<Cand>()
        var discounts = 0.0
        for (line in section) {
            if (rules.stop(line)) continue
            negativeAmount(line)?.let { discounts += it } // multibuy, loyalty price: what the total takes off
            if (rules.hardSkip(line)) continue
            // A priced line that only trips a generic filter ("VITAMIN B12 2PK" looks like a postcode,
            // "BREAD BASKET ROLLS" has "basket") stays, marked "Check this"; unpriced ones go.
            val soft = rules.softSkip(line)
            val c = (lineCand(line, rules) ?: continue).let { if (soft) it.copy(flag = true) else it }
            if (soft && !c.priced) continue
            val prev = cands.lastOrNull()
            when {
                // A sub-line under an item: a quantity ("2 @ £1.00 £2.00", "1 x £0.56") or a weight
                // ("0.456 kg @ £2.00/kg"). It belongs to the line above.
                c.subLine && prev != null -> cands[cands.lastIndex] = prev.absorb(c)
                c.subLine && !c.priced -> Unit // a quantity with nothing above it and no price
                // A priced weight or quantity with nothing above it: kept for the user to name.
                c.subLine -> cands += c.copy(subLine = false, noName = true, printed = line.take(FieldLimits.TEXT))
                else -> cands += c
            }
        }

        // Mostly priced lines: an unpriced line is either the first half of a split name (joined
        // with the short priced line after it) or header/footer text (dropped).
        val pricedMode = cands.isNotEmpty() && cands.count { it.priced } * 2 >= cands.size
        val out = mutableListOf<Cand>()
        var k = 0
        while (k < cands.size) {
            val c = cands[k]
            val next = cands.getOrNull(k + 1)
            if (pricedMode && !c.priced) {
                if (next != null && next.joinsAbove()) {
                    out += next.copy(name = c.name + " " + next.name, noName = false, qty = next.qty ?: c.qty, qtyFixed = next.qtyFixed || c.qtyFixed)
                    k += 2
                    continue
                }
                k++
                continue
            }
            if (!pricedMode && c.noName) { k++; continue } // a list without prices: noise stays out
            out += c
            k++
        }
        val items = out.map { it.finish() }.toMutableList()
        // The first and last rows may be cut by the photo or the screen's scroll edge.
        for (i in listOf(0, items.lastIndex).distinct()) {
            val it = items.getOrNull(i) ?: continue
            if (garbled(it.raw)) items[i] = it.copy(edge = true, check = true)
        }
        val total = if (sectionEnd in lines.indices) totalIn(lines.subList(sectionEnd, minOf(lines.size, sectionEnd + 8))) else null
        return ReceiptPage(items, total, countIn(lines), round2(discounts))
    }

    /**
     * All the photos of one receipt or screen, top to bottom, as one list: where photos overlap the
     * repeated rows are dropped once, then identical lines are added together ("4 rows of Fresh Cut
     * Chervil" → ×4). An overlap is two or more rows in a row the same, or a garbled edge row that
     * matches the previous photo's last row (same price, nearly the same name or the same code end).
     * A single clean row that repeats is counted again: it may really be another one, and the total
     * check says if it isn't. The last total and count found are kept; discounts add up.
     */
    fun mergePages(pages: List<ReceiptPage>): ReceiptPage {
        val all = mutableListOf<ReceiptItem>()
        for (page in pages) {
            var rows = page.items
            var overlap = 0
            for (n in minOf(all.size, rows.size) downTo 2) {
                val tail = all.subList(all.size - n, all.size)
                if ((0 until n).all { key(tail[it].raw) == key(rows[it].raw) && tail[it].qty == rows[it].qty }) { overlap = n; break }
            }
            if (overlap == 0 && all.isNotEmpty() && rows.firstOrNull()?.edge == true && sameRow(rows.first(), all.last())) overlap = 1
            rows = rows.drop(overlap)
            // A garbled edge row that matches another row reads as that row ("Fresh Cut ChervU" → "Fresh Cut Chervil"), still "Check this".
            val page2 = rows
            rows = rows.map { r ->
                if (!r.edge) return@map r
                val twin = (all + page2).firstOrNull { o -> o !== r && !o.edge && sameRow(r, o) } ?: return@map r
                r.copy(raw = twin.raw, noName = twin.noName)
            }
            all += rows
        }
        val byKey = LinkedHashMap<String, ReceiptItem>()
        for (item in all) {
            val k = key(item.raw)
            byKey[k] = byKey[k]?.let {
                it.copy(
                    qty = it.qty + item.qty, ocrFixed = it.ocrFixed || item.ocrFixed, check = it.check || item.check,
                    amount = if (it.amount != null && item.amount != null) round2(it.amount + item.amount) else null,
                )
            } ?: item
        }
        return ReceiptPage(
            byKey.values.toList(),
            total = pages.lastOrNull { it.total != null }?.total,
            count = pages.lastOrNull { it.count != null }?.count,
            discounts = round2(pages.sumOf { it.discounts }),
        )
    }

    /** A garbled row and a clean one are the same item: same price and a close name or the same code end. */
    private fun sameRow(a: ReceiptItem, b: ReceiptItem): Boolean {
        val pa = a.amount?.div(a.qty)
        val pb = b.amount?.div(b.qty)
        if (pa == null || pb == null || kotlin.math.abs(pa - pb) > 0.005) return false
        val ca = codeEnd(a.raw)
        val cb = codeEnd(b.raw)
        if (ca != null && ca == cb) return true
        val na = key(stripCode(a.raw))
        val nb = key(stripCode(b.raw))
        return na.length >= 4 && editDistance(na, nb) <= 2
    }

    /** The last 4 digits of an item code at the end of a line ("OUS3046" and "0073046" → "3046"). */
    private fun codeEnd(raw: String): String? {
        val last = raw.trim().split(' ').lastOrNull() ?: return null
        val digits = last.map { c -> when (c) { 'O', 'o' -> '0'; 'I', 'l' -> '1'; else -> c } }.filter(Char::isDigit)
        return if (last.length >= 5 && digits.size >= 4) digits.takeLast(4).joinToString("") else null
    }

    private fun stripCode(raw: String) =
        raw.trim().split(' ').let { ws -> if (ws.size > 1 && codeEnd(raw) != null) ws.dropLast(1) else ws }.joinToString(" ")

    private fun editDistance(a: String, b: String): Int {
        if (kotlin.math.abs(a.length - b.length) > 2) return 3
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1)
            cur[0] = i
            for (j in 1..b.length) cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            prev = cur
        }
        return prev[b.length]
    }

    /**
     * Reads as garbled: an item code with letters inside it ("OUS3046"), or a short word in odd mixed
     * case ("ChU"; not "McCain").
     */
    private fun garbled(raw: String): Boolean = raw.split(' ').any { w ->
        val code = w.length >= 5 && w.count(Char::isDigit) >= 3 && w.count(Char::isLetter) >= 2 && !sizeRe.matches(w.lowercase())
        val oddCase = w.length in 2..4 && w.all(Char::isLetter) && Regex("[a-z][A-Z]").containsMatchIn(w) && !w.startsWith("Mc")
        code || oddCase
    }

    private val totalStarts = listOf(
        "total", "total to pay", "balance", "balance due", "balance to pay", "amount due", "to pay", "subtotal", "sub total",
    ).map { it.split(' ') }

    /** The amount on the receipt's total line (TOTAL before SUBTOTAL; not "TOTAL SAVINGS"). */
    private fun totalIn(lines: List<String>): Double? {
        val found = lines.mapNotNull { line ->
            val ws = ReceiptShops.words(latinOnly(line).first).split(' ').filter { it.isNotEmpty() }
            val start = totalStarts.filter { sw -> ws.size >= sw.size && ws.subList(0, sw.size) == sw }.maxByOrNull { it.size }
                ?: return@mapNotNull null
            if (ws.drop(start.size).any { it in setOf("saving", "savings", "discount", "discounts", "points", "items", "item") }) return@mapNotNull null
            val amount = line.split(' ').lastOrNull { isPrice(it) && !it.startsWith("-") && !it.endsWith("-") }?.let(::number)
                ?: return@mapNotNull null
            (start.first() == "subtotal" || start.first() == "sub") to amount
        }
        return (found.firstOrNull { !it.first } ?: found.firstOrNull())?.second
    }

    /** A negative amount on a line ("-£0.50", "0.50-"), as a positive number. */
    private fun negativeAmount(line: String): Double? {
        val ts = latinOnly(line).first.split(' ').filter { it.isNotEmpty() }
        val i = ts.indices.lastOrNull { isPrice(ts[it]) && (ts[it].startsWith("-") || ts[it].endsWith("-") || (it > 0 && ts[it - 1] == "-")) }
            ?: return null
        return number(ts[i])?.takeIf { it > 0 }
    }

    private val countRe = listOf(
        Regex("""(?i)item\s+registration\s*\(?(\d{1,3})\)?"""),
        Regex("""(?i)^items?:?\s*(\d{1,3})$"""),
        Regex("""(?i)^(\d{1,3})\s+items?$"""),
    )

    /** The screen's item count ("Item registration 11)", "Items 4"), or null. */
    internal fun countIn(lines: List<String>): Int? = lines.firstNotNullOfOrNull { l ->
        countRe.firstNotNullOfOrNull { it.find(l.trim())?.groupValues?.get(1)?.toIntOrNull() }
    }

    /** [mergePages] for item lines only. */
    fun merge(pages: List<List<ReceiptItem>>): List<ReceiptItem> = mergePages(pages.map { ReceiptPage(it) }).items

    /** ReceiptAlias key: case, spacing and OCR look-alikes (l/1/I, 0/O…) don't matter. */
    fun key(raw: String): String = fold(raw.lowercase().replace(Regex("\\s+"), " ").trim()).take(FieldLimits.TEXT)

    // ---------- One line ----------

    private data class Weigh(val kg: Double, val perKg: Double)

    private data class Cand(
        val name: String,
        val qty: Double?,
        val priced: Boolean,
        val qtyFixed: Boolean,
        /** Price of one, from "x £1.29" / "@ £1.00" when the line also has its total. */
        val unit: Double? = null,
        /** The line's amount (the last price on it). */
        val total: Double? = null,
        val weigh: Weigh? = null,
        /** Only a quantity or a weight: belongs to the line above. */
        val subLine: Boolean = false,
        val noName: Boolean = false,
        /** What "Read as" shows for a line without a readable name. */
        val printed: String = name,
        /** Kept although it looked like header or footer text: "Check this". */
        val flag: Boolean = false,
    ) {
        /** A priced line that can be the second half of a split name: at most two words, or a leftover like "1L". */
        fun joinsAbove() = priced && !subLine && name.isNotEmpty() && name.split(' ').count { w -> w.any(Char::isLetter) } <= 2

        /** A quantity or weight sub-line joins this item. */
        fun absorb(s: Cand) = copy(
            qty = s.qty ?: qty, qtyFixed = qtyFixed || s.qtyFixed, priced = priced || s.priced,
            unit = s.unit ?: unit, total = total ?: s.total, weigh = s.weigh ?: weigh, flag = flag || s.flag,
        )

        /** Quantity from the prices when they divide exactly; otherwise 1 and "Check this". */
        fun finish(): ReceiptItem {
            var q = qty
            var check = false
            when {
                weigh != null -> {
                    // A weighed item is one item; its weight stays in what was printed.
                    if (total != null && kotlin.math.abs(round2(weigh.kg * weigh.perKg) - total) > 0.011) check = true
                    if (q == null || q != 1.0) q = 1.0
                }
                unit != null && total != null && unit > 0 -> {
                    val n = total / unit
                    val whole = kotlin.math.round(n)
                    if (kotlin.math.abs(n - whole) < 0.005 && whole in 1.0..99.0) {
                        if (q != null && q != whole) check = true
                        q = whole
                    } else {
                        q = 1.0; check = true
                    }
                }
            }
            val n = q ?: 1.0
            // What the line costs: its printed amount, or the price of one times the quantity ("2 x £0.99").
            val amount = total ?: unit?.let { round2(it * n) }
            return ReceiptItem(if (noName) printed else name, n, qtyFixed, check || noName || flag, noName, amount)
        }
    }

    private fun round2(d: Double) = kotlin.math.round(d * 100) / 100

    /** A line's item text, prices, quantity and weight; null when it's nothing (no letters, no price). */
    private fun lineCand(line: String, rules: Rules): Cand? {
        val (latin, foreign) = latinOnly(line)
        var s = latin
        // Spaces around a glued "x£1.29" / "@1.00", but not inside a size ("4x415g").
        s = s.replace(Regex("""(?<=[\d\p{L}])([x×@])(?=£?\d{1,4}[.,]\d{2}(?!\d))"""), " $1 ").replace(Regex("""([x×@])£"""), "$1 £")

        // Weighed: "0.456 kg @ £2.00/kg", "0.82kg x 3.50 GBP/kg", "0.82 kg at £3.50 per kg".
        var weigh: Weigh? = null
        weighRe.find(s)?.let { m ->
            val kg = number(m.groupValues[1]); val per = number(m.groupValues[2])
            if (kg != null && per != null && kg > 0) { weigh = Weigh(kg, per); s = s.removeRange(m.range).trim() }
        }

        // Prices out (and the tax letter after them); a negative price is a discount.
        val tokens = s.split(' ').filter { it.isNotEmpty() }.toMutableList()
        val priceAt = tokens.indices.filter { isPrice(tokens[it]) }
        if (priceAt.any { tokens[it].startsWith("-") || tokens[it].endsWith("-") || (it > 0 && tokens[it - 1] == "-") }) return null
        var unit: Double? = null
        var total: Double? = null
        var explicit: Int? = null
        val drop = mutableSetOf<Int>()
        if (priceAt.isNotEmpty()) {
            total = number(tokens[priceAt.last()])
            drop += priceAt
            // Two prices and an "x" or "@" before the first: price of one, then the line total.
            if (priceAt.size >= 2) {
                val u = priceAt.firstOrNull { it > 0 && tokens[it - 1] in qtyMarks }
                if (u != null) {
                    unit = number(tokens[u]); drop += u - 1
                    val before = u - 2
                    if (before >= 0 && tokens[before].length <= 2 && tokens[before].all(Char::isDigit)) {
                        explicit = tokens[before].toInt(); drop += before // "2 x £0.99"
                    } else if (before >= 0) {
                        // "Weight2 x £0.99": the quantity glued to the name or the item code.
                        Regex("""^(.*\p{L})(\d{1,2})$""").matchEntire(tokens[before])?.let { g ->
                            explicit = g.groupValues[2].toInt(); tokens[before] = g.groupValues[1]
                        }
                    }
                }
            }
            // One price after "x" or "@" ("2 x £0.99", "1x £0.56"): the price of one, not the line's amount.
            if (priceAt.size == 1 && priceAt[0] > 0 && (tokens[priceAt[0] - 1] in qtyMarks || glued.matches(tokens[priceAt[0] - 1]))) {
                unit = total; total = null
            }
            priceAt.forEach { p -> tokens.getOrNull(p + 1)?.let { t -> if (taxFlag.matches(t)) drop += p + 1 } }
        }
        val priced = priceAt.isNotEmpty() || weigh != null
        var rest = tokens.filterIndexed { i, t -> i !in drop && t != "£" && t != "-" && t != "*" }.joinToString(" ").trim()

        // Only a quantity ("2 @", "x3", "Qty 2", "1 x"): a sub-line for the line above.
        if (!foreign && unit != null && total != null && rest.none(Char::isLetter)) {
            return Cand("", explicit?.toDouble(), priced, false, unit, total, weigh, subLine = true) // "2 @ £1.00 £2.00"
        }
        if (!foreign) qtyOnly.matchEntire(rest)?.let { m ->
            val (n, fixed) = qtyOf(m.groupValues.drop(1).first { it.isNotEmpty() }) ?: return@let
            return Cand("", n, priced, fixed, unit, total, weigh, subLine = true)
        }
        if (!foreign && weigh != null && !looksLikeItem(cleanName(rest, foreign))) {
            return Cand("", null, true, false, null, total, weigh, subLine = true)
        }

        var qty: Double? = explicit?.toDouble()
        var fixed = false
        if (qty == null) {
            for (re in qtyPatterns) {
                val m = re.find(rest) ?: continue
                val q = qtyOf(m.groupValues.drop(1).firstOrNull { it.isNotEmpty() } ?: continue) ?: continue
                qty = q.first; fixed = q.second
                rest = rest.removeRange(m.range).trim()
                break
            }
        }
        val name = cleanName(rest, foreign)
        if (looksLikeItem(name)) return Cand(name, qty, priced, fixed, unit, total, weigh)
        if (!priced) return null
        // Priced, but no readable name: kept for the user to name, with its price and quantity.
        // "Read as" shows the whole line, prices too, so it can be matched against the paper.
        val printed = line
        // Its leftover text ("1L") may still be the end of a name split over two lines.
        return Cand(name, qty, true, fixed, unit, total, weigh, noName = true, printed = printed.take(FieldLimits.TEXT))
    }

    /** Item codes, a dangling "x"/"@", punctuation and (next to Chinese or Korean text) recognition noise out of a name. */
    private fun cleanName(s: String, foreign: Boolean): String {
        var words = s.split(' ').filter { it.isNotEmpty() }
        if (foreign) words = words.filter { w -> !isNoise(w) }
        else words = words.filter { w -> w == "&" || w.any { it.isLetterOrDigit() } }
            // OCR noise like "#E", "~|", "Ai!": tokens with as many odd symbols as letters go; odd symbols out of the rest.
            .filter { w -> w == "&" || w.count { it in oddSymbols } < w.count { it.isLetterOrDigit() } }
            .map { w -> w.filter { it !in oddSymbols } }.filter { it.isNotEmpty() }
        var t = words.joinToString(" ")
            .replace(Regex("""(?<=\s)(\d{5,8})[A-Za-z]$"""), "$1") // a stray letter after the item code ("0071352l")
        repeat(3) {
            t = t.replace(Regex("""\s+[x×@*]$"""), "") // "Snack Peppers 007135 x"
                .replace(Regex("""\s+\d{3,}$"""), "") // trailing item code
                .replace(Regex("""^\d{5,}\s+"""), "") // leading item code (Aldi style)
                .trim()
        }
        return t.trim(' ', '.', ',', ':', '-', '*', '#')
    }

    /** Never part of a product name ("&", "'", "-", ".", "%", "/" are). */
    private const val oddSymbols = """!#~|^`{}[]<>\_=+?;"®™©"""

    /** A token that is OCR noise left by non-Latin text: symbols, or 1–2 letters that aren't a known word. */
    private fun isNoise(w: String): Boolean {
        if (w.none { it.isLetterOrDigit() }) return true
        if (w.any { !it.isLetterOrDigit() && it !in "&'-." }) return true
        if (w.all(Char::isDigit)) return false
        if (sizeRe.matches(w.lowercase())) return false
        val lw = w.lowercase()
        return w.count(Char::isLetter) <= 2 && lw !in abbreviations && lw !in vocabulary && lw !in setOf("&", "x")
    }

    /** Latin text only: Chinese, Korean, Japanese and other scripts out; fullwidth letters and digits made plain. */
    private fun latinOnly(line: String): Pair<String, Boolean> {
        var foreign = false
        val sb = StringBuilder()
        for (ch in line) {
            val c = ch.code
            when {
                c in 0xFF01..0xFF5E -> sb.append((c - 0xFEE0).toChar()) // fullwidth "£１.２０" → "£1.20"
                c in 0x3000..0x303F || c in 0xFF5F..0xFFEF -> { foreign = true; sb.append(' ') } // CJK punctuation
                ch.isLetter() && c > 0x024F && c !in 0x1E00..0x1EFF -> { foreign = true; sb.append(' ') } // not Latin (Vietnamese kept)
                else -> sb.append(ch)
            }
        }
        return sb.toString().replace(Regex("\\s+"), " ").trim() to foreign
    }

    private fun normalise(raw: String) = raw.replace('\t', ' ').replace(Regex("\\s+"), " ").trim()

    private fun hasPrice(line: String) = latinOnly(line).first.split(' ').any(::isPrice) || weighRe.containsMatchIn(line)

    private val qtyMarks = setOf("x", "X", "×", "@", "*")
    /** "1x", "2x": a count glued to its "x". */
    private val glued = Regex("""^\d{1,2}[xX×]$""")
    private val taxFlag = Regex("""^(?:[A-Z]|\*|[A-Z]\*|\([A-Z]\))$""")
    private val weighRe = Regex(
        """(\d{1,3}[.,]\d{1,3})\s?kgs?\s?(?:@|x|×|at)\s?£?(\d{1,4}[.,]\d{2})\s?(?:/\s?kg|per\s?kg|(?:gbp|eur)\s?/\s?kg)?""",
        RegexOption.IGNORE_CASE,
    )

    private fun number(t: String): Double? =
        t.trim('£', '€', '$', '-').map { c -> when (c) { 'O', 'o' -> '0'; 'I', 'l' -> '1'; ',' -> '.'; else -> c } }.joinToString("").toDoubleOrNull()

    private val priceToken = Regex("""^-?[£€$]?-?[0-9OoIl]{1,4}[.,][0-9OoIl]{2}-?$""")
    private fun isPrice(t: String) = priceToken.matches(t) && t.any(Char::isDigit) || (t.startsWith("£") && t.length > 1 && t.drop(1).any(Char::isDigit) && t.drop(1).none(Char::isLetter))

    private const val Q = """([0-9OoIlZzSsB|]{1,2})"""
    private val qtyOnly = Regex("""^(?:$Q\s?[@xX×*]|[xX×]\s?$Q|[Qq][Tt][Yy]:?\s?$Q)(?:\s?@.*)?$""")
    private val qtyPatterns = listOf(
        // OCR look-alike digits only when spaced ("Z x"), so "CEREAL BOX" isn't 80 boxes.
        Regex("""^(?:$Q\s[xX×*]|(\d{1,2})[xX×*])\s+(?=\p{L})"""), // "2 x Walkers…", "2x Walkers…"
        Regex("""^[Qq][Tt][Yy]:?\s?$Q\s+"""), // "Qty 2 Lurpak…"
        Regex("""\s(?:$Q\s|(\d{1,2}))[xX×@](?:\s?@.*)?$"""), // "…CHKN 2 x", "…NDL 3@"
        Regex("""\s[xX×]\s?$Q$"""), // "…Loose x5"
    )

    /** Quantity text to a number, mending OCR look-alikes (O→0, l→1, Z→2, S→5, B→8). 1–99 only. */
    private fun qtyOf(t: String): Pair<Double, Boolean>? {
        val mended = t.map { c ->
            when (c) { 'O', 'o' -> '0'; 'I', 'l', '|' -> '1'; 'Z', 'z' -> '2'; 'S', 's' -> '5'; 'B' -> '8'; else -> c }
        }.joinToString("")
        val n = mended.toIntOrNull() ?: return null
        if (n !in 1..99) return null
        return n.toDouble() to (mended != t)
    }

    // ---------- Which lines are items ----------

    private val date = Regex("""\b\d{1,2}[/.\-]\d{1,2}[/.\-]\d{2,4}\b""")
    private val time = Regex("""\b\d{1,2}:\d{2}\b""")
    private val postcode = Regex("""\b[A-Za-z]{1,2}\d[A-Za-z\d]?\s\d[A-Za-z]{2}\b""")
    private val address = Regex("""^\d+[a-z]?\s+.*\b(street|road|lane|avenue|way|drive|place|parade|square|retail park|high st)\b""", RegexOption.IGNORE_CASE)
    /** "001234 x": an item code before the quantity sign (only from the start of a digit run, so a long run can't backtrack). */
    private val codeThenX = Regex("""(?<!\d)\d{3,}\s?[x×@]""")
    private val multiBuy = Regex("""\b\d+\s?for\s?£?\d""", RegexOption.IGNORE_CASE)

    /**
     * Lines that end the item section: these words at the start of a line (whole words, so
     * "Cashew nuts", "Cardamom pods" and "Changeable…" are items), followed by nothing but amounts
     * and payment words (so "Cash & carry rice" is an item too).
     */
    private val stopStarts: List<List<String>> = listOf(
        "total", "subtotal", "sub total", "balance", "balance due", "amount due", "amount to pay", "to pay", "total to pay",
        "card", "cash", "visa", "mastercard", "maestro", "amex", "contactless", "change", "debit", "credit", "payment",
        "tendered", "paid", "cashback", "apple pay", "google pay",
    ).map { it.split(' ') }
    private val paymentWords = setOf(
        "due", "debit", "credit", "card", "cards", "contactless", "payment", "paid", "tendered", "amount", "gbp", "eur", "sale",
        "sterling", "visa", "mastercard", "maestro", "amex", "change", "cash", "to", "pay", "total", "items", "item", "balance",
        "savings", "saving", "sub", "subtotal", "of", "in", "by", "the", "chip", "pin", "for", "purchase", "given", "back",
        "cashback", "approved", "auth", "code", "no", "number", "acc", "account", "ending", "x", "apple", "google", "you", "your",
    )

    /** Generic discount words; each shop adds its own ([ShopQuirks.discountPhrases]). */
    private val discountWords = listOf(
        "saving", "savings", "offer", "offers", "multibuy", "promo", "promotion", "discount", "price cut", "reduced to clear",
        "price match", "coupon", "voucher", "you saved", "clubcard", "nectar", "member price", "member deal", "rollback",
    )

    /** Whole words or phrases that mark loyalty, store, VAT and screen-button lines. */
    private val ignoreWords = setOf(
        "clubcard", "nectar", "points", "point", "saving", "savings", "saved", "save",
        "discount", "coupon", "voucher", "promotion", "multibuy", "offer", "vat", "tax", "receipt", "thank", "thanks",
        "welcome", "tel", "telephone", "phone", "www", "http", "https", "auth", "aid", "pan", "merchant", "terminal",
        "transaction", "cashier", "served", "till", "refund", "void", "cancelled", "basket", "pay", "paid", "finish", "help",
        "assistance", "signature", "pin", "verified", "approved", "customer", "retain", "opening", "hours", "manager",
        "survey", "feedback", "returns", "policy", "tender", "rounding", "cashback", "loyalty", "member", "account",
    )
    private val ignorePhrases = listOf(
        "sub total", "item count", "items in", "carrier bag", "bag for life", "your items", "scan your", "next item",
        "vat no", "reg no", "price per", "you saved", "co uk", "st:", "op:", "tid:", "mid:", "trns no", "trans no",
    )

    /** The rules for one receipt: generic, plus the detected shop's quirks (or every shop's when none is named). */
    private class Rules(shop: ShopQuirks?) {
        private val shops = if (shop != null) listOf(shop) else ReceiptShops.all
        private val discounts = (discountWords + shops.flatMap { it.discountPhrases }).map(ReceiptShops::words).distinct()
        private val ignores = shops.flatMap { it.ignorePhrases }.map(ReceiptShops::words).distinct()
        private val stops = stopStarts + shops.flatMap { it.stopWords }.map { it.split(' ') }

        /** A total or payment line. */
        fun stop(line: String): Boolean {
            val words = ReceiptShops.words(latinOnly(line).first).split(' ').filter { it.isNotEmpty() } // "合计 TOTAL"
            fun payOnly(ws: List<String>) = ws.none { w -> w.any(Char::isLetter) && w !in paymentWords }
            // At the start, or after only payment words and numbers ("Items 4  Total £2.64" on a checkout screen's one row).
            for (k in words.indices) {
                if (k > 0 && !payOnly(words.subList(0, k))) return false
                val start = stops.filter { sw -> words.size - k >= sw.size && words.subList(k, k + sw.size) == sw }.maxByOrNull { it.size } ?: continue
                if (payOnly(words.drop(k + start.size))) return true
            }
            return false
        }

        /** Never an item: header or footer text, discounts, loyalty, VAT, dates, addresses, phone numbers. */
        fun skip(line: String): Boolean = hardSkip(line) || softSkip(line)

        /** Never an item, even with a price: discounts, multibuys, loyalty and the shop's own extras. */
        fun hardSkip(line: String): Boolean {
            val lower = line.lowercase()
            val w = " " + ReceiptShops.words(line) + " "
            if (multiBuy.containsMatchIn(line)) return true
            if (discounts.any { " $it " in w } || ignores.any { " $it " in w }) return true
            return ignorePhrases.any { it in lower }
        }

        /** Usually header or footer text (dates, addresses, numbers, store words); an item when it has a price in the item section. */
        fun softSkip(line: String): Boolean {
            val lower = line.lowercase()
            if (date.containsMatchIn(line) || time.containsMatchIn(line) || postcode.containsMatchIn(line) || address.containsMatchIn(line)) return true
            val digits = line.replace(Regex("""-?[£€$]?\d{1,4}[.,]\d{2}"""), "").count(Char::isDigit) // prices don't count
            if (digits >= 7 && digits > line.count(Char::isLetter) && !weighRe.containsMatchIn(line) && !codeThenX.containsMatchIn(line)) return true // phone, barcode, card number
            val words = lower.split(Regex("[^\\p{L}0-9&']+")).filter { it.isNotEmpty() }
            return words.any { it in ignoreWords }
        }
    }

    /** Words that only name the shop or the screen, never an item. */
    private val storeWords = setOf(
        "tesco", "sainsburys", "sainsbury", "asda", "morrisons", "aldi", "lidl", "waitrose", "coop", "co", "op", "iceland",
        "m", "s", "&", "marks", "spencer", "express", "extra", "metro", "superstore", "local", "supermarket", "supermarkets",
        "store", "stores", "plc", "ltd", "limited", "uk", "gb", "your", "items", "item", "self", "service", "checkout", "partnership",
        "amount", "sales", "price", "qty", "description", "gbp", "eur",
    )
    private val unitWords = setOf("kg", "g", "lb", "ml", "l", "each", "ea", "per", "kgs")

    private fun looksLikeItem(s: String): Boolean {
        if (s.count(Char::isLetter) < 3) return false
        val words = s.lowercase().replace("'", "").split(Regex("[^\\p{L}0-9&]+")).filter { it.isNotEmpty() }
        val wordy = words.filter { w -> w.any(Char::isLetter) }
        if (wordy.none { w -> w.count(Char::isLetter) >= 3 }) return false
        if (wordy.all { it in storeWords }) return false
        if (wordy.all { it in unitWords || it.endsWith("kg") }) return false // "0.765 kg @ /kg"
        return true
    }

    // ---------- Suggesting fields ----------

    /** UK supermarket shorthand (Tesco, Sainsbury's, Asda, Morrisons, Aldi, Lidl style). */
    internal val abbreviations: Map<String, String> = mapOf(
        "mlk" to "milk", "skim" to "skimmed", "skmd" to "skimmed", "s/skim" to "semi skimmed", "whl" to "whole", "whlml" to "wholemeal",
        "wmeal" to "wholemeal", "brd" to "bread", "wht" to "white", "bnns" to "bananas", "bnna" to "banana", "bnnas" to "bananas",
        "tom" to "tomatoes", "toms" to "tomatoes", "pots" to "potatoes", "ptatoes" to "potatoes", "org" to "organic", "fr" to "free",
        "rng" to "range", "lrg" to "large", "lge" to "large", "med" to "medium", "sml" to "small", "chs" to "cheese", "chse" to "cheese",
        "ched" to "cheddar", "mat" to "mature", "btr" to "butter", "sprd" to "spread", "yog" to "yoghurt", "ygt" to "yoghurt",
        "yght" to "yoghurt", "yogh" to "yoghurt", "crm" to "cream", "dbl" to "double", "sgl" to "single", "choc" to "chocolate",
        "bisc" to "biscuits", "biscs" to "biscuits", "crsps" to "crisps", "crsp" to "crisps", "mltpk" to "multipack", "mpk" to "multipack",
        "snk" to "snack", "orng" to "orange", "orge" to "orange", "appl" to "apple", "apls" to "apples", "brst" to "breast",
        "brsts" to "breasts", "fllt" to "fillet", "fllts" to "fillets", "mnc" to "mince", "mnce" to "mince", "saus" to "sausages",
        "sausg" to "sausages", "bcn" to "bacon", "ckd" to "cooked", "rce" to "rice", "bsmti" to "basmati", "basm" to "basmati",
        "spag" to "spaghetti", "pst" to "pasta", "wtr" to "water", "jce" to "juice", "sqsh" to "squash", "cof" to "coffee",
        "inst" to "instant", "ndl" to "noodles", "ndls" to "noodles", "nood" to "noodles", "grng" to "goreng", "chkn" to "chicken",
        "chk" to "chicken", "ckn" to "chicken", "seafd" to "seafood", "sfd" to "seafood", "bf" to "beef", "prwn" to "prawn",
        "prwns" to "prawns", "mush" to "mushrooms", "mshrm" to "mushrooms", "mshrms" to "mushrooms", "onn" to "onions",
        "onns" to "onions", "crts" to "carrots", "carr" to "carrots", "broc" to "broccoli", "brocc" to "broccoli", "lett" to "lettuce",
        "cuc" to "cucumber", "cucb" to "cucumber", "pepp" to "peppers", "avoc" to "avocado", "strawb" to "strawberries",
        "rasp" to "raspberries", "grps" to "grapes", "lmn" to "lemon", "lmns" to "lemons", "frzn" to "frozen", "pza" to "pizza",
        "marg" to "margherita", "sce" to "sauce", "ketch" to "ketchup", "mayo" to "mayonnaise", "bns" to "beans", "bkd" to "baked",
        "beanz" to "beans", "tna" to "tuna", "sprdble" to "spreadable", "grk" to "greek", "stl" to "style", "nat" to "natural",
        "veg" to "vegetables", "vgtbls" to "vegetables", "hlf" to "half", "swt" to "sweet", "potato" to "potatoes",
    )

    /** First word(s) that are the shop's own brand, from the shops table ([ShopQuirks.ownBrands]). */
    private val storeBrands: List<Pair<List<String>, String>> by lazy {
        ReceiptShops.all.flatMap { shop -> shop.ownBrands.map { plainWords(it) to shop.name } }.sortedByDescending { it.first.size }
    }

    /** Category when a brand's product name has no food word ("Indomie mi goreng", "Lurpak spreadable"). */
    private val brandCategory: Map<String, String> = buildMap {
        listOf("Nissin", "Indomie", "Samyang", "Nongshim", "Ottogi", "Paldo", "Mama", "Koka", "Maggi", "Heinz", "Batchelors",
            "Pot Noodle", "Lee Kum Kee", "Kikkoman", "Amoy", "Blue Dragon", "Tilda", "Patak's", "Dolmio", "Napolina").forEach { put(it, CategoryNames.CUPBOARD) }
        listOf("Lurpak", "Anchor", "Flora", "Cathedral City", "Muller", "Yeo Valley", "Arla", "Alpro", "Cravendale", "Activia",
            "Danone", "Philadelphia", "Fage", "Onken", "Oatly").forEach { put(it, CategoryNames.DAIRY) }
        listOf("Hovis", "Warburtons", "Kingsmill").forEach { put(it, CategoryNames.BAKERY) }
        listOf("Walkers", "Pringles", "Doritos", "Kettle", "McVitie's", "Cadbury", "Haribo", "KitKat", "Galaxy", "Tyrrells").forEach { put(it, CategoryNames.SNACKS) }
        listOf("Coca-Cola", "Pepsi", "Tropicana", "Ribena", "Robinsons", "Vimto", "Lucozade", "Fanta").forEach { put(it, CategoryNames.DRINKS) }
        listOf("Birds Eye", "McCain", "Young's", "Aunt Bessie's").forEach { put(it, CategoryNames.FROZEN) }
        listOf("Hellmann's", "Colman's", "Bisto").forEach { put(it, CategoryNames.SAUCES) }
    }

    /** Taste words that can follow a product type: "cup noodles chicken" → flavour "Chicken". */
    private val flavourWords = setOf(
        "chicken", "beef", "seafood", "prawn", "curry", "chilli", "spicy", "original", "bbq", "barbecue", "mushroom", "tomato",
        "vegetable", "pork", "duck", "kimchi", "cheese", "onion", "salted", "salt", "vinegar", "sweet", "sour", "goreng", "mild", "hot",
    )

    private val sizeRe = Regex("""(?<![\p{L}\d.])(?:(\d{1,2})\s?[x×]\s?)?(\d{1,4}(?:\.\d{1,3})?)\s?(kg|g|ml|cl|ltr|l|pt|pints?|pk|pack)(?![\p{L}])""")

    private val vocabulary: Set<String> by lazy {
        buildSet {
            addAll(abbreviations.keys); abbreviations.values.forEach { v -> addAll(v.split(' ')) }
            KnownBrands.forEach { b -> addAll(plainWords(b)) }
            productTypes.forEach { addAll(it.split(' ')) }
            addAll(flavourWords)
        }
    }

    /** OCR look-alikes folded together, so "NlSSlN" and "N1SSIN" both find "nissin". */
    private fun fold(s: String): String =
        s.replace("rn", "m").map { c -> when (c) { '1', 'l', '|', '!' -> 'i'; '0' -> 'o'; '5' -> 's'; '8' -> 'b'; else -> c } }.joinToString("")

    private fun plainWords(s: String) = s.lowercase().replace("'", "").replace("&", " & ").split(Regex("[^\\p{L}0-9&]+")).filter { it.isNotEmpty() }

    private fun oneSwapApart(a: String, b: String): Boolean {
        if (a.length != b.length || a.length < 3 || a == b) return false
        val diff = a.indices.filter { a[it] != b[it] }
        return diff.size == 2 && diff[1] == diff[0] + 1 && a[diff[0]] == b[diff[1]] && a[diff[1]] == b[diff[0]]
    }

    /** A word as the vocabulary knows it, and whether it had to be guessed (look-alike letters or one swap). */
    private fun mend(w: String): Pair<String, Boolean> {
        if (w in vocabulary || w.any(Char::isDigit) && w.any(Char::isLetter).not()) return w to false
        val f = fold(w)
        vocabulary.firstOrNull { it != w && fold(it) == f }?.let { return it to true }
        if (w.length >= 3) vocabulary.firstOrNull { oneSwapApart(it, w) }?.let { return it to true }
        return w to false
    }

    private fun String.capFirst() = replaceFirstChar { it.uppercase() }
    private val vowels = setOf('a', 'e', 'i', 'o', 'u', 'y')

    /**
     * Only this many lines get a name suggestion (a real receipt has far fewer). Beyond it a garbage
     * or huge photo would stall the review screen, so later lines keep their text and are marked "Check this".
     */
    const val MAX_GUESSED_LINES = 300

    /** A line past [MAX_GUESSED_LINES]: its own text as the name, no category, flagged. */
    fun unguessed(item: ReceiptItem): ReceiptGuess =
        ReceiptGuess(name = if (item.noName) "" else item.raw.lowercase().capFirst().take(FieldLimits.TEXT).trim(), uncertain = true)

    /** Name, brand, flavour/size and category for one line, plus whether it needs checking. */
    fun guess(item: ReceiptItem): ReceiptGuess {
        // No readable English name: left empty for the user to type ("Read as" shows the line).
        if (item.noName) return ReceiptGuess(name = "", uncertain = true)
        // Like plainWords, but "2.27L" keeps its decimal point for the pack size.
        var words = item.raw.lowercase().replace("'", "").replace("&", " & ").split(Regex("[^\\p{L}0-9&.]+"))
            .map { it.trim('.') }.filter { it.isNotEmpty() }.toMutableList()
        var guessed = item.ocrFixed

        // The shop's own brand ("TS", "JS"…) at the start.
        var brand = ""
        storeBrands.firstOrNull { (ws, _) -> words.size > ws.size && words.subList(0, ws.size) == ws }?.let { (ws, b) ->
            brand = b; repeat(ws.size) { words.removeAt(0) }
        }

        // Mend OCR slips, then expand shorthand.
        words = words.flatMap { w ->
            val (m, g) = mend(w)
            if (g) guessed = true
            (abbreviations[m] ?: m).split(' ')
        }.toMutableList()

        // Pack sizes ("500g", "4x415g", "6pk") out of the name. They stay out of Flavour / type too:
        // "Read as" keeps them, and the photo suggestion reads them from there.
        var text = words.joinToString(" ")
        val allWords = text
        text = sizeRe.replace(text, " ")
        words = text.split(' ').filter { w -> w.isNotEmpty() && w.any(Char::isLetter) && w !in setOf("loose", "each", "ea", "per", "&") && w.length > 1 }
            .toMutableList()

        // A known product brand (Nissin, Hovis, Heinz…).
        if (brand.isEmpty()) {
            for (b in KnownBrands) {
                val bw = plainWords(b)
                val at = (0..words.size - bw.size).firstOrNull { i -> bw.indices.all { words[i + it] == bw[it] } } ?: continue
                brand = b
                repeat(bw.size) { words.removeAt(at) }
                break
            }
        }

        // Flavour words after the product type ("cup noodles chicken").
        var flavour = ""
        val typeAt = words.indexOfLast { it in productTypes }
        if (typeAt >= 0 && typeAt < words.lastIndex && words.drop(typeAt + 1).all { it in flavourWords }) {
            flavour = words.drop(typeAt + 1).joinToString(" ").capFirst()
            words = words.take(typeAt + 1).toMutableList()
        }

        val name = words.joinToString(" ").capFirst().take(FieldLimits.TEXT)
        val variant = flavour.take(FieldLimits.TEXT)
        val category = suggestCategory(name).takeIf { name.isNotEmpty() }
            ?: suggestCategory("$name $flavour").takeIf { flavour.isNotEmpty() && name.isNotEmpty() }
            ?: suggestCategory(allWords) // words that went into the brand ("Tesco Finest Steak" → "Finest")
            ?: brandCategory[brand]
        val unknownShorthand = words.any { w -> w.length >= 2 && w.none { it in vowels } }
        return ReceiptGuess(
            name = name.ifEmpty { item.raw.lowercase().capFirst().take(FieldLimits.TEXT) },
            brand = brand,
            variant = variant,
            categoryName = category,
            uncertain = item.check || guessed || unknownShorthand || category == null || name.count(Char::isLetter) < 4,
        )
    }
}
