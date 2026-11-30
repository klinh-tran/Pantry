package app.mypantry.fridge.domain

/** Fields suggested from the words on a pack. Empty strings mean "no suggestion". */
data class PhotoSuggestion(
    val name: String = "",
    val brand: String = "",
    val variant: String = "",
    /** From the existing keyword suggestion (name first, then the whole label). */
    val categoryName: String? = null,
)

/**
 * Common UK and Asian grocery brands, as shown to the user. Matched as whole words (accents,
 * apostrophes and case ignored). Words that are also everyday English ("Innocent", "Monster")
 * are left out so a label's description can't be mistaken for a brand.
 */
val KnownBrands: List<String> = listOf(
    // UK supermarkets
    "Tesco", "Sainsbury's", "Asda", "Morrisons", "Aldi", "Lidl", "Waitrose", "M&S", "Marks & Spencer", "Co-op", "Iceland", "Ocado",
    // Cupboard, sauces, tins
    "Heinz", "Branston", "Hellmann's", "Colman's", "Bisto", "Oxo", "Knorr", "Schwartz", "Dolmio", "Ben's Original", "Uncle Ben's",
    "Tilda", "Patak's", "Sharwood's", "Old El Paso", "Napolina", "Barilla", "Loyd Grossman", "Baxters", "Batchelors", "Pot Noodle",
    "John West", "Princes", "Bonne Maman", "Marmite", "Bovril", "Hartley's", "Sarson's", "Lea & Perrins", "Nando's", "Encona",
    // Snacks, sweets, biscuits
    "Walkers", "Pringles", "Doritos", "Kettle", "Tyrrells", "McCoy's", "Hula Hoops", "Quavers", "Cadbury", "Galaxy", "Nestle",
    "KitKat", "Haribo", "Lindt", "Maltesers", "McVitie's", "Jacob's", "Fox's", "Oreo", "Ritz", "Nature Valley", "Graze",
    // Breakfast and bakery
    "Kellogg's", "Weetabix", "Quaker", "Alpen", "Jordans", "Dorset Cereals", "Warburtons", "Hovis", "Kingsmill", "Allinson's",
    // Dairy and chilled
    "Lurpak", "Flora", "Anchor", "Cathedral City", "Pilgrims Choice", "Philadelphia", "Muller", "Yeo Valley", "Activia", "Danone",
    "Alpro", "Oatly", "Arla", "Cravendale", "Onken", "Fage", "Quorn", "Richmond", "Mattessons", "Ginsters", "Wall's", "Rachel's",
    // Frozen
    "Birds Eye", "Young's", "McCain", "Aunt Bessie's", "Ben & Jerry's", "Magnum", "Carte d'Or", "Goodfella's", "Chicago Town",
    // Drinks
    "Coca-Cola", "Pepsi", "Fanta", "Sprite", "Tropicana", "Ribena", "Robinsons", "Vimto", "Lucozade", "Red Bull", "Irn-Bru",
    "PG Tips", "Yorkshire Tea", "Tetley", "Twinings", "Clipper", "Nescafe", "Kenco", "Lavazza", "Starbucks", "Volvic", "Evian",
    // East and South-East Asian
    "Samyang", "Nongshim", "Ottogi", "Paldo", "Bibigo", "Pulmuone", "Sempio", "Nissin", "Indomie", "Mama", "Maggi", "Koka",
    "Wai Wai", "Vifon", "Acecook", "Lee Kum Kee", "Kikkoman", "Amoy", "Blue Dragon", "Pearl River Bridge", "Mae Ploy",
    "Lao Gan Ma", "Yeo's", "Itsu", "Yutaka", "Kewpie", "Mitsukan", "Healthy Boy", "Aroy-D", "Chaokoh", "Thai Kitchen",
    "Cock Brand", "Tiger Tiger", "Wing Yip", "Lucky Me", "Ajinomoto", "Glico", "Pocky", "Calbee", "Lotte", "Orion",
)

/** What kind of product it is; the first one on the label becomes the end of the name. */
internal val productTypes = listOf(
    "pasta", "noodles", "noodle", "ramen", "ramyun", "udon", "soba", "rice", "soup", "curry", "sauce", "paste", "ketchup",
    "mayonnaise", "mayo", "dressing", "gravy", "stock", "crisps", "chips", "biscuits", "cookies", "crackers", "cereal",
    "granola", "porridge", "oats", "bread", "wraps", "bagels", "yoghurt", "yogurt", "milk", "cheese", "butter", "spread",
    "juice", "squash", "tea", "coffee", "chocolate", "sweets", "beans", "dumplings", "gyoza", "kimchi", "tofu", "pizza",
    "lasagne", "pie", "sausages", "nuggets", "fillets", "ice cream", "dessert", "jam", "honey", "cola", "water", "drink",
)

/** Taste words: part of a flavour, never the product-line name. */
internal val tasteWords = setOf(
    "creamy", "spicy", "hot", "extra", "mild", "medium", "sweet", "sour", "salty", "smoky", "smoked", "cheesy", "original",
    "classic", "rich", "light", "lightly", "salted", "roast", "roasted", "chilli", "chili", "garlic", "fiery", "double",
    "triple", "black", "red", "green", "honey", "sesame", "soy", "sweet", "tangy", "zesty", "super", "nuclear", "carbo",
)

internal val flavourWords = setOf("flavour", "flavor", "flavoured", "flavored")

/** Words that never belong in a suggested name or flavour. */
internal val filler = setOf("with", "and", "&", "in", "of", "the", "a", "new", "halal", "vegan", "vegetarian", "instant", "cup", "bowl", "pack")

internal val packSize = Regex(
    """(?:(\d{1,2})\s?[x×]\s?)?(\d{1,4}(?:[.,]\d{1,3})?)\s?(kg|g|ml|cl|l|litres?|liters?)(?![a-z])""",
    RegexOption.IGNORE_CASE,
)

/** Lower case, accents off, apostrophes dropped, other punctuation as spaces ("&" kept as a word). */
internal fun normalise(s: String): String = buildString {
    for (ch in s.lowercase()) {
        append(
            when (ch) {
                'é', 'è', 'ê', 'ë' -> 'e'; 'ü', 'ú', 'ù' -> 'u'; 'ö', 'ó', 'ò' -> 'o'; 'á', 'à', 'â', 'ä' -> 'a'; 'í', 'ï' -> 'i'
                '\'', '’', '`' -> ""
                '&' -> " & "
                else -> if (ch.isLetterOrDigit()) ch else ' '
            },
        )
    }
}

internal fun words(s: String): List<String> = normalise(s).split(' ').filter { it.isNotEmpty() }

internal fun indexOfPhrase(tokens: List<String>, phrase: List<String>, from: Int = 0): Int {
    if (phrase.isEmpty()) return -1
    for (i in from..tokens.size - phrase.size) if (phrase.indices.all { tokens[i + it] == phrase[it] }) return i
    return -1
}

internal fun String.capFirst() = replaceFirstChar { it.uppercase() }

/**
 * Suggests name, brand and flavour from the text read off a pack (any case, any line breaks).
 * Returns null when nothing useful was found, so the empty form opens. Only ever a suggestion:
 * the user edits and confirms everything.
 *
 * "samyang tangle creamy bulgogi flavour pasta … 105 g" gives brand Samyang, name "Tangle pasta",
 * flavour "Creamy bulgogi" (sizes are left out). Used when the reader gives no positions; with
 * positions, [PackText.suggest] reads the pack by layout.
 */
fun suggestFromPhotoText(raw: String): PhotoSuggestion? {
    // Awards, claims, origin, addresses, storage and nutrition lines never give a name or flavour.
    val text = raw.lines().mapNotNull(PackText::usableLine).joinToString(" \n ")
    val tokens = words(text)
    if (tokens.isEmpty()) return null

    // Brand: the earliest known brand on the label (the longest one if two start together).
    var brandAt = -1
    var brandLen = 0
    var brand = ""
    for (b in KnownBrands) {
        val bt = words(b)
        val at = indexOfPhrase(tokens, bt)
        if (at >= 0 && (brandAt < 0 || at < brandAt || (at == brandAt && bt.size > brandLen))) {
            brandAt = at; brandLen = bt.size; brand = b
        }
    }
    val skip = if (brandAt >= 0) brandAt until brandAt + brandLen else IntRange.EMPTY

    // Flavour: the words just before the first "flavour", after the brand.
    val flavourAt = tokens.indexOfFirst { it in flavourWords }
    var before = if (flavourAt > 0) {
        (0 until flavourAt).filter { it !in skip && (brandAt < 0 || it > brandAt) }.map { tokens[it] }
    } else emptyList()
    before = before.filter { it !in filler && it !in flavourWords && types(it).not() && it.any(Char::isLetter) }

    // A first word that isn't a taste or a food is the product line ("Tangle").
    var line = ""
    if (before.size >= 2 && before.first() !in tasteWords && suggestCategory(before.first()) == null) {
        line = before.first()
        before = before.drop(1)
    }
    val flavour = before.takeLast(4).joinToString(" ")

    // Product type: the first type word on the label (outside the brand), e.g. "pasta".
    var type = ""
    var typeAt = Int.MAX_VALUE
    for (t in productTypes) {
        val tt = t.split(' ')
        var at = indexOfPhrase(tokens, tt)
        while (at >= 0 && at in skip) at = indexOfPhrase(tokens, tt, at + 1)
        if (at in 0 until typeAt) { typeAt = at; type = t }
    }

    // No "flavour" word: a product-line word right after the brand, if it isn't the type itself.
    if (line.isEmpty() && brandAt >= 0) {
        val next = tokens.getOrNull(brandAt + brandLen)
        if (next != null && next.any(Char::isLetter) && next !in filler && next !in tasteWords && next !in flavourWords &&
            !types(next) && suggestCategory(next) == null && brandAt + brandLen < typeAt
        ) line = next
    }

    val name = listOf(line, type).filter { it.isNotEmpty() }.joinToString(" ").capFirst()
    // Sizes and weights ("250 g") never go into the flavour: there's no size field, so they're left out.
    val variant = flavour.capFirst()

    if (name.isEmpty() && brand.isEmpty() && variant.isEmpty()) return null
    return PhotoSuggestion(
        name = name.take(FieldLimits.TEXT),
        brand = brand.take(FieldLimits.TEXT),
        variant = variant.take(FieldLimits.TEXT),
        categoryName = suggestCategory(name).takeIf { name.isNotEmpty() } ?: suggestCategory(text),
    )
}

private fun types(word: String) = word in productTypes
