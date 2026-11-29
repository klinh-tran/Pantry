package app.mypantry.fridge.domain

/**
 * Colour emoji for foods, used only by Room mode (other screens show the calm line icons). It never
 * decides on its own whether a name is a food: [itemMatch] does (the same rules as the line icons,
 * so "salad pots", "oat milk", "steak pie", "black pepper" and receipt shorthand behave alike); this
 * only picks a picture within the matched icon, so beef never looks like chicken, nor fish like meat.
 * Within an icon the first phrase found anywhere in the name wins, else the icon's own emoji.
 * Emoji up to Unicode 14 only, so they show on older phones too.
 */
private class EmojiChoice(val default: String, vararg pairs: Pair<String, String>) {
    val phrases: List<Pair<List<String>, String>> =
        pairs.flatMap { (words, emoji) -> words.split(',').map { FoodWords.tokens(it) to emoji } }.filter { it.first.isNotEmpty() }
}

private val emojiTable: Map<ItemIcon, EmojiChoice> = mapOf(
    ItemIcon.Apple to EmojiChoice("🍎", "pear" to "🍐", "peach, nectarine, apricot, plum" to "🍑", "granny smith, green apple" to "🍏"),
    ItemIcon.Lemon to EmojiChoice("🍋", "orange, satsuma, clementine, mandarin, tangerine, grapefruit" to "🍊"),
    ItemIcon.Cherry to EmojiChoice("🍒", "strawberry, raspberry" to "🍓", "grape" to "🍇", "blueberry, blackberry, cranberry, berry" to "🫐"),
    ItemIcon.Carrot to EmojiChoice("🥕"),
    ItemIcon.Mushroom to EmojiChoice("🍄"),
    ItemIcon.Pepper to EmojiChoice("🫑", "chilli, chili, jalapeno" to "🌶️"),
    ItemIcon.Leaf to EmojiChoice("🥬", "herb, basil, parsley, coriander, mint, rocket, watercress" to "🌿"),
    ItemIcon.Salad to EmojiChoice(
        "🥗", "cucumber, courgette" to "🥒", "sweetcorn, corn" to "🌽", "aubergine" to "🍆", "pea" to "🟢",
    ),
    ItemIcon.Meat to EmojiChoice(
        "🍖",
        "bacon" to "🥓",
        "chicken, turkey, duck" to "🍗",
        "burger" to "🍔",
        "sausage, hot dog, frankfurter" to "🌭",
        "steak, beef, mince, meatball" to "🥩",
        "pork, lamb, ham, gammon, chorizo, salami, pepperoni" to "🍖",
    ),
    ItemIcon.Fish to EmojiChoice("🐟", "prawn, shrimp" to "🦐", "crab" to "🦀", "mussel" to "🦪", "fish finger" to "🐟"),
    ItemIcon.Milk to EmojiChoice("🥛", "custard" to "🍮"),
    ItemIcon.Egg to EmojiChoice("🥚"),
    ItemIcon.Cheese to EmojiChoice("🧀", "butter, margarine" to "🧈"),
    ItemIcon.Bread to EmojiChoice(
        "🍞", "bagel" to "🥯", "baguette" to "🥖", "sandwich" to "🥪", "wrap, tortilla, pitta, pita, naan" to "🫓",
    ),
    ItemIcon.Cake to EmojiChoice(
        "🍰", "cupcake, muffin" to "🧁", "doughnut, donut" to "🍩", "pie" to "🥧", "croissant, pain au chocolat, pastry" to "🥐",
    ),
    ItemIcon.Cookie to EmojiChoice("🍪", "cracker, rice cake" to "🍘"),
    ItemIcon.Pizza to EmojiChoice("🍲", "pizza" to "🍕"),
    ItemIcon.IceCream to EmojiChoice("🍨", "cone" to "🍦", "sorbet" to "🍧"),
    ItemIcon.Snowflake to EmojiChoice("🧊"),
    ItemIcon.Soup to EmojiChoice("🥫", "soup, broth" to "🍲", "bean, chickpea, lentil" to "🫘"),
    ItemIcon.Bowl to EmojiChoice("🍚", "noodle, ramen" to "🍜", "pasta, spaghetti, penne, fusilli, macaroni, tagliatelle, linguine, rigatoni" to "🍝"),
    ItemIcon.Wheat to EmojiChoice("🥣", "flour" to "🌾"),
    ItemIcon.Bottle to EmojiChoice("🫙", "olive oil, oil" to "🫒", "jam, marmalade" to "🍯"),
    ItemIcon.SauceBottle to EmojiChoice(
        "🫙", "hot sauce, chilli sauce, sriracha" to "🌶️", "ketchup, tomato sauce, pasta sauce" to "🍅",
    ),
    ItemIcon.Coffee to EmojiChoice("☕", "tea, teabag" to "🍵"),
    ItemIcon.Cup to EmojiChoice("🧃", "smoothie" to "🥤"),
    ItemIcon.Glass to EmojiChoice("🥤", "coconut water" to "🥥", "water" to "💧"),
    ItemIcon.Beer to EmojiChoice("🍺"),
    ItemIcon.Candy to EmojiChoice("🍬", "chocolate" to "🍫", "lollipop" to "🍭"),
    ItemIcon.Banana to EmojiChoice("🍌"),
    ItemIcon.Tomato to EmojiChoice("🍅"),
    ItemIcon.Onion to EmojiChoice("🧅", "garlic" to "🧄"),
    ItemIcon.Potato to EmojiChoice("🥔", "chip, fries, wedges" to "🍟", "sweet potato" to "🍠"),
    ItemIcon.Broccoli to EmojiChoice("🥦"),
    ItemIcon.Avocado to EmojiChoice("🥑"),
)

/** The colour emoji for an item called [name], or null when the food isn't recognised (then its category's emoji). */
fun itemEmojiFor(name: String): String? {
    val match = itemMatch(name) ?: return null
    val choice = emojiTable.getValue(match.icon)
    return choice.phrases.firstOrNull { (phrase, _) -> FoodWords.endOfForms(match.forms, phrase) >= 0 }?.second ?: choice.default
}

/** How many words and phrases the table knows (for the tests). */
internal val itemEmojiPhraseCount: Int get() = emojiTable.values.sumOf { it.phrases.size }
