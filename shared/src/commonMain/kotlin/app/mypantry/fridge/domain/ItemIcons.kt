package app.mypantry.fridge.domain

/** The line icon for a food, shown when an item has no photo (35 generic shapes, no brands). */
enum class ItemIcon {
    Apple, Lemon, Cherry, Carrot, Mushroom, Pepper, Leaf, Salad,
    Meat, Fish, Milk, Egg, Cheese,
    Bread, Cake, Cookie,
    Pizza, IceCream, Snowflake,
    Soup, Bowl, Wheat, Bottle, SauceBottle,
    Coffee, Cup, Glass, Beer, Candy,
    Banana, Tomato, Onion, Potato, Broccoli, Avocado,
}

/** One matching rule: any of [phrases] (whole words, plural-aware) gives [icon]; a null icon means "none of these". */
private class IconRule(val icon: ItemIcon?, words: String) {
    val phrases: List<List<String>> = words.split(',').map { FoodWords.tokens(it) }.filter { it.isNotEmpty() }
}

/**
 * First match wins, so the order matters:
 * 1. words that only look like a food ("black pepper" is a spice, "peanut butter" isn't butter);
 * 2. drinks and products that name a food in their flavour or type ("ginger beer", "ice cream",
 *    "chicken pizza", "carrot cake", "fish sauce", "chicken soup", "egg noodles", "orange juice");
 * 3. single foods; "tinned" and "frozen" on their own come last (a food we know shows that food).
 * Words after "in" are what it's packed in ("tuna in oil", "peaches in syrup"), so they don't count.
 * "Pot" is a container ("salad pots", "hummus pot") unless the name is only potatoes ("baby pots");
 * a savoury pie shows its filling ("steak pie" = meat), see [itemIconFor].
 */
private val fishRule = IconRule(ItemIcon.Fish, "fish, salmon, cod, tuna, prawn, shrimp, haddock, mackerel, trout, sardine, seafood, crab, mussel, plaice, pollock, sea bass, kipper")
private val meatRule = IconRule(ItemIcon.Meat, "chicken, beef, pork, lamb, mince, bacon, sausage, ham, turkey, steak, gammon, chorizo, salami, pepperoni, duck, burger, meatball")

/** Pies named after a dish are ready meals; a mince pie is sweet. */
private val pieDishes = IconRule(ItemIcon.Pizza, "cottage pie, shepherds pie, shepherd's pie, shepherd pie")
private val sweetPies = IconRule(ItemIcon.Cake, "mince pie")
private val pie = listOf("pie")

private val rules: List<IconRule> = listOf(
    IconRule(null, "black pepper, white pepper, ground pepper, peppercorn, peanut butter, almond butter, cashew butter, cocoa butter, shea butter, butternut squash, crisp, tortilla chip"),
    // Milks named after a grain, nut or flavour are still milk ("oat" is otherwise cereal, "rice" a bowl).
    IconRule(ItemIcon.Milk, "oat milk, oat drink, rice milk, rice drink, soya milk, soy milk, soya drink, almond milk, almond drink, coconut milk, cashew milk, hazelnut milk, chocolate milk, strawberry milk, banana milk, milkshake, rice pudding"),
    IconRule(ItemIcon.Leaf, "bean sprout, beansprout"),
    IconRule(ItemIcon.Glass, "ginger beer, root beer, dr pepper"),
    IconRule(ItemIcon.IceCream, "ice cream, ice lolly, lolly, sorbet, gelato, choc ice, frozen yoghurt, frozen yogurt"),
    IconRule(ItemIcon.Fish, "fish cake, fish finger, crab cake"),
    IconRule(ItemIcon.Cookie, "rice cake, oatcake, cracker"),
    IconRule(ItemIcon.Pizza, "pizza, ready meal, lasagne, lasagna, cottage pie, shepherds pie, shepherd's pie, shepherd pie, moussaka, macaroni cheese, mac and cheese, chilli con carne"),
    IconRule(ItemIcon.Cake, "cake, cheesecake, cupcake, muffin, pastry, croissant, pain au chocolat, doughnut, donut, brownie, danish, scone, tart, sausage roll, eclair, pie"),
    IconRule(ItemIcon.Cookie, "biscuit, cookie, digestive, shortbread, hobnob"),
    IconRule(ItemIcon.Bread, "bread, roll, wrap, bagel, baguette, loaf, toast, crumpet, pitta, pita, naan, tortilla, sourdough, brioche, ciabatta, bun, focaccia, english muffin, sandwich"),
    IconRule(ItemIcon.SauceBottle, "sauce, ketchup, mayonnaise, mayo, dressing, salad cream, mustard, relish, sriracha, hoisin, aioli"),
    IconRule(ItemIcon.Bottle, "oil, vinegar, gravy, pesto, salsa, jam, marmalade"),
    IconRule(ItemIcon.Leaf, "green bean, runner bean, broad bean, edamame"),
    IconRule(ItemIcon.Coffee, "coffee, tea, teabag, espresso, latte, cappuccino, hot chocolate"),
    IconRule(ItemIcon.Candy, "jelly bean, sweets, chocolate, candy, toffee, fudge, marshmallow, lollipop, jelly baby, pastille, wine gum"),
    IconRule(ItemIcon.Soup, "soup, broth, stock, baked bean, bean, chickpea, lentil, chopped tomato, tinned tomato, plum tomato, passata"),
    IconRule(ItemIcon.Bowl, "noodle, rice, pasta, spaghetti, penne, fusilli, macaroni, tagliatelle, linguine, rigatoni, couscous, quinoa, ramen, risotto"),
    IconRule(ItemIcon.Wheat, "flour, oat, porridge, cereal, cornflake, corn flake, frosted flake, granola, muesli, bran"),
    IconRule(ItemIcon.Cup, "juice, squash, smoothie, cordial"),
    IconRule(ItemIcon.Glass, "water, cola, coke, lemonade, soft drink, fizzy drink, tonic, soda, energy drink"),
    IconRule(ItemIcon.Beer, "beer, cider, lager, ale, stout, ipa"),
    fishRule,
    meatRule,
    IconRule(ItemIcon.Egg, "egg"),
    IconRule(ItemIcon.Cheese, "cheese, cheddar, mozzarella, parmesan, feta, halloumi, brie, gouda, stilton, butter, margarine"),
    IconRule(ItemIcon.Milk, "milk, cream, yoghurt, yogurt, kefir, creme fraiche, custard"),
    IconRule(ItemIcon.Banana, "banana, plantain"),
    IconRule(ItemIcon.Tomato, "tomato"),
    IconRule(ItemIcon.Onion, "onion, shallot, spring onion, leek, garlic"),
    IconRule(ItemIcon.Potato, "potato, sweet potato, chip, fries, wedges, hash brown, mash"),
    IconRule(ItemIcon.Broccoli, "broccoli, cauliflower, tenderstem"),
    IconRule(ItemIcon.Avocado, "avocado, guacamole"),
    IconRule(ItemIcon.Mushroom, "mushroom"),
    IconRule(ItemIcon.Pepper, "pepper, chilli, chili, jalapeno"),
    IconRule(ItemIcon.Carrot, "carrot, parsnip, swede, turnip, beetroot, radish, root veg, root vegetable"),
    IconRule(ItemIcon.Leaf, "lettuce, spinach, kale, herb, basil, parsley, coriander, mint, rocket, cabbage, chard, watercress, sprout, pak choi, bok choy"),
    IconRule(ItemIcon.Apple, "fruit salad, mixed fruit"),
    IconRule(ItemIcon.Salad, "salad, coleslaw, slaw, vegetable, mixed veg, stir fry, cucumber, courgette, celery, pea, sweetcorn, corn, asparagus, aubergine"),
    IconRule(ItemIcon.Apple, "apple, pear, peach, nectarine, plum, apricot, fruit"),
    IconRule(ItemIcon.Lemon, "lemon, lime, orange, satsuma, clementine, mandarin, grapefruit, tangerine"),
    IconRule(ItemIcon.Cherry, "cherry, berry, strawberry, raspberry, blueberry, blackberry, cranberry, grape"),
    // Only how it's kept, when the food itself isn't known.
    IconRule(ItemIcon.Soup, "tinned, canned, tin"),
    IconRule(ItemIcon.Snowflake, "frozen, freezer"),
)

/** Receipt shorthand on top of the receipt reader's own list. */
private val extraAbbreviations = mapOf("mshrm" to "mushrooms", "tom" to "tomato", "sausg" to "sausages")

private fun isPot(word: String) = word == "pot" || word == "pots"

/** Words that can sit next to "pots" when it means potatoes ("TS BABY POTS", "New pots 1kg"). */
private val potatoPotWords = setOf(
    "baby", "new", "baking", "jersey", "royal", "maris", "piper", "king", "edward", "edwards", "charlotte", "roasting", "mashing",
    "white", "wht", "red", "loose", "british", "organic", "org", "large", "small", "bag", "kg", "g", "pk", "pack", "x", "ts", "js",
)

/**
 * The line icon for an item called [name], or null when nothing is recognised (the item then shows
 * its category's icon). Whole words, any case, plurals ("tomatoes", "berries"), receipt shorthand
 * ("CHKN BRST", "BNNA", "MSHRM").
 */
fun itemIconFor(name: String): ItemIcon? = itemMatch(name)?.icon

/** A recognised food: its [icon] and the name's words as matched ([forms]: shorthand expanded, plural-aware, packing and "pot" left out). */
internal class ItemMatch(val icon: ItemIcon, val forms: List<Set<String>>)

/** [itemIconFor] with the words it matched, so other pictures (Room's colour emoji) follow exactly the same rules. */
internal fun itemMatch(name: String): ItemMatch? {
    val raw = FoodWords.tokens(name)
    if (raw.isEmpty()) return null
    val packedIn = raw.indexOf("in").takeIf { it > 0 } ?: raw.size
    val kept = raw.take(packedIn)
    // "Pot" is first read as the container it usually is ("salad pots", "noodle pot", "hummus pot")...
    val food = kept.filterNot(::isPot)
    val forms = foodForms(food)
    iconOfForms(forms)?.let { return ItemMatch(it, forms) }
    // ...and as potatoes only when nothing else in the name is a food ("pots", "baby pots", "TS NEW POTS 2KG").
    if (kept.any(::isPot) && food.all { it in potatoPotWords || it.any(Char::isDigit) }) return ItemMatch(ItemIcon.Potato, forms)
    return null
}

private fun foodForms(raw: List<String>): List<Set<String>> =
    raw.flatMap { w -> (extraAbbreviations[w] ?: ReceiptText.abbreviations[w] ?: w).split(' ') }.map(FoodWords::forms)

private fun iconOfForms(forms: List<Set<String>>): ItemIcon? {
    fun IconRule.matches() = phrases.any { FoodWords.endOfForms(forms, it) >= 0 }
    // A savoury pie shows its filling ("steak & ale pie" = meat, not the ale or a cupcake); other pies are cake.
    if (FoodWords.endOfForms(forms, pie) >= 0 && !pieDishes.matches() && !sweetPies.matches()) {
        if (meatRule.matches()) return ItemIcon.Meat
        if (fishRule.matches()) return ItemIcon.Fish
    }
    return rules.firstOrNull { it.matches() }?.icon
}

/** What an item with no photo shows: its own food icon, else its category's icon; null = the stored emoji. */
sealed interface NoPhotoPicture {
    data class Food(val icon: ItemIcon) : NoPhotoPicture
    data class Category(val icon: CategoryIcon) : NoPhotoPicture
}

/** [hasPicture] = an image or photo will load (it always wins). */
fun noPhotoPicture(hasPicture: Boolean, itemName: String?, categoryName: String?): NoPhotoPicture? {
    if (hasPicture) return null
    itemName?.let(::itemIconFor)?.let { return NoPhotoPicture.Food(it) }
    return categoryName?.let(::categoryIconFor)?.let { NoPhotoPicture.Category(it) }
}
