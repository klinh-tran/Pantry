package app.mypantry.fridge.domain

/**
 * Tiny offline word matcher for food names. Whole words only (so "pea" never matches "peach"),
 * with simple English plurals (tomatoes, berries, cookies, chillies, peaches).
 */
object FoodWords {
    /** Accented Latin letters (French, Spanish, German, Vietnamese…) folded to plain a–z. */
    private val accents: Map<Char, Char> = buildMap {
        mapOf(
            'a' to "àáâãäåảạăằắẳẵặầấẩẫậ", 'e' to "èéêëẻẽẹềếểễệ", 'i' to "ìíîïỉĩị", 'o' to "òóôõöøỏọồốổỗộơờớởỡợ",
            'u' to "ùúûüủũụưừứửữự", 'y' to "ỳýÿỷỹỵ", 'c' to "ç", 'n' to "ñ", 'd' to "đ",
        ).forEach { (plain, marked) -> marked.forEach { put(it, plain) } }
    }
    private val nonLetters = Regex("[^\\p{L}]+")

    /**
     * Lower-case words, accents removed, split on anything that isn't a letter. Letters of any
     * script are kept, so Korean, Chinese or Thai names are words too ("신라면" matches "신라면").
     */
    fun tokens(text: String): List<String> =
        text.lowercase().map { accents[it] ?: it }.joinToString("")
            .split(nonLetters).filter { it.isNotEmpty() }

    /** Forms a typed word may have as a keyword: itself and its likely singulars. */
    fun forms(word: String): Set<String> {
        val out = mutableSetOf(word)
        if (word.length > 3 && word.endsWith("s") && !word.endsWith("ss") && !word.endsWith("us")) {
            out += word.dropLast(1)                                   // eggs, cookies → cookie
            if (word.endsWith("es")) out += word.dropLast(2)          // tomatoes, peaches, chillies → chilli
            if (word.endsWith("ies")) out += word.dropLast(3) + "y"   // berries
        }
        return out
    }

    /** Index of the last word of [phrase] if it occurs as consecutive whole words in [tokens], else -1 (rightmost match). */
    fun endOf(tokens: List<String>, phrase: List<String>): Int = endOfForms(tokens.map(::forms), phrase)

    /** [endOf] with each token's [forms] worked out once by the caller (for matching many phrases). */
    fun endOfForms(tokenForms: List<Set<String>>, phrase: List<String>): Int {
        if (phrase.isEmpty() || phrase.size > tokenForms.size) return -1
        for (start in tokenForms.size - phrase.size downTo 0) {
            if (phrase.indices.all { phrase[it] in tokenForms[start + it] }) return start + phrase.size - 1
        }
        return -1
    }

    fun contains(tokens: List<String>, phrase: String): Boolean = endOf(tokens, tokens(phrase)) >= 0
}

/** Seed category names (see SeedCategories); the UI maps them to ids. */
object CategoryNames {
    const val FRUIT_VEG = "Fruit & veg"
    const val MEAT_FISH = "Meat & fish"
    const val DAIRY = "Dairy & eggs"
    const val BAKERY = "Bakery"
    const val READY = "Fridge ready meals & salad"
    const val FROZEN = "Frozen"
    const val CUPBOARD = "Cupboard"
    const val SAUCES = "Sauces"
    const val SNACKS = "Snacks"
    const val DRINKS = "Drinks"
    const val OTHER = "Other"
}

private val keywordTable: Map<String, String> = buildMap {
    fun add(category: String, words: String) = words.split(',').map { it.trim() }.filter { it.isNotEmpty() }.forEach { put(it, category) }
    with(CategoryNames) {
        add(FRUIT_VEG, "apple, banana, orange, pear, peach, nectarine, plum, apricot, grape, strawberry, raspberry, blueberry, blackberry, berry, " +
            "cherry, lemon, lime, mango, pineapple, melon, watermelon, kiwi, satsuma, clementine, tangerine, rhubarb, fig, avocado, " +
            "tomato, potato, sweet potato, onion, red onion, spring onion, shallot, garlic, carrot, broccoli, tenderstem, cauliflower, cabbage, " +
            "lettuce, iceberg, spinach, kale, cucumber, pepper, courgette, aubergine, mushroom, leek, celery, parsnip, swede, turnip, " +
            "beetroot, radish, pea, sugar snap, mangetout, sweetcorn, corn on the cob, green bean, runner bean, broad bean, asparagus, " +
            "brussels sprout, sprout, beansprout, pak choi, bok choy, butternut squash, pumpkin, ginger, chilli, chilly, herb, coriander, " +
            "parsley, basil, mint, dill, chives, rocket, watercress, cress, mustard cress, salad leaves, fruit, veg, vegetable")
        add(MEAT_FISH, "chicken, chicken breast, chicken thigh, drumstick, beef, pork, lamb, mince, minced beef, steak, bacon, ham, gammon, " +
            "sausage, chipolata, turkey, duck, venison, chorizo, salami, pepperoni, prosciutto, burger, meatball, liver, salmon, cod, " +
            "haddock, prawn, mackerel, trout, sea bass, kipper, fish, fillet, smoked salmon")
        add(DAIRY, "milk, semi skimmed, skimmed, cheese, cheddar, mozzarella, brie, camembert, feta, halloumi, parmesan, stilton, " +
            "cream cheese, cottage cheese, butter, cream, double cream, single cream, soured cream, sour cream, creme fraiche, yoghurt, " +
            "yogurt, egg, margarine, quark, skyr, kefir, fromage frais, custard")
        add(BAKERY, "bread, loaf, loaves, roll, bagel, crumpet, muffin, croissant, baguette, pitta, wrap, tortilla, naan, scone, brioche, " +
            "teacake, cake, doughnut, donut, bun, hot cross bun, sourdough, ciabatta, focaccia, pancake, waffle, pain au chocolat, crumpets")
        add(READY, "salad, coleslaw, hummus, houmous, sandwich, ready meal, quiche, pork pie, scotch egg, sushi, dip, guacamole, tzatziki, " +
            "fresh soup, pasta salad, lasagne, curry, meal deal, pie")
        add(FROZEN, "frozen, ice cream, ice lolly, lolly, sorbet, gelato, fish finger, chicken nugget, nugget, oven chip, chip, potato waffle, " +
            "pizza, frozen peas, ice")
        add(CUPBOARD, "rice, pasta, spaghetti, penne, fusilli, macaroni, tagliatelle, lasagne sheet, noodle, instant noodle, flour, sugar, salt, " +
            "oil, olive oil, vinegar, cereal, cornflakes, porridge, oat, granola, muesli, bean, baked bean, kidney bean, lentil, chickpea, " +
            "tin, tinned, canned, tuna, sardine, soup, stock, stock cube, chicken stock, hat nem, bot canh, bot nem, jam, marmalade, honey, peanut butter, spread, coconut milk, chopped tomato, tomato puree, passata, " +
            "couscous, quinoa, baking powder, yeast, stuffing, curry paste, spice, paprika, cumin, cinnamon, custard powder")
        add(SAUCES, "sauce, ketchup, mayonnaise, mayo, mustard, gravy, gravy granules, brown sauce, soy sauce, pasta sauce, curry sauce, " +
            "hot sauce, chilli sauce, sweet chilli sauce, sriracha, bbq sauce, barbecue sauce, dressing, salad dressing, salad cream, pesto, " +
            "mint sauce, tartare sauce, worcestershire sauce, hoisin, aioli, relish, condiment, " +
            // Vietnamese sauces, typed with or without accents (bottles that don't scan get typed in).
            "fish sauce, oyster sauce, nuoc mam, tuong ot, tuong den, tuong ca, dau hao, nuoc tuong, xi dau, mam tom, mam tep, " +
            "mam ruoc, sa te, shrimp paste, maggi seasoning, seasoning sauce")
        add(SNACKS, "crisp, chocolate, milk chocolate, dark chocolate, biscuit, cookie, sweet, popcorn, pretzel, nut, peanut, cashew, almond, " +
            "cracker, cereal bar, snack bar, snack, flapjack, rice cake, jelly baby, mint chocolate")
        add(DRINKS, "water, sparkling water, juice, orange juice, apple juice, squash, cola, lemonade, coffee, tea, tea bag, beer, lager, " +
            "wine, cider, prosecco, gin, vodka, whisky, smoothie, energy drink, drink, milkshake, kombucha, tonic, fizzy")
    }
}

/** Keyword (as words) → category name, longest first so ties prefer phrases. */
private val keywords: List<Pair<List<String>, String>> =
    keywordTable.map { (k, v) -> FoodWords.tokens(k) to v }.sortedByDescending { it.first.size }

private val frozenWords = setOf("frozen")

/** Words that start what a food is packed in or served with. */
private val packedInWords = setOf("in", "with")

/** Kitchen things named after a food: no category ("Sauce pan", "Gravy boat"). */
private val kitchenware = listOf("sauce pan", "saucepan", "sauce boat", "gravy boat")
private val tinWords = setOf("tinned", "canned", "tin")

/** Keywords without storage words, to ask "what food is this?" ("Frozen peas" → peas, "Tinned tomatoes" → tomatoes). */
private val plainKeywords = keywords.filter { (phrase, _) -> phrase.none { it in frozenWords || it in tinWords } }

/**
 * Suggests a seed category name for an item name, or null if nothing matches. Offline and
 * deterministic: "frozen" → Frozen and "tinned/canned" → Cupboard win; otherwise the match
 * ending last (the head noun: "strawberry yoghurt" → Dairy) wins, and among those the longest
 * phrase ("ice cream" → Frozen, not Dairy). A suggestion only; the user always confirms.
 */
fun suggestCategory(name: String, useModifiers: Boolean = true): String? {
    val tokens = FoodWords.tokens(name)
    if (tokens.isEmpty()) return null
    if (useModifiers && tokens.any { it in frozenWords }) return CategoryNames.FROZEN
    if (useModifiers && tokens.any { it in tinWords }) return CategoryNames.CUPBOARD
    if (kitchenware.any { FoodWords.contains(tokens, it) }) return null
    val table = if (useModifiers) keywords else plainKeywords
    // "Baked beans in tomato sauce", "Cod with parsley sauce": what comes after "in"/"with" is what it's in or with.
    val cut = tokens.indexOfFirst { it in packedInWords }.takeIf { it > 0 }
    val limit = cut?.takeIf { c -> table.any { (phrase, _) -> FoodWords.endOf(tokens.take(c), phrase) >= 0 } } ?: tokens.size
    val head = tokens.take(limit)
    var best: Pair<Int, Int>? = null // (end index, phrase length)
    var bestCategory: String? = null
    for ((phrase, category) in table) {
        val end = FoodWords.endOf(head, phrase)
        if (end < 0) continue
        val score = end to phrase.size
        val b = best
        if (b == null || score.first > b.first || (score.first == b.first && score.second > b.second)) {
            best = score; bestCategory = category
        }
    }
    return bestCategory
}
