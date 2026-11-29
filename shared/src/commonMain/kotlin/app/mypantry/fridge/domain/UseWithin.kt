package app.mypantry.fridge.domain

/**
 * A rough "usually best within N days" for fresh food bought without a printed date. Only a
 * suggestion: it is shown on the form, pre-filled for new items and always editable, and a date the
 * user enters always wins. It never claims anything is safe; meat, fish and leftovers also say
 * "check the label". Once saved it is a use-by like any other, so the one [eatSoon] rule applies.
 */
data class UseWithin(val days: Int, val checkLabel: Boolean = false)

private class Group(val days: Int, val checkLabel: Boolean, words: String) {
    val phrases: List<String> = words.split(',').map { it.trim() }.filter { it.isNotEmpty() }
}

/** Leftovers and cooked food: 2 days, check the label, whatever the food is ("leftover rice" too). */
private val leftovers = Group(2, checkLabel = true, "leftover, cooked, takeaway")

/** First match wins, so the more specific groups come first (keywords are singular; plurals match too). */
private val groups = listOf(
    Group(2, checkLabel = true,
        "chicken, turkey, duck, beef, pork, lamb, mince, steak, sausage, burger, meatball, bacon, gammon, venison, " +
            "fish, salmon, cod, haddock, hake, pollock, plaice, sea bass, trout, mackerel, sardine, tuna steak, " +
            "prawn, shrimp, scallop, mussel, squid, crab, seafood"),
    Group(3, checkLabel = false, "mushroom"),
    Group(4, checkLabel = false, "lettuce, salad leaf, salad leaves, mixed leaf, mixed leaves, rocket, watercress, little gem, iceberg, romaine, salad"),
    Group(4, checkLabel = false, "spinach, kale, chard, cavolo nero, spring green, greens, pak choi, bok choy, leafy green"),
    Group(3, checkLabel = false,
        "berry, strawberry, raspberry, blueberry, blackberry, cherry, peach, nectarine, plum, apricot, fig, soft fruit"),
    Group(7, checkLabel = false, "broccoli, tenderstem, pepper, cucumber, cabbage, celery"),
    Group(14, checkLabel = false, "carrot, parsnip, swede, turnip, beetroot, celeriac, root veg, root vegetable"),
    Group(4, checkLabel = false, "bread, loaf, baguette, bloomer, sourdough, ciabatta, focaccia, bagel, pitta, crumpet"),
)

/** Words that mean "no suggestion" wherever they appear: frozen, tins, jars and dried food. */
private val preserved = listOf("frozen", "freezer", "ice cream", "tin", "tinned", "can", "canned", "jar", "jarred", "dried", "dry", "powder", "uht")

/**
 * Prepared and mixed foods: no suggestion, whatever vegetable is in the name ("Beetroot hummus",
 * "Carrot cake", "Houmous with roasted red pepper"). They come with a printed date, and an opened
 * dip or a fresh cake keeps far less than the raw vegetable. Leftovers and cooked food still get 2 days.
 */
private val prepared = listOf(
    "hummus", "houmous", "humous", "tzatziki", "salsa", "guacamole", "pesto", "dip", "spread", "sauce", "dressing",
    "mayonnaise", "mayo", "chutney", "relish", "pickle", "jam", "soup", "stew", "curry", "casserole", "risotto", "lasagne",
    "cake", "cheesecake", "muffin", "pie", "quiche", "tart", "pasty", "sausage roll", "pizza", "sandwich", "wrap", "sushi",
    "ready meal", "meal", "pot", "coleslaw", "slaw", "juice", "smoothie", "falafel",
)

/** Not fresh produce, though a word in them is: spices and drinks named after a vegetable. */
private val notProduce = listOf("black pepper", "white pepper", "ground pepper", "peppercorn", "dr pepper")

/** Food that keeps (no suggestion unless it is leftovers): potatoes, onions, apples, eggs, dry goods. */
private val keeps = listOf("potato", "onion", "shallot", "garlic", "apple", "egg", "pasta", "rice", "noodle", "flour", "sugar", "cereal", "oat", "lentil")

private fun Group.matches(tokens: List<String>) = phrases.any { FoodWords.contains(tokens, it) }

/** Categories where nothing is suggested (frozen, or kept in the cupboard: tins, dry goods, snacks, drinks). */
private val neverCategories = setOf(CategoryNames.FROZEN, CategoryNames.CUPBOARD, CategoryNames.SAUCES, CategoryNames.SNACKS, CategoryNames.DRINKS)

/**
 * The suggestion for an item, or null: frozen items, prepared foods and the never-list get none. [category] is the
 * category's name (null if unknown). Meat & fish not matched by a word still gets 2 days, check the label.
 */
fun useWithin(category: String?, name: String, variant: String = ""): UseWithin? {
    if (category in neverCategories) return null
    val tokens = FoodWords.tokens("$name $variant")
    if (tokens.isEmpty()) return null
    if (preserved.any { FoodWords.contains(tokens, it) }) return null
    if (notProduce.any { FoodWords.contains(tokens, it) }) return null
    if (leftovers.matches(tokens)) return UseWithin(leftovers.days, leftovers.checkLabel)
    if (prepared.any { FoodWords.contains(tokens, it) }) return null
    if (keeps.any { FoodWords.contains(tokens, it) }) return null
    groups.firstOrNull { it.matches(tokens) }?.let { return UseWithin(it.days, it.checkLabel) }
    return if (category == CategoryNames.MEAT_FISH) UseWithin(2, checkLabel = true) else null
}

/** Days only (the table as a plain function). */
fun useWithinDays(category: String?, name: String, variant: String = ""): Int? = useWithin(category, name, variant)?.days

/** "Usually best within 3 days", plus "· check the label" for meat, fish and leftovers. Never says "safe". */
fun UseWithin.text(): String = "Usually best within $days ${if (days == 1) "day" else "days"}" + if (checkLabel) " · check the label" else ""
