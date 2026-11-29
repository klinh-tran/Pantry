package app.mypantry.fridge.domain

/**
 * Where an item lives in the kitchen room (ROOM_SPEC.md). Stored as [stored] in
 * StockItem.location and Product.home; anything else is rejected.
 */
enum class Zone(val stored: String, val title: String) {
    Cupboard("cupboard", "Cupboard"),
    Fridge("fridge", "Fridge"),
    Freezer("freezer", "Freezer"),
    Counter("counter", "Counter"),
    UnderCounter("under-counter", "Under-counter cupboard"),
    Bag("bag", "Shopping bag");

    companion object {
        /** The zone for a stored value, or null (missing, or anything unknown: hostile backups too). */
        fun fromStored(value: String?): Zone? = entries.firstOrNull { it.stored == value }

        /** Where new items land until they are put away. */
        val NEW_ITEMS = Bag
    }
}

/** Highest shelf order kept; anything outside 0..MAX is clamped (backups may hold anything). */
const val MAX_SHELF_ORDER = 10_000L

fun clampShelfOrder(order: Long): Long = order.coerceIn(0, MAX_SHELF_ORDER)

private fun phrases(vararg words: String) = words.map(FoodWords::tokens)

// (a) Storage words that decide on their own.
private val freezerWords = phrases("frozen", "ice cream", "ice lolly", "ice lollies")
// (b) Packaging that keeps food in the cupboard, before any produce word: "tinned tomatoes".
private val packedWords = phrases("tin", "tinned", "can", "canned", "jar", "jarred", "dried")
// (c) Food words.
private val underCounterWords = phrases("onion", "potato", "garlic", "shallot", "sweet potato")
private val counterWords = phrases("bread", "loaf", "bagel", "croissant", "banana", "apple", "pear", "avocado", "tomato")
private val cupboardWords = phrases("pasta", "spaghetti", "noodle", "rice", "cereal", "flour", "lentil", "oats")
// Drinks that need the fridge.
private val chilledDrinkWords = phrases("fresh", "smoothie", "chilled")
private val chilledSauceWords = phrases("fresh", "chilled")

private fun List<String>.hasAny(phrases: List<List<String>>): Boolean {
    val forms = map(FoodWords::forms)
    return phrases.any { FoodWords.endOfForms(forms, it) >= 0 }
}

/** The name ends with one of [phrases] (its head noun): "red onions" yes, "apple juice" and "garlic bread" no for apple/garlic. */
private fun List<String>.endsWithAny(phrases: List<List<String>>): Boolean {
    val forms = map(FoodWords::forms)
    return phrases.any { FoodWords.endOfForms(forms, it) == lastIndex }
}

/**
 * The usual place for an item, from its name and category (seed category names). Pure and
 * deterministic. Order: (a) frozen / ice cream / ice lolly → freezer; (b) tin, tinned, can,
 * canned, jar, dried → cupboard; (c) food words, only as the last word (the head noun, so
 * "apple juice" and "potato salad" fall through): under-counter (onions, potatoes…), counter
 * (bread, bananas, apples…), cupboard (pasta, rice…), and only when the category is Fruit & veg,
 * Bakery, Other or unknown: any other explicit category ("Chopped tomatoes" in Cupboard) decides
 * the zone itself; (d) the category (an unknown category or
 * "Other" uses the category the name suggests); (e) cupboard. Drinks go to the cupboard unless
 * the name says fresh, smoothie or chilled; sauces too unless it says fresh or chilled ("Fresh pesto").
 *
 * (a) and (b) also read [variant]; the rest only the name.
 *
 * Only a suggestion: a place the user chose (StockItem.location, Product.home) always wins.
 */
fun suggestedHome(categoryName: String?, name: String, variant: String = ""): Zone {
    val words = FoodWords.tokens(name)
    // Storage and packaging may be written in the flavour/size too: "Chopped tomatoes" · "Tinned 400g".
    val allWords = words + FoodWords.tokens(variant)
    if (allWords.hasAny(freezerWords)) return Zone.Freezer
    if (allWords.hasAny(packedWords)) return Zone.Cupboard
    val explicit = categoryName?.trim()?.takeIf { it in categoryHomes }
    if (explicit == null || explicit in foodWordCategories) {
        if (words.endsWithAny(underCounterWords)) return Zone.UnderCounter
        if (words.endsWithAny(counterWords)) return Zone.Counter
        if (words.endsWithAny(cupboardWords)) return Zone.Cupboard
    }
    val category = explicit?.takeIf { it != CategoryNames.OTHER } ?: suggestCategory(name)
    if (category == CategoryNames.DRINKS) {
        return if (words.hasAny(chilledDrinkWords)) Zone.Fridge else Zone.Cupboard
    }
    if (category == CategoryNames.SAUCES) {
        return if (words.hasAny(chilledSauceWords)) Zone.Fridge else Zone.Cupboard
    }
    return categoryHomes[category] ?: Zone.Cupboard
}

/** Categories too broad to place by themselves, so (c)'s food words decide (unknown categories too). */
private val foodWordCategories = setOf(CategoryNames.FRUIT_VEG, CategoryNames.BAKERY, CategoryNames.OTHER)

/** (d): the usual place for each seed category. */
private val categoryHomes: Map<String, Zone> = mapOf(
    CategoryNames.FRUIT_VEG to Zone.Fridge,
    CategoryNames.MEAT_FISH to Zone.Fridge,
    CategoryNames.DAIRY to Zone.Fridge,
    CategoryNames.READY to Zone.Fridge,
    CategoryNames.FROZEN to Zone.Freezer,
    CategoryNames.BAKERY to Zone.Counter,
    CategoryNames.CUPBOARD to Zone.Cupboard,
    CategoryNames.SNACKS to Zone.Cupboard,
    CategoryNames.SAUCES to Zone.Cupboard,
    CategoryNames.DRINKS to Zone.Cupboard,
    CategoryNames.OTHER to Zone.Cupboard,
)

/** Where "Put away" sends an item: the product's remembered home (the user's choice), else the suggestion. */
fun homeFor(productHome: String?, categoryName: String?, name: String, variant: String = ""): Zone =
    Zone.fromStored(productHome)?.takeIf { it != Zone.Bag } ?: suggestedHome(categoryName, name, variant)
