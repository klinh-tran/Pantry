package app.mypantry.fridge.domain

import kotlinx.datetime.LocalDate

/** One recipe need; any of [words] (whole words/phrases, plurals fine) in an item's name or variant satisfies it. */
data class Ingredient(val label: String, val words: List<String>) {
    /** Each word split into tokens, with its kind of food, worked out once (not on every match). */
    internal val phrases: List<Pair<List<String>, String?>> by lazy {
        words.map { FoodWords.tokens(it) to suggestCategory(it, useModifiers = false) }
    }
}

/** Salt, oil, spices and water are assumed, so they are never listed. */
data class Recipe(val name: String, val emoji: String, val needs: List<Ingredient>)

data class HaveItem(val label: String, val itemName: String, val dueSoon: Boolean)

data class MealIdea(val recipe: Recipe, val have: List<HaveItem>, val missing: List<String>) {
    val soonCount get() = have.count { it.dueSoon }
}

private fun ing(label: String, vararg words: String) = Ingredient(label, words.toList().ifEmpty { listOf(label) })

private val pasta = ing("pasta", "pasta", "spaghetti", "penne", "fusilli", "macaroni", "tagliatelle", "linguine", "rigatoni")
private val cheese = ing("cheese", "cheese", "cheddar", "mozzarella", "parmesan", "red leicester", "gouda", "feta", "halloumi")
private val tomato = ing("tomatoes", "tomato", "passata", "chopped tomato", "tomato puree")
private val greens = ing("greens", "spinach", "kale", "broccoli", "pak choi", "bok choy", "green bean", "pea", "cabbage", "spring onion")
private val stirVeg = ing("stir-fry veg", "pepper", "broccoli", "carrot", "beansprout", "pak choi", "mushroom", "courgette", "sugar snap", "mangetout")
private val bread = ing("bread", "bread", "loaf", "sourdough", "bagel", "baguette", "ciabatta")
private val fruit = ing("fruit", "banana", "strawberry", "raspberry", "blueberry", "berry", "mango", "apple", "pear", "peach")

/** Small built-in list of everyday UK home meals. */
val BuiltInRecipes: List<Recipe> = listOf(
    Recipe("Cheese omelette", "🍳", listOf(ing("eggs", "egg"), cheese, ing("filling", "mushroom", "pepper", "spinach", "ham", "tomato", "onion"))),
    Recipe("Spaghetti bolognese", "🍝", listOf(pasta, ing("mince", "mince", "minced beef"), tomato, ing("onion"))),
    Recipe("Chicken stir-fry", "🥢", listOf(ing("chicken"), ing("noodles or rice", "noodle", "rice"), stirVeg)),
    Recipe("Noodle soup", "🍜", listOf(ing("noodles", "noodle"), ing("egg"), greens)),
    Recipe("Jacket potato", "🥔", listOf(ing("potato"), ing("topping", "cheese", "cheddar", "baked bean", "tuna", "coleslaw"))),
    Recipe("Beans on toast", "🍞", listOf(ing("baked beans", "baked bean"), bread)),
    Recipe("Cheese toastie", "🥪", listOf(bread, cheese, ing("ham or tomato", "ham", "tomato"))),
    Recipe("Egg fried rice", "🍚", listOf(ing("rice"), ing("egg"), ing("veg", "pea", "sweetcorn", "carrot", "spring onion", "pepper"))),
    Recipe("Veg curry", "🍛", listOf(ing("onion"), ing("veg", "chickpea", "lentil", "potato", "cauliflower", "spinach", "sweet potato"), ing("coconut milk or tomatoes", "coconut milk", "tomato", "passata"), ing("rice"))),
    Recipe("Banana pancakes", "🥞", listOf(ing("banana"), ing("egg"), ing("flour or oats", "flour", "oat"), ing("milk"))),
    Recipe("Fruit smoothie", "🥤", listOf(fruit, ing("yoghurt or milk", "yoghurt", "yogurt", "milk"))),
    Recipe("Porridge with fruit", "🥣", listOf(ing("oats", "oat", "porridge"), ing("milk"), fruit)),
    Recipe("Pasta bake", "🧀", listOf(pasta, cheese, tomato, ing("extra", "broccoli", "ham", "tuna", "chicken", "sweetcorn"))),
    Recipe("Sausage and mash", "🌭", listOf(ing("sausages", "sausage"), ing("potatoes", "potato"), ing("onion, peas or gravy", "onion", "pea", "gravy"))),
    Recipe("Fish, rice and greens", "🐟", listOf(ing("fish", "salmon", "cod", "haddock", "fish", "trout", "mackerel"), ing("rice or potatoes", "rice", "potato"), greens)),
    Recipe("Chilli con carne", "🌶️", listOf(ing("mince", "mince", "minced beef"), ing("kidney beans", "kidney bean", "bean"), tomato, ing("rice"))),
    Recipe("Greek salad", "🥗", listOf(ing("tomatoes", "tomato"), ing("cucumber"), ing("feta or cheese", "feta", "cheese"), ing("onion or lettuce", "onion", "lettuce"))),
    Recipe("BLT sandwich", "🥓", listOf(ing("bacon"), ing("lettuce", "lettuce", "salad leaves", "rocket"), ing("tomato"), bread)),
    Recipe("Shakshuka", "🍳", listOf(ing("eggs", "egg"), tomato, ing("pepper or onion", "pepper", "onion"))),
    Recipe("Fajitas", "🌯", listOf(ing("wraps", "wrap", "tortilla"), ing("chicken or beef", "chicken", "beef", "steak", "halloumi"), ing("pepper"), ing("onion"))),
)

/** Same rule as the app's "eat soon": due within 2 days, including past due. */
private fun PantryEntry.dueSoon(today: LocalDate) = (stock.daysLeft(today) ?: Int.MAX_VALUE) <= 2

/** What food a word or item name is, ignoring frozen/tinned. */
private fun foodKind(text: String): String? = suggestCategory(text, useModifiers = false)

/**
 * A stock line can fill an ingredient word only when they are the same kind of food, so
 * "Tomato ketchup" isn't tomatoes, "Chicken stock" isn't chicken and "Coconut milk" isn't milk.
 * The item's kind comes from its name only, so a "Cheese & onion" crisps variant isn't cheese.
 */
private fun sameKind(itemKind: String?, wordKind: String?): Boolean =
    wordKind == null || itemKind == null || wordKind == itemKind

/**
 * Meal ideas from what's in stock (qty > 0), all local. A recipe shows when at least half its
 * needs are in stock. Ideas that use up due-soon items rank first, then fewest missing, then most matched.
 * Each stock line counts for one need only, and the soonest-due match is used.
 */
fun mealIdeas(entries: List<PantryEntry>, today: LocalDate, recipes: List<Recipe> = BuiltInRecipes, limit: Int = 5): List<MealIdea> {
    val stocked = entries.filter { it.stock.qty > 0 }
        .sortedWith(compareBy(nullsLast()) { it.stock.effectiveUseBy() })
        .map { Triple(it, FoodWords.tokens(it.product.name + " " + it.product.variant).map(FoodWords::forms), foodKind(it.product.name)) }
    if (stocked.isEmpty()) return emptyList()
    return recipes.mapNotNull { r ->
        val used = mutableSetOf<Long>()
        val have = mutableListOf<HaveItem>()
        val missing = mutableListOf<String>()
        for (need in r.needs) {
            val hit = stocked.firstOrNull { (e, forms, kind) ->
                e.stock.id !in used && need.phrases.any { (phrase, wordKind) -> sameKind(kind, wordKind) && FoodWords.endOfForms(forms, phrase) >= 0 }
            }?.first
            if (hit == null) missing += need.label
            else { used += hit.stock.id; have += HaveItem(need.label, hit.product.name, hit.dueSoon(today)) }
        }
        MealIdea(r, have, missing).takeIf { have.isNotEmpty() && have.size * 2 >= r.needs.size }
    }.sortedWith(
        compareByDescending<MealIdea> { it.soonCount }.thenBy { it.missing.size }.thenByDescending { it.have.size }.thenBy { it.recipe.name },
    ).take(limit)
}
