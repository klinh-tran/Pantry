package app.mypantry.fridge.domain

import app.mypantry.fridge.db.Product
import app.mypantry.fridge.db.StockItem

/** One stock line with its product and category, for the UI. */
data class PantryEntry(
    val stock: StockItem,
    val product: Product,
    val categoryName: String,
    val categoryEmoji: String,
    val categorySortOrder: Long,
)

/** Whole numbers show as "6", fractions as "0.5". */
fun formatQty(qty: Double): String =
    if (qty == kotlin.math.floor(qty)) qty.toLong().toString() else qty.toString()

/** Amounts and units typed in a search ("2 x milk", "milk 2l", "500g rice") aren't words to find. */
private val searchUnitWords = setOf(
    "x", "g", "gram", "grams", "kg", "kilo", "kilos", "ml", "cl", "l", "ltr", "litre", "litres", "liter", "liters",
    "pt", "pint", "pints", "pk", "pack", "packs", "pcs", "each",
)

/** The words of a search, without amounts and units (unless that's all there is, e.g. "pack"). */
private fun searchWords(query: String): List<String> {
    val words = FoodWords.tokens(query)
    return words.filter { it !in searchUnitWords }.ifEmpty { words }
}

private fun PantryEntry.wordForms() = FoodWords.tokens("${product.name} ${product.brand} ${product.variant}").map(FoodWords::forms)

private fun List<Set<String>>.hasWord(w: String): Boolean { val f = FoodWords.forms(w); return any { forms -> forms.any { it in f } } }

/**
 * The pantry list filter, whole words like the stamp: every word typed must be a whole word of the
 * name, brand or flavour (plurals allowed), so "tea" never lists "Steak". While a word is still
 * being typed (no space after it yet) it may be the start of a word, so "mil" already shows "Milk".
 * Blank matches everything.
 */
fun PantryEntry.matches(query: String): Boolean {
    val words = searchWords(query)
    if (words.isEmpty()) return true
    val item = wordForms()
    val typing = !query.last().isWhitespace()
    return words.withIndex().all { (i, w) ->
        item.hasWord(w) || (typing && i == words.lastIndex && item.any { forms -> forms.any { it.startsWith(w) } })
    }
}

/**
 * Whole-word match for the "Don't buy" stamp (same matcher as Ideas): every word typed must be a
 * whole word of the name, brand or flavour, plurals allowed. So "tea" doesn't match "Steak", "egg" matches "Eggs".
 */
fun PantryEntry.hasAllWords(query: String): Boolean {
    val words = searchWords(query)
    if (words.isEmpty()) return false
    val item = wordForms()
    return words.all(item::hasWord)
}

/** One total per unit; [unit] null means a plain count. */
data class HaveAmount(val qty: Double, val unit: String?)

/** A stock unit in one spelling and its size in the family's base unit (g or ml); null unit = a count. */
private data class UnitOf(val family: String?, val factor: Double)

private fun unitOf(raw: String?): UnitOf {
    val u = raw?.trim()?.lowercase()?.removeSuffix(".")?.ifEmpty { null } ?: return UnitOf(null, 1.0)
    return when (u) {
        "x", "pcs", "pc", "each", "ea", "item", "items" -> UnitOf(null, 1.0)
        "g", "gram", "grams", "gr" -> UnitOf("g", 1.0)
        "kg", "kgs", "kilo", "kilos", "kilogram", "kilograms" -> UnitOf("g", 1000.0)
        "ml", "millilitre", "millilitres" -> UnitOf("ml", 1.0)
        "cl" -> UnitOf("ml", 10.0)
        "l", "ltr", "litre", "litres", "liter", "liters" -> UnitOf("ml", 1000.0)
        "pk", "pack", "packs" -> UnitOf("pack", 1.0)
        "pt", "pint", "pints" -> UnitOf("pint", 1.0)
        else -> UnitOf(u, 1.0)
    }
}

/** Base totals shown in the bigger unit from 1000 up: 1500 g → 1.5 kg, 2000 ml → 2 l. */
private fun shown(family: String?, total: Double): HaveAmount = when {
    family == "g" && total >= 1000 -> HaveAmount(total / 1000, "kg")
    family == "ml" && total >= 1000 -> HaveAmount(total / 1000, "l")
    family == "pack" && total != 1.0 -> HaveAmount(total, "packs")
    else -> HaveAmount(total, family)
}

/**
 * What's in stock for [query], one total per kind of unit: weights added together (500 g + 1 kg =
 * 1.5 kg), volumes together (ml, cl, l), packs and plain counts kept apart, so "2 packs" and
 * "500 g" are never added. Plain counts first; zero totals dropped; empty if blank or nothing matches.
 */
fun List<PantryEntry>.haveAmounts(query: String): List<HaveAmount> {
    if (query.isBlank()) return emptyList()
    return filter { it.stock.qty > 0 && it.hasAllWords(query) }
        .groupBy { unitOf(it.stock.unit).family }
        .map { (family, xs) -> shown(family, xs.sumOf { it.stock.qty * unitOf(it.stock.unit).factor }) }
        .sortedWith(compareBy(nullsFirst()) { it.unit })
}

sealed interface Stamp {
    data class Have(val amounts: List<HaveAmount>) : Stamp
    data object NotInPantry : Stamp
}

/**
 * The search stamp. Whole-word match with stock: "You have …! Don't buy". Whole-word match but
 * none left, or nothing matches at all: "Not in your pantry". Only part-word matches (the list
 * shows "Milk" while typing "mil"): no stamp, so it never says "not in pantry" for something listed.
 */
fun List<PantryEntry>.stampFor(query: String): Stamp? {
    if (query.isBlank()) return null
    val amounts = haveAmounts(query)
    return when {
        amounts.isNotEmpty() -> Stamp.Have(amounts)
        any { it.hasAllWords(query) } -> Stamp.NotInPantry
        any { it.matches(query) } -> null
        else -> Stamp.NotInPantry
    }
}

/** "3", "500 g", or "3 and 500 g". */
fun List<HaveAmount>.label(): String = joinToString(" and ") { a -> formatQty(a.qty) + (a.unit?.let { " $it" } ?: "") }

/**
 * THE "eat soon" rule, the only one in the app: some left, and a use-by within [EAT_SOON_DAYS]
 * days (or already past). The Eat soon tab, the mascot, Ideas, and the kitchen room's dots, door
 * badge and TalkBack labels all use it. A "Usually best within" suggestion, once saved, is a use-by
 * like any other and goes through this rule too.
 */
fun PantryEntry.eatSoon(today: kotlinx.datetime.LocalDate): Boolean =
    stock.qty > 0 && (stock.daysLeft(today) ?: return false) <= EAT_SOON_DAYS

/** Use-by within this many days (as in the demo: 3), or past it. */
const val EAT_SOON_DAYS = 3

/** What the Eat soon tab lists: [eatSoon] items, soonest first. Its size is the count shown everywhere else. */
fun List<PantryEntry>.eatSoonEntries(today: kotlinx.datetime.LocalDate): List<PantryEntry> =
    filter { it.eatSoon(today) }.sortedForEatSoonEntries()

/** How many things want eating soon (mascot, room door badge): exactly the Eat soon tab's list. */
fun List<PantryEntry>.eatSoonCount(today: kotlinx.datetime.LocalDate): Int = count { it.eatSoon(today) }

/** Eat-soon order on entries: soonest use-by first, none last. */
fun List<PantryEntry>.sortedForEatSoonEntries(): List<PantryEntry> =
    sortedWith(compareBy(nullsLast()) { it.stock.effectiveUseBy() })
