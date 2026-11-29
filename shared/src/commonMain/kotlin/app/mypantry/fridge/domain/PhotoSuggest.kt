package app.mypantry.fridge.domain

/**
 * Receipt photo suggestions: a pack photo from Open Food Facts for a receipt line that has none.
 * Pure rules (no network): what to search for, and whether a result is the same product.
 *
 * Strict on purpose: nothing rather than the wrong pack. A line is only searched when it names a
 * brand, and a result is only offered when its brand is that brand and its name has exactly the
 * line's words (plurals aside), give or take neutral words such as "original" or "bottle". So
 * "Pepsi Max" never gets Pepsi Max Cherry, Coca-Cola never gets Diet Coke, Dairy Milk never gets
 * Dairy Milk Caramel, and semi-skimmed milk never gets skimmed. Two different products that both
 * fit is ambiguous: nothing is offered.
 */
object PhotoSuggest {
    /** Words sent to Open Food Facts, at most. */
    const val MAX_WORDS = 6

    /** Lines looked up per receipt, at most. */
    const val MAX_PER_RECEIPT = 30

    /** Pack sizes, counts and units: never sent, never matched on. */
    private val unitWords = setOf(
        "g", "kg", "gr", "grams", "ml", "cl", "l", "ltr", "litre", "litres", "liter", "liters", "pt", "pint", "pints",
        "pk", "pack", "packs", "x", "oz", "fl",
    )

    /** Receipt promotion words: never sent. */
    private val promoWords = setOf("offer", "multibuy", "deal", "promo", "clubcard", "price", "bogof", "was", "now", "nectar")

    /** Words that don't make it a different product (ignored on both sides). */
    private val neutralWords = setOf(
        "the", "and", "with", "of", "in", "a", "original", "classic", "regular", "taste", "standard", "bar", "bars", "drink",
        "drinks", "soft", "bottle", "bottles", "can", "cans", "pack", "multipack", "sharing", "block", "carbonated", "fizzy",
        "british", "english", "scottish", "welsh", "fresh",
    )

    private val apostrophes = Regex("['’`]")

    /** Lower-case words, accents folded, apostrophes dropped ("Sainsbury's" → "sainsburys"). */
    fun words(text: String): List<String> = FoodWords.tokens(text.replace(apostrophes, ""))

    private fun keyWords(text: String): List<String> = words(text).filter { it.length > 1 && it !in unitWords && it !in promoWords }

    private val brandWords: List<Pair<List<String>, String>> by lazy {
        KnownBrands.map { words(it) to it }.filter { it.first.isNotEmpty() }.sortedByDescending { it.first.size }
    }

    /**
     * The line's brand: the one typed, else a known brand named in it ("COCA COLA 2L" → Coca-Cola).
     * Two different brands named ("Cadbury Oreo") is ambiguous: null.
     */
    fun brandOf(name: String, brand: String, variant: String = ""): List<String>? {
        words(brand).takeIf { it.isNotEmpty() }?.let { return it }
        val all = words("$name $variant")
        val found = brandWords.map { it.first }.filter { FoodWords.endOf(all, it) >= 0 }
        // A brand inside a longer one ("Kettle" in a hypothetical "Kettle Chips Co") is the same brand.
        val distinct = found.filter { b -> found.none { o -> o != b && o.size > b.size && FoodWords.endOf(o, b) >= 0 } }
        return distinct.singleOrNull()
    }

    /** A pack size in millilitres or grams (1 l = 1000), or null. */
    fun sizeOf(text: String): Double? {
        val m = sizeRe.find(text.lowercase()) ?: return null
        val count = m.groupValues[1].toDoubleOrNull() ?: 1.0
        val n = m.groupValues[2].replace(',', '.').toDoubleOrNull() ?: return null
        val factor = when (m.groupValues[3]) { "kg", "l", "ltr", "litre", "litres" -> 1000.0; "cl" -> 10.0; else -> 1.0 }
        return n * factor * count
    }

    private val sizeRe = Regex("""(?:(\d{1,2})\s?[x×]\s?)?(\d{1,4}(?:[.,]\d{1,3})?)\s?(kg|g|ml|cl|ltr|litres|litre|l)(?![\p{L}])""")

    /** The line's own words: name and flavour, without its brand, sizes, promotions or neutral words. */
    private fun productWords(text: String, brand: List<String>): List<String> =
        keyWords(text).filter { w -> isBrandWord(w, brand).not() && w !in neutralWords }.distinct()

    private fun isBrandWord(w: String, brand: List<String>): Boolean {
        val f = FoodWords.forms(w)
        return brand.any { b -> FoodWords.forms(b).any { it in f } }
    }

    /**
     * What to search for this line, or null: no brand (generic lines like "MILK" or "BANANAS" get
     * no suggestion, any pack would be a guess). Only these cleaned words ever leave the phone.
     */
    fun queryFor(name: String, brand: String, variant: String, receiptRaw: String? = null): PhotoQuery? {
        if (name.isBlank()) return null
        val b = brandOf(name, brand, variant) ?: return null
        val own = productWords("$name $variant", b)
        val sent = (b + own).distinct().take(MAX_WORDS)
        if (sent.isEmpty()) return null
        val size = sizeOf("$variant $name") ?: receiptRaw?.let(::sizeOf)
        return PhotoQuery(sent.joinToString(" "), sent, b, own, size)
    }

    private fun sameWords(a: List<String>, b: List<String>): Boolean {
        fun covered(x: List<String>, y: List<String>) = x.all { w -> val f = FoodWords.forms(w); y.any { o -> FoodWords.forms(o).any { it in f } } }
        return covered(a, b) && covered(b, a)
    }

    /** The candidate is this line's product (brand and words), whatever the pack size. */
    fun sameProduct(q: PhotoQuery, c: OffCandidate): Boolean {
        val brands = c.brands.split(',').map(::words).filter { it.isNotEmpty() }
        if (brands.none { it == q.brand }) return false
        val name = productWords(c.name, q.brand)
        return sameWords(q.own, name)
    }

    /**
     * The photo to offer for [q] from the search results, or null. The same product with an Open
     * Food Facts image, the pack size closest to the line's when both are known (a size more than
     * twice or under half the line's is a different pack, like a can for a 2 L bottle). Different
     * products fitting at once can't happen with exact words, but if the results disagree on what
     * the product is called (beyond plurals), it counts as ambiguous: null.
     */
    fun pick(q: PhotoQuery, candidates: List<OffCandidate>): PackPhoto? {
        val same = candidates.filter { it.imageUrl != null && ImageLinks.isAllowed(it.imageUrl) && sameProduct(q, it) }
        if (same.isEmpty()) return null
        val sized = if (q.size == null) same else same.filter { c ->
            val s = sizeOf(c.quantity) ?: return@filter true
            s <= q.size * 2 && s >= q.size / 2
        }
        if (sized.isEmpty()) return null
        val names = sized.map { productWords(it.name, q.brand).flatMap { w -> listOf(FoodWords.forms(w).minBy { f -> f.length }) }.toSet() }.toSet()
        if (names.size > 1) return null
        val best = q.size?.let { want -> sized.minByOrNull { c -> sizeOf(c.quantity)?.let { kotlin.math.abs(it - want) } ?: Double.MAX_VALUE } } ?: sized.first()
        val label = listOf(best.name, best.quantity).filter { it.isNotBlank() }.joinToString(", ")
        return PackPhoto(best.imageUrl!!, label)
    }
}

/**
 * One search: [key] is the request's identity (the sent words), [words] what is sent (its [brand]
 * first, then [own], the words a matching product's name must have besides the brand), [size] its
 * pack size (ml or g) if known.
 */
data class PhotoQuery(val key: String, val words: List<String>, val brand: List<String>, val own: List<String>, val size: Double?)

/** One search result from Open Food Facts, already cleaned. */
data class OffCandidate(val name: String, val brands: String, val quantity: String, val imageUrl: String?)

/** A photo to offer: an Open Food Facts image link and what it shows ("Pepsi Max, 2 l"). */
data class PackPhoto(val imageUrl: String, val label: String)

/** Setting: receipt photo suggestions on (default) or off. */
object PhotoSuggestSetting {
    const val KEY = "photoSuggestions"
    fun fromStored(value: String?): Boolean = value != "off"
    fun toStored(on: Boolean) = if (on) "on" else "off"
}
