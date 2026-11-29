package app.mypantry.fridge.domain

/**
 * How one UK chain prints its receipts. Data only: [ReceiptText] reads it. Phrases are lower case
 * and match whole words.
 */
data class ShopQuirks(
    val name: String,
    /** Any of these in the header (above the first priced line) means this shop. */
    val headerWords: List<String>,
    /** First word(s) of an item line that are the shop's own brand ("ts" → Tesco). */
    val ownBrands: List<String> = emptyList(),
    /** Lines with these are the shop's discounts or price promises, never items. */
    val discountPhrases: List<String> = emptyList(),
    /** Lines with these are the shop's other non-item text (loyalty, app, survey). */
    val ignorePhrases: List<String> = emptyList(),
    /** Extra words that, alone at the start of a line, end the item section. */
    val stopWords: List<String> = emptyList(),
)

/** The chains the receipt reader knows. Anything else uses the generic rules plus all of these. */
object ReceiptShops {
    val all: List<ShopQuirks> = listOf(
        ShopQuirks(
            "Lidl", headerWords = listOf("lidl"),
            // Lidl prints an item code after the name ("Snack Peppers 007135 x £1.29 2.58 A"): the generic code rule removes it.
            discountPhrases = listOf("lidl plus", "plus discount", "plus saving", "price cut", "coupon"),
            ignorePhrases = listOf("lidl plus", "lidl co uk", "trns no", "trans no", "sales", "amount"),
        ),
        ShopQuirks(
            "Tesco", headerWords = listOf("tesco"),
            ownBrands = listOf("ts", "tesco"),
            discountPhrases = listOf("clubcard price", "clubcard saving", "clubcard savings", "cc price"),
            ignorePhrases = listOf("clubcard statement", "clubcard points", "tesco com"),
        ),
        ShopQuirks(
            "Sainsbury's", headerWords = listOf("sainsburys", "sainsbury s", "sainsbury"),
            ownBrands = listOf("js", "sainsburys", "sains"),
            discountPhrases = listOf("nectar price", "nectar saving", "nectar savings"),
            ignorePhrases = listOf("nectar points", "nectar card"),
        ),
        ShopQuirks(
            "Aldi", headerWords = listOf("aldi"),
            // Aldi prints the item code before the name ("407931 CRISPS 0.99 A"): the generic code rule removes it.
            discountPhrases = listOf("price match", "specialbuy saving"), // not "reduced": "Reduced fat" is an item
            ignorePhrases = listOf("aldi co uk"),
        ),
        ShopQuirks(
            "Asda", headerWords = listOf("asda"),
            ownBrands = listOf("asda"),
            discountPhrases = listOf("asda price", "rollback", "asda rewards", "cashpot"),
            ignorePhrases = listOf("asda rewards", "asda com"),
        ),
        ShopQuirks(
            "Waitrose", headerWords = listOf("waitrose"),
            ownBrands = listOf("wr", "waitrose"),
            discountPhrases = listOf("mywaitrose", "my waitrose", "pick your own offers"),
            ignorePhrases = listOf("mywaitrose", "my waitrose", "partnership card"),
        ),
        ShopQuirks(
            "M&S", headerWords = listOf("m&s", "m & s", "marks & spencer", "marks and spencer", "marks spencer"),
            ownBrands = listOf("m & s", "ms"),
            discountPhrases = listOf("sparks", "sparks offer"),
            ignorePhrases = listOf("sparks", "marksandspencer com"),
        ),
        ShopQuirks(
            "Morrisons", headerWords = listOf("morrisons"),
            ownBrands = listOf("morr", "morrisons"),
            discountPhrases = listOf("more card", "more points", "more saving", "morrisons more"),
            ignorePhrases = listOf("more card", "more points"),
        ),
        ShopQuirks(
            "Co-op", headerWords = listOf("co op", "coop", "co operative", "cooperative"),
            ownBrands = listOf("coop", "co op"),
            discountPhrases = listOf("member price", "member deal", "membership"),
            ignorePhrases = listOf("membership", "coop co uk"),
        ),
    )

    /** The shop named in [header] lines, or null. */
    fun detect(header: List<String>): ShopQuirks? {
        val text = " " + header.joinToString(" ") { words(it) } + " "
        return all.firstOrNull { s -> s.headerWords.any { " ${words(it)} " in text } }
    }

    /** Lower case, letters, digits and & only, single spaces ("Sainsbury's" → "sainsbury s"). */
    internal fun words(s: String): String =
        s.lowercase().replace("'", " ").replace("&", " & ").split(Regex("[^\\p{L}0-9&]+")).filter { it.isNotEmpty() }.joinToString(" ")
}
