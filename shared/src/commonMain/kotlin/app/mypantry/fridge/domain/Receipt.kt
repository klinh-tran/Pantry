package app.mypantry.fridge.domain

/**
 * One item line read off a receipt or self-checkout screen. [raw] is the line as printed, without
 * price or quantity (shown as "Read as" and used for ReceiptAlias). [ocrFixed]: the quantity had
 * to be guessed from OCR look-alikes ("Z x" → 2).
 */
data class ReceiptItem(val raw: String, val qty: Double = 1.0, val ocrFixed: Boolean = false)

/** Suggested fields for a receipt line, from the abbreviation list, PhotoText and the category keywords. */
data class ReceiptGuess(
    val name: String,
    val brand: String = "",
    val variant: String = "",
    val categoryName: String? = null,
    /** Show "Check this": unknown abbreviation, guessed letters, no category or a guessed quantity. */
    val uncertain: Boolean = false,
)

/** Turns receipt text (paper or self-checkout screen, any OCR mess) into item lines. All local. */
object ReceiptText {

    // ---------- Reading one photo ----------

    /** Every item line in one photo, in order, duplicates not yet merged. */
    fun read(text: String): List<ReceiptItem> {
        val cands = mutableListOf<Cand>()
        for (rawLine in text.lines()) {
            val line = rawLine.replace('\t', ' ').replace(Regex("\\s+"), " ").trim()
            if (line.isEmpty() || isIgnored(line)) continue

            // Prices (and the VAT letter after them) out; a negative price is a discount line.
            val tokens = line.split(' ').toMutableList()
            var priced = false
            var negative = false
            var i = 0
            while (i < tokens.size) {
                val t = tokens[i]
                if (isPrice(t)) {
                    priced = true
                    if (t.startsWith("-") || (i > 0 && tokens[i - 1] == "-")) negative = true
                    tokens.removeAt(i)
                    if (i < tokens.size && tokens[i].length == 1 && (tokens[i][0] in 'A'..'F' || tokens[i] == "*")) tokens.removeAt(i)
                    continue
                }
                if (t == "£" || t == "-" || t == "*") { tokens.removeAt(i); continue }
                i++
            }
            if (negative) continue
            var s = tokens.joinToString(" ").trim()

            // A line that is only a quantity ("2 @", "x3", "Qty 2") belongs to the line above.
            qtyOnly.matchEntire(s)?.let { m ->
                val (n, fixed) = qtyOf(m.groupValues.drop(1).first { it.isNotEmpty() }) ?: return@let
                val prev = cands.lastOrNull() ?: return@let
                cands[cands.lastIndex] = prev.copy(qty = n, priced = prev.priced || priced, qtyFixed = fixed)
                s = ""
            }
            if (s.isEmpty()) continue

            var qty: Double? = null
            var fixed = false
            for (re in qtyPatterns) {
                val m = re.find(s) ?: continue
                val q = qtyOf(m.groupValues.drop(1).firstOrNull { it.isNotEmpty() } ?: continue) ?: continue
                qty = q.first; fixed = q.second
                s = s.removeRange(m.range).trim()
                break
            }
            s = s.trim(' ', '.', ',', ':', '-', '*', '#')
            if (!looksLikeItem(s)) continue
            cands += Cand(s, qty, priced, fixed)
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
                if (next != null && next.priced && next.name.split(' ').count { w -> w.any(Char::isLetter) } <= 2) {
                    out += next.copy(name = c.name + " " + next.name, qty = next.qty ?: c.qty, qtyFixed = next.qtyFixed || c.qtyFixed)
                    k += 2
                    continue
                }
                k++
                continue
            }
            out += c
            k++
        }
        return out.map { ReceiptItem(it.name, it.qty ?: 1.0, it.qtyFixed) }
    }

    /**
     * Several photos of one long receipt, top to bottom. Lines repeated where photos overlap are
     * dropped once, then identical lines are added together ("INDOMIE ×3 lines" → 3).
     */
    fun merge(pages: List<List<ReceiptItem>>): List<ReceiptItem> {
        val all = mutableListOf<ReceiptItem>()
        for (page in pages) {
            var overlap = 0
            for (n in minOf(all.size, page.size) downTo 1) {
                val tail = all.subList(all.size - n, all.size)
                if ((0 until n).all { key(tail[it].raw) == key(page[it].raw) && tail[it].qty == page[it].qty }) { overlap = n; break }
            }
            all += page.drop(overlap)
        }
        val byKey = LinkedHashMap<String, ReceiptItem>()
        for (item in all) {
            val k = key(item.raw)
            byKey[k] = byKey[k]?.let { it.copy(qty = it.qty + item.qty, ocrFixed = it.ocrFixed || item.ocrFixed) } ?: item
        }
        return byKey.values.toList()
    }

    /** ReceiptAlias key: case, spacing and OCR look-alikes (l/1/I, 0/O…) don't matter. */
    fun key(raw: String): String = fold(raw.lowercase().replace(Regex("\\s+"), " ").trim()).take(FieldLimits.TEXT)

    private data class Cand(val name: String, val qty: Double?, val priced: Boolean, val qtyFixed: Boolean)

    private val priceToken = Regex("""^-?[£€$]?-?[0-9OoIl]{1,4}[.,][0-9OoIl]{2}$""")
    private fun isPrice(t: String) = priceToken.matches(t) && t.any(Char::isDigit) || (t.startsWith("£") && t.length > 1 && t.drop(1).any(Char::isDigit))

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

    private val date = Regex("""\b\d{1,2}[/.\-]\d{1,2}[/.\-]\d{2,4}\b""")
    private val time = Regex("""\b\d{1,2}:\d{2}\b""")
    private val postcode = Regex("""\b[A-Za-z]{1,2}\d[A-Za-z\d]?\s\d[A-Za-z]{2}\b""")
    private val address = Regex("""^\d+[a-z]?\s+.*\b(street|road|lane|avenue|way|drive|place|parade|square|retail park|high st)\b""", RegexOption.IGNORE_CASE)

    /** Whole words or phrases that mark totals, payment, loyalty, store and screen-button lines. */
    /** Totals: only when the line starts with one, so "FAGE TOTAL 0%" (a yoghurt) stays. */
    private val totalWords = setOf("total", "subtotal", "balance", "due")

    private val ignoreWords = setOf(
        "change", "cash", "card", "cards", "visa", "mastercard", "maestro", "amex",
        "contactless", "debit", "credit", "clubcard", "nectar", "points", "point", "saving", "savings", "saved", "save",
        "discount", "coupon", "voucher", "promotion", "multibuy", "offer", "deal", "vat", "tax", "receipt", "thank", "thanks",
        "welcome", "tel", "telephone", "phone", "www", "http", "https", "auth", "aid", "pan", "merchant", "terminal",
        "transaction", "cashier", "served", "till", "refund", "void", "cancelled", "basket", "pay", "paid", "finish", "help",
        "assistance", "signature", "pin", "verified", "approved", "customer", "retain", "opening", "hours", "manager",
        "survey", "feedback", "returns", "policy", "tender", "rounding", "cashback", "loyalty", "member", "account",
    )
    private val ignorePhrases = listOf(
        "sub total", "item count", "items in", "carrier bag", "bag for life", "your items", "scan your", "next item",
        "vat no", "reg no", "price per", "you saved", "co uk", "st:", "op:", "tid:", "mid:",
    )

    private fun isIgnored(line: String): Boolean {
        val lower = line.lowercase()
        if (ignorePhrases.any { it in lower }) return true
        if (date.containsMatchIn(line) || time.containsMatchIn(line) || postcode.containsMatchIn(line) || address.containsMatchIn(line)) return true
        val digits = line.replace(Regex("""-?[£€$]?\d{1,4}[.,]\d{2}"""), "").count(Char::isDigit) // prices don't count
        if (digits >= 7 && digits > line.count(Char::isLetter)) return true // phone, barcode, card number
        val words = lower.split(Regex("[^\\p{L}0-9&']+")).filter { it.isNotEmpty() }
        if (words.firstOrNull() in totalWords) return true
        return words.any { it in ignoreWords }
    }

    /** Words that only name the shop or the screen, never an item. */
    private val storeWords = setOf(
        "tesco", "sainsburys", "sainsbury", "asda", "morrisons", "aldi", "lidl", "waitrose", "coop", "co", "op", "iceland",
        "m", "s", "&", "marks", "spencer", "express", "extra", "metro", "superstore", "local", "supermarket", "supermarkets",
        "store", "stores", "plc", "ltd", "limited", "uk", "gb", "your", "items", "self", "service", "checkout", "partnership",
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

    /** First word(s) that are the shop's own brand. */
    private val storeBrands: List<Pair<List<String>, String>> = listOf(
        listOf("ts") to "Tesco", listOf("tesco") to "Tesco", listOf("js") to "Sainsbury's", listOf("sainsburys") to "Sainsbury's",
        listOf("sains") to "Sainsbury's", listOf("asda") to "Asda", listOf("morr") to "Morrisons", listOf("morrisons") to "Morrisons",
        listOf("coop") to "Co-op", listOf("co", "op") to "Co-op", listOf("waitrose") to "Waitrose", listOf("wr") to "Waitrose",
        listOf("m", "&", "s") to "M&S", listOf("ms") to "M&S",
    )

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
        ReceiptGuess(name = item.raw.lowercase().capFirst().take(FieldLimits.TEXT).trim(), uncertain = true)

    /** Name, brand, flavour/size and category for one line, plus whether it needs checking. */
    fun guess(item: ReceiptItem): ReceiptGuess {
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

        // Pack size out of the name.
        var text = words.joinToString(" ")
        val allWords = text
        val size = sizeRe.find(text)?.let { m ->
            text = text.removeRange(m.range)
            val (count, amount, unitRaw) = m.destructured
            val unit = when (unitRaw) { "ltr" -> "l"; "pints", "pint" -> "pt"; "pk" -> "pack"; else -> unitRaw }
            (if (count.isNotEmpty()) "$count x " else "") + "$amount $unit"
        } ?: ""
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
        val variant = listOf(flavour, size).filter { it.isNotEmpty() }.joinToString(" · ").take(FieldLimits.TEXT)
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
            uncertain = guessed || unknownShorthand || category == null || name.count(Char::isLetter) < 4,
        )
    }
}
