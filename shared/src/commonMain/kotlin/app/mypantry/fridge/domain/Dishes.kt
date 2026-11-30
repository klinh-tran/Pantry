package app.mypantry.fridge.domain

import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The Vietnamese dishes, staples and improvised templates, from composeResources/files/dishes.json
 * (facts only: names, main ingredients, sauces and a checked source page; no recipe text).
 */
@Serializable
data class DishBook(
    val version: Int,
    val staples: Map<String, Staple>,
    val dishes: List<Dish>,
    val templates: List<Template> = emptyList(),
)

/** Something an item can be. [words] are English or Vietnamese, accents optional; [brands] count only when nothing else matches. */
@Serializable
data class Staple(
    val kind: String,
    val label: String,
    val vi: String? = null,
    val words: List<String>,
    val brands: List<String> = emptyList(),
) {
    val isFood get() = kind == KIND_FOOD
    val isSauce get() = kind == KIND_SAUCE

    companion object {
        const val KIND_FOOD = "food"
        const val KIND_SAUCE = "sauce"
        const val KIND_SEASONING = "seasoning"
    }
}

@Serializable data class DishSource(val site: String, val url: String)

/** One need per entry of [required]/[optional]; "a|b" = either. [sauces]: sauce or seasoning staples. */
@Serializable
data class Dish(
    val id: String,
    val en: String,
    val vi: String? = null,
    val icon: String,
    val required: List<String>,
    val optional: List<String> = emptyList(),
    val sauces: List<String> = emptyList(),
    val note: String,
    val source: DishSource,
)

/** An improvised idea: every slot filled ("a|b" = either, "@sauce" = any sauce, "?…" = optional). */
@Serializable data class Template(val id: String, val en: String, val slots: List<String>)

object DishBooks {
    private val json = Json { ignoreUnknownKeys = true }

    /** The sites a Classic dish's source may be on. */
    val ALLOWED_HOSTS = setOf(
        "vickypham.com", "www.saveur.com", "www.americastestkitchen.com", "guide.michelin.com", "www.sbs.com.au",
    )

    fun parse(text: String): DishBook = json.decodeFromString(DishBook.serializer(), text).valid()

    /** Problems with the book (unknown staples, wrong kinds, bad sources, long notes). Empty = fine. */
    fun problems(book: DishBook): List<String> = buildList {
        val ids = mutableSetOf<String>()
        fun keys(need: String) = need.split('|')
        for (d in book.dishes) {
            if (!ids.add(d.id)) add("${d.id}: duplicate id")
            for (need in d.required + d.optional) for (k in keys(need)) {
                val s = book.staples[k]
                if (s == null) add("${d.id}: unknown staple $k") else if (!s.isFood) add("${d.id}: $k is not a food")
            }
            for (k in d.sauces) {
                val s = book.staples[k]
                if (s == null) add("${d.id}: unknown sauce $k") else if (s.isFood) add("${d.id}: $k is a food, not a sauce")
            }
            if (d.required.isEmpty()) add("${d.id}: nothing required")
            if (!sourceOk(d.source.url)) add("${d.id}: source must be https on an allowed site")
            if (d.note.length > MAX_NOTE) add("${d.id}: note longer than $MAX_NOTE")
            if (CategoryIcon.entries.none { it.name == d.icon }) add("${d.id}: unknown icon ${d.icon}")
        }
        for (t in book.templates) for (slot in t.slots) {
            if (slot == SAUCE_SLOT) continue
            for (k in slot.removePrefix("?").split('|')) if (book.staples[k]?.isFood != true) add("${t.id}: bad slot $k")
        }
    }

    internal fun sourceOk(url: String): Boolean {
        if (!url.startsWith("https://")) return false
        val host = url.removePrefix("https://").substringBefore('/')
        return host in ALLOWED_HOSTS
    }

    /** Leaves out any dish with a problem (a bad entry never breaks the rest). */
    private fun DishBook.valid(): DishBook {
        val bad = problems(this).map { it.substringBefore(':') }.toSet()
        return copy(dishes = dishes.filter { it.id !in bad }, templates = templates.filter { it.id !in bad })
    }

    const val MAX_NOTE = 120
    const val SAUCE_SLOT = "@sauce"
}

/**
 * Matches typed item names against the staples: accents optional, English or Vietnamese, words
 * run together ("nuocmam") and one-letter slips in long phrases ("nuoc maam"). Vietnamese words
 * that are different foods once accents are removed (bò/bơ, cá/cà, gà…) only match with the right
 * accent, or without accents only as part of a longer phrase ("thit bo", "ca chua"). A longer match
 * hides a shorter one inside it ("fish sauce" is not fish, "mì tôm" is not prawns).
 */
class StapleMatcher(private val staples: Map<String, Staple>) {
    private class Phrase(val key: String, val raw: List<String>, val folded: List<String>) {
        val joined = folded.joinToString("")
    }

    private class Hit(val key: String, val start: Int, val end: Int) {
        val size get() = end - start + 1
        fun inside(o: Hit) = o.start <= start && end <= o.end && o.size > size
    }

    private val phrases: List<Phrase> = staples.flatMap { (k, s) -> s.words.map { phrase(k, it) } }
    private val brandPhrases: List<Phrase> = staples.flatMap { (k, s) -> s.brands.map { phrase(k, it) } }

    private fun phrase(key: String, text: String) = Phrase(key, rawTokens(text), FoodWords.tokens(text))

    /** The staples an item is: [text] = its name and flavour; [brand] only helps a sauce when nothing else matched. */
    fun match(text: String, brand: String = ""): Set<String> {
        val raw = rawTokens(text)
        val folded = FoodWords.tokens(text).let { if (it.size == raw.size) it else raw.map { t -> FoodWords.tokens(t).joinToString("") } }
        val hits = find(raw, folded, phrases)
        val kept = hits.filter { h -> hits.none { o -> o.key != h.key && h.inside(o) } }.map { it.key }.toSet()
        if (kept.isNotEmpty()) return kept
        val all = "$text $brand"
        val braw = rawTokens(all)
        val bfold = FoodWords.tokens(all).let { if (it.size == braw.size) it else braw }
        return find(braw, bfold, brandPhrases).map { it.key }.toSet()
    }

    private fun find(raw: List<String>, folded: List<String>, list: List<Phrase>): List<Hit> {
        val forms = folded.map(FoodWords::forms)
        val out = mutableListOf<Hit>()
        for (p in list) {
            val n = p.folded.size
            if (n == 0) continue
            // Exact (plurals allowed), with the accent rule for look-alike words.
            for (s in 0..folded.size - n) {
                if ((0 until n).all { i -> p.folded[i] in forms[s + i] && accentOk(p, i, raw[s + i], folded[s + i]) }) out += Hit(p.key, s, s + n - 1)
            }
            // Written as one word: "nuocmam", "hatnem".
            if (n >= 2 && p.joined.length >= 6) folded.forEachIndexed { t, w -> if (w == p.joined) out += Hit(p.key, t, t) }
            // One letter off in a long phrase: "nuoc maam", "oister sauce".
            if (p.joined.length >= TYPO_MIN) {
                for (k in maxOf(1, n - 1)..n + 1) for (s in 0..folded.size - k) {
                    val w = folded.subList(s, s + k).joinToString("")
                    if (w.length >= TYPO_MIN && w != p.joined && oneEditApart(w, p.joined)) out += Hit(p.key, s, s + k - 1)
                }
            }
        }
        return out
    }

    /**
     * For look-alike Vietnamese words: an accented item word must have the phrase's exact accents;
     * an unaccented one only counts inside a longer phrase. Phrases written without accents skip the first check.
     */
    private fun accentOk(p: Phrase, i: Int, rawWord: String, foldedWord: String): Boolean {
        if (p.folded[i] !in LOOK_ALIKES) return true
        val phraseAccented = p.raw[i] != p.folded[i]
        val itemAccented = rawWord != foldedWord
        return when {
            itemAccented && phraseAccented -> rawWord == p.raw[i]
            itemAccented -> true
            else -> p.folded.size >= 2
        }
    }

    companion object {
        /** Short Vietnamese words that mean different foods (or not food) once accents are gone. */
        val LOOK_ALIKES = setOf(
            "bo", "ca", "ga", "tom", "cha", "ot", "sa", "gia", "me", "cai", "toi", "cua", "nam", "su", "dua", "trung",
            "bun", "pho", "com", "hanh", "thom", "mi", "lon", "giam", "dam", "ruoc",
        )
        const val TYPO_MIN = 7

        private val nonLetters = Regex("[^\\p{L}]+")
        internal fun rawTokens(text: String) = text.lowercase().split(nonLetters).filter { it.isNotEmpty() }

        internal fun oneEditApart(a: String, b: String): Boolean {
            if (kotlin.math.abs(a.length - b.length) > 1) return false
            if (a.length == b.length) return a.indices.count { a[it] != b[it] } == 1
            val (s, l) = if (a.length < b.length) a to b else b to a
            var i = 0
            while (i < s.length && s[i] == l[i]) i++
            return s.substring(i) == l.substring(i + 1)
        }
    }
}

/** Which ideas the Ideas tab shows; stored in Setting [KEY]. */
enum class IdeaCuisine(val stored: String, val label: String) {
    All("all", "All"), Vietnamese("vietnamese", "Vietnamese"), EverydayUk("everyday", "Everyday UK");

    companion object {
        const val KEY = "ideasCuisine"
        fun fromStored(value: String?): IdeaCuisine = entries.firstOrNull { it.stored == value } ?: All
    }
}

/** Everyday = the built-in UK home meals; Classic = a sourced dish; Improvised = a template, never a traditional recipe. */
enum class IdeaKind(val label: String) { Everyday("Everyday"), Classic("Classic"), Improvised("Improvised") }

/** One card on the Ideas tab. [missing] lists main ingredients; sauces are apart and never hide an idea. */
data class Idea(
    val id: String,
    val title: String,
    val viName: String?,
    val kind: IdeaKind,
    val icon: CategoryIcon?,
    val have: List<HaveItem>,
    val missing: List<String>,
    val saucesHave: List<HaveItem> = emptyList(),
    val saucesMissing: List<String> = emptyList(),
    val note: String? = null,
    val source: DishSource? = null,
) {
    val soonCount get() = (have + saucesHave).count { it.dueSoon }
}

private class Stocked(val entry: PantryEntry, val food: Set<String>, val sauce: Set<String>, val soon: Boolean) {
    val id get() = entry.stock.id
    val name get() = entry.product.name
}

/** Items in stock, soonest due first, with what staples each is (sauces can't fill a food need). */
private fun DishBook.stocked(entries: List<PantryEntry>, today: LocalDate, matcher: StapleMatcher): List<Stocked> =
    entries.filter { it.stock.qty > 0 }
        .sortedWith(compareBy(nullsLast()) { it.stock.effectiveUseBy() })
        .map { e ->
            val keys = matcher.match(e.product.name + " " + e.product.variant, e.product.brand)
            // Sauces, snacks and drinks never fill a food need ("prawn cocktail crisps" are not prawns).
            val notFood = suggestCategory(e.product.name, useModifiers = false) in NOT_FOOD_CATEGORIES
            // Instant noodles are noodles; "chicken & mushroom" on the pot is only the flavour.
            val foods = keys.filter { staples[it]?.isFood == true }.toSet().let { if ("instant_noodles" in it) setOf("instant_noodles") else it }
            Stocked(
                e,
                food = if (notFood) emptySet() else foods,
                sauce = keys.filter { staples[it]?.isFood == false }.toSet(),
                soon = e.eatSoon(today),
            )
        }

private val NOT_FOOD_CATEGORIES = setOf(CategoryNames.SAUCES, CategoryNames.SNACKS, CategoryNames.DRINKS)

private fun DishBook.label(need: String) = need.split('|').mapNotNull { staples[it]?.label }.distinct().joinToString(" or ")
private fun DishBook.sauceLabel(key: String) = staples[key]?.let { s -> s.vi?.let { "${s.label} ($it)" } ?: s.label } ?: key

/**
 * Classic Vietnamese dishes from what's in stock. A dish shows when at least one main ingredient
 * is in, and at least half of them; sauces alone never bring one up. Each stock line fills one need.
 */
fun DishBook.classicIdeas(entries: List<PantryEntry>, today: LocalDate, matcher: StapleMatcher = StapleMatcher(staples)): List<Idea> {
    val stock = stocked(entries, today, matcher)
    if (stock.isEmpty()) return emptyList()
    return dishes.mapNotNull { d ->
        val used = mutableSetOf<Long>()
        fun take(need: String, sauce: Boolean): Stocked? {
            val alts = need.split('|')
            return stock.firstOrNull { s -> s.id !in used && alts.any { it in (if (sauce) s.sauce else s.food) } }?.also { used += it.id }
        }
        val have = mutableListOf<HaveItem>()
        val missing = mutableListOf<String>()
        for (need in d.required) {
            val s = take(need, sauce = false)
            if (s == null) missing += label(need) else have += HaveItem(label(need), s.name, s.soon)
        }
        val mains = have.size
        if (mains == 0 || mains * 2 < d.required.size) return@mapNotNull null
        for (need in d.optional) take(need, sauce = false)?.let { have += HaveItem(label(need), it.name, it.soon) }
        val saucesHave = mutableListOf<HaveItem>()
        val saucesMissing = mutableListOf<String>()
        for (k in d.sauces) {
            val s = take(k, sauce = true)
            if (s == null) saucesMissing += sauceLabel(k) else saucesHave += HaveItem(sauceLabel(k), s.name, s.soon)
        }
        Idea(
            "vi:${d.id}", d.en, d.vi, IdeaKind.Classic, CategoryIcon.entries.firstOrNull { it.name == d.icon },
            have, missing, saucesHave, saucesMissing, d.note, d.source,
        )
    }
}

/** Improvised ideas: a template whose every required slot is in stock. Labelled Improvised, no source. */
fun DishBook.improvisedIdeas(entries: List<PantryEntry>, today: LocalDate, matcher: StapleMatcher = StapleMatcher(staples)): List<Idea> {
    val stock = stocked(entries, today, matcher)
    if (stock.isEmpty()) return emptyList()
    return templates.mapNotNull { t ->
        val used = mutableSetOf<Long>()
        val have = mutableListOf<HaveItem>()
        val sauces = mutableListOf<HaveItem>()
        for (slot in t.slots) {
            val optional = slot.startsWith("?")
            val body = slot.removePrefix("?")
            val hit = if (body == DishBooks.SAUCE_SLOT) {
                stock.firstOrNull { s -> s.id !in used && s.sauce.any { staples[it]?.isSauce == true } }
            } else {
                val alts = body.split('|')
                stock.firstOrNull { s -> s.id !in used && alts.any { it in s.food } }
            }
            if (hit == null) { if (optional) continue else return@mapNotNull null }
            used += hit.id
            if (body == DishBooks.SAUCE_SLOT) sauces += HaveItem("sauce", hit.name, hit.soon)
            else have += HaveItem(label(body), hit.name, hit.soon)
        }
        Idea("imp:${t.id}", t.en, null, IdeaKind.Improvised, null, have, emptyList(), sauces)
    }
}

/** The built-in UK meals as cards (tag Everyday, no source). */
fun MealIdea.toIdea(): Idea = Idea(
    "uk:${recipe.name}", recipe.name, null, IdeaKind.Everyday, recipeIconFor(recipe.name), have, missing,
)

private val ideaOrder = compareByDescending<Idea> { it.soonCount }
    .thenBy { if (it.kind == IdeaKind.Improvised) 1 else 0 }
    .thenBy { it.missing.size }
    .thenBy { it.saucesMissing.size }
    .thenByDescending { it.have.size + it.saucesHave.size }
    .thenBy { it.title }

/** At most this many cards per filter. */
const val IDEAS_ALL = 8
const val IDEAS_ONE_CUISINE = 6
private const val IMPROVISED_MAX = 2

/**
 * The Ideas tab's cards for [cuisine]: Everyday UK meals, Vietnamese classics and improvised ideas
 * (Vietnamese and All only), due-soon first. [book] null (not loaded) = Everyday UK only.
 */
fun ideasFor(entries: List<PantryEntry>, today: LocalDate, book: DishBook?, cuisine: IdeaCuisine): List<Idea> {
    val everyday = if (cuisine == IdeaCuisine.Vietnamese) emptyList() else mealIdeas(entries, today, limit = 100).map { it.toIdea() }
    val viet = if (cuisine == IdeaCuisine.EverydayUk || book == null) emptyList() else {
        val m = StapleMatcher(book.staples)
        book.classicIdeas(entries, today, m) + book.improvisedIdeas(entries, today, m).sortedWith(ideaOrder).take(IMPROVISED_MAX)
    }
    val limit = if (cuisine == IdeaCuisine.All) IDEAS_ALL else IDEAS_ONE_CUISINE
    return (everyday + viet).sortedWith(ideaOrder).take(limit)
}
