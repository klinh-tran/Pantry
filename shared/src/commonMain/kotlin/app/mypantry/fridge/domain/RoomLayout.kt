package app.mypantry.fridge.domain

import kotlinx.datetime.LocalDate

/**
 * The kitchen room's layout, in the demo's 390 x 844 design space (docs/demo/room/RoomView.dc.html).
 * Pure: the screen scales it to fit; tests check placement, capacity and hit areas here.
 */
object RoomGeometry {
    const val WIDTH = 390f
    const val HEIGHT = 844f
    /** A tile's slot (its whole hit area): slots on a shelf are exactly this far apart, so they never overlap. */
    const val SLOT_W = 54f
    const val SLOT_H = 70f

    data class Rect(val x: Float, val y: Float, val w: Float, val h: Float) {
        val right get() = x + w
        val bottom get() = y + h
        fun overlaps(o: Rect) = x < o.right && o.x < right && y < o.bottom && o.y < bottom
    }

    /** A zone: its area, where the first slot starts, how many per shelf, and each shelf's top. */
    data class ZoneSpec(val zone: Zone, val area: Rect, val x0: Float, val perShelf: Int, val shelfTops: List<Float>) {
        val capacity get() = perShelf * shelfTops.size
    }

    val zones: List<ZoneSpec> = listOf(
        ZoneSpec(Zone.Cupboard, Rect(14f, 76f, 362f, 176f), 22f, 6, listOf(88f, 166f)),
        ZoneSpec(Zone.Fridge, Rect(24f, 272f, 162f, 272f), 24f, 3, listOf(282f, 370f, 458f)),
        ZoneSpec(Zone.Freezer, Rect(24f, 556f, 162f, 196f), 24f, 3, listOf(562f, 656f)),
        ZoneSpec(Zone.Counter, Rect(206f, 280f, 170f, 174f), 210f, 3, listOf(290f, 376f)),
        ZoneSpec(Zone.UnderCounter, Rect(206f, 466f, 170f, 134f), 210f, 3, listOf(522f)),
        ZoneSpec(Zone.Bag, Rect(208f, 644f, 166f, 124f), 212f, 3, listOf(672f)),
    )

    fun spec(zone: Zone): ZoneSpec = zones.first { it.zone == zone }

    /** The slot for position [index] (0-based) in [zone]: shelves fill left to right, top shelf first. */
    fun slot(zone: Zone, index: Int): Rect {
        val z = spec(zone)
        require(index in 0 until z.capacity) { "No slot $index in ${zone.stored}" }
        return Rect(z.x0 + (index % z.perShelf) * SLOT_W, z.shelfTops[index / z.perShelf], SLOT_W, SLOT_H)
    }

    /** Every slot in the room (for the no-overlap check). */
    fun allSlots(): List<Pair<Zone, Rect>> = zones.flatMap { z -> (0 until z.capacity).map { z.zone to slot(z.zone, it) } }

    /** Scale that fits the whole room in [width] x [height] (any unit), keeping its shape. */
    fun fitScale(width: Float, height: Float): Float =
        if (width <= 0f || height <= 0f) 0f else minOf(width / WIDTH, height / HEIGHT)
}

/** One item tile on a shelf (one per batch: a StockItem). */
data class RoomTile(val entry: PantryEntry, val zone: Zone, val slot: RoomGeometry.Rect, val soon: Boolean)

/** The "+N" chip in a full zone's last slot: [hidden] items don't fit; [all] is everything in the zone (for the sheet). */
data class RoomOverflow(val zone: Zone, val slot: RoomGeometry.Rect, val hidden: Int, val all: List<PantryEntry>)

/** [soon]: how many items in the whole room to eat soon (shown on the fridge door). */
data class RoomLayout(val tiles: List<RoomTile>, val overflows: List<RoomOverflow>, val soon: Int = 0) {
    fun inZone(zone: Zone) = tiles.filter { it.zone == zone }
    fun overflow(zone: Zone) = overflows.firstOrNull { it.zone == zone }
}

/** Where an item is: its stored place, else (not placed yet, or an unknown value) its home. */
fun PantryEntry.roomZone(): Zone =
    Zone.fromStored(stock.location) ?: homeFor(product.home, categoryName, product.name, product.variant)

/** Eat soon: the same rule as the mascot and Eat soon tab (2 days or less, still some left). */
fun PantryEntry.eatSoon(today: LocalDate): Boolean = stock.qty > 0 && (stock.daysLeft(today) ?: Int.MAX_VALUE) <= 2

/**
 * Places every item: one tile per batch, in its zone, in (shelfOrder, id) order. A zone with more
 * items than slots shows the first (capacity - 1) and a "+N" chip in the last slot.
 */
fun roomLayout(entries: List<PantryEntry>, today: LocalDate): RoomLayout {
    val tiles = mutableListOf<RoomTile>()
    val overflows = mutableListOf<RoomOverflow>()
    val byZone = entries.groupBy { it.roomZone() }
    for (spec in RoomGeometry.zones) {
        val items = byZone[spec.zone].orEmpty().sortedWith(compareBy({ it.stock.shelfOrder }, { it.stock.id }))
        val shown = if (items.size > spec.capacity) spec.capacity - 1 else items.size
        items.take(shown).forEachIndexed { i, e -> tiles += RoomTile(e, spec.zone, RoomGeometry.slot(spec.zone, i), e.eatSoon(today)) }
        if (items.size > spec.capacity) {
            overflows += RoomOverflow(spec.zone, RoomGeometry.slot(spec.zone, spec.capacity - 1), items.size - shown, items)
        }
    }
    return RoomLayout(tiles, overflows, entries.count { it.eatSoon(today) })
}

/** Drawn food pictures for tiles (ui/room/RoomArt.kt), ported from the demo. */
enum class FoodIcon {
    Chicken, Milk, Eggs, Carrots, Noodles, Rice, Beans, Peas, IceCream, Bread, Bananas, Apples, Yoghurt, Pasta, Sausages, Potato, Onion,
}

private val iconWords: List<Pair<List<String>, FoodIcon>> = listOf(
    FoodIcon.Chicken to "chicken, turkey, duck, drumstick, poultry",
    FoodIcon.Milk to "milk, oat milk, buttermilk, cream",
    FoodIcon.Eggs to "egg",
    FoodIcon.Carrots to "carrot, parsnip",
    FoodIcon.Noodles to "noodle, ramen, udon",
    FoodIcon.Rice to "rice, couscous, quinoa",
    FoodIcon.Beans to "bean, baked beans, soup, chickpea, lentil, tin, tinned, can, canned",
    FoodIcon.Peas to "pea, sweetcorn, edamame, mixed veg",
    FoodIcon.IceCream to "ice cream, gelato, sorbet, ice lolly",
    FoodIcon.Bread to "bread, loaf, sourdough, baguette, roll, bagel, croissant, crumpet, bun, brioche",
    FoodIcon.Bananas to "banana, plantain",
    FoodIcon.Apples to "apple, pear",
    FoodIcon.Yoghurt to "yoghurt, yogurt, skyr, kefir, fromage frais",
    FoodIcon.Pasta to "pasta, spaghetti, penne, fusilli, macaroni, lasagne, tagliatelle",
    FoodIcon.Sausages to "sausage, hot dog, frankfurter, chorizo",
    FoodIcon.Potato to "potato, sweet potato",
    FoodIcon.Onion to "onion, shallot, garlic",
).flatMap { (icon, words) -> words.split(',').map { FoodWords.tokens(it) to icon } }

/**
 * The drawn picture for a food name, or null (then the category emoji). The match ending last
 * wins (the head noun: "chicken noodles" → noodles), then the longest ("ice cream" over "cream").
 */
fun foodIconFor(name: String): FoodIcon? {
    val forms = FoodWords.tokens(name).map(FoodWords::forms)
    var best: Pair<Int, Int>? = null
    var icon: FoodIcon? = null
    for ((phrase, i) in iconWords) {
        val end = FoodWords.endOfForms(forms, phrase)
        if (end < 0) continue
        val b = best
        if (b == null || end > b.first || (end == b.first && phrase.size > b.second)) { best = end to phrase.size; icon = i }
    }
    return icon
}
