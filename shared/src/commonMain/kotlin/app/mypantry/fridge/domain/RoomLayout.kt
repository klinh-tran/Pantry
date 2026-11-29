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
        fun contains(px: Float, py: Float) = px >= x && px < right && py >= y && py < bottom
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

    /** Zones as a screen reader goes through them: top to bottom, then left to right. */
    val readingOrder: List<Zone> = zones.sortedWith(compareBy({ it.area.y }, { it.area.x })).map { it.zone }

    /**
     * TalkBack order inside the room: each zone in [readingOrder], its name first, then its door,
     * then its items shelf by shelf, left to right ([slot] null = the zone itself, [door] = its door).
     */
    fun traversal(zone: Zone, slot: Rect? = null, door: Boolean = false): Float {
        val base = readingOrder.indexOf(zone) * 1000f
        return when {
            slot != null -> base + 2f + (slot.y - spec(zone).area.y) + slot.x / 1000f
            door -> base + 1f
            else -> base
        }
    }

    /** The slot for position [index] (0-based) in [zone]: shelves fill left to right, top shelf first. */
    fun slot(zone: Zone, index: Int): Rect {
        val z = spec(zone)
        require(index in 0 until z.capacity) { "No slot $index in ${zone.stored}" }
        return Rect(z.x0 + (index % z.perShelf) * SLOT_W, z.shelfTops[index / z.perShelf], SLOT_W, SLOT_H)
    }

    /** Which edge of a zone a door is hinged on (a drawer: its front, at the bottom). */
    enum class Edge { Left, Right, Bottom }

    /**
     * Where a tap closes an open door: invisible, bigger than the drawn hinge edge, using every bit
     * of free space next to it (out to the room's edge or the next door), never over a tile's slot.
     * The freezer drawer's front has the empty floor below it, so it is at least 48 dp tall down to
     * scale 0.41. The side hinges sit in gaps of 4 to 44 px between the slots and the room edge, so
     * they are as wide as those gaps allow; TalkBack's "Close …" buttons are the accessible way.
     */
    val closeAreas: Map<Pair<Zone, Edge>, Rect> = mapOf(
        (Zone.Cupboard to Edge.Left) to Rect(0f, 76f, 22f, 176f), // room edge … first slot (22)
        (Zone.Cupboard to Edge.Right) to Rect(346f, 76f, 44f, 176f), // last slot (346) … room edge
        (Zone.Fridge to Edge.Left) to Rect(0f, 262f, 24f, 286f), // room edge … first slot (24)
        (Zone.Fridge to Edge.Right) to Rect(186f, 262f, 20f, 286f), // last slot (186) … under-counter door (206)
        (Zone.Freezer to Edge.Bottom) to Rect(14f, 726f, 182f, 118f), // below the bottom shelf's slots, down to the floor
        (Zone.UnderCounter to Edge.Left) to Rect(206f, 462f, 4f, 140f), // its door edge … first slot (210)
        (Zone.UnderCounter to Edge.Right) to Rect(372f, 462f, 18f, 140f), // last slot (372) … room edge
    )

    /**
     * More invisible tap-to-close areas: the empty band above the under-counter's items (76 px, from
     * the counter's lower slots at 446 down to the under-counter shelf at 522), between its two
     * hinge strips. Nothing is drawn; it never overlaps a slot or a [closeAreas] strip.
     */
    val closeBands: Map<Zone, Rect> = mapOf(
        Zone.UnderCounter to Rect(210f, 446f, 162f, 76f),
    )

    /** The zone whose [closeBands] band is under ([x], [y]), if any. */
    fun closeBandAt(x: Float, y: Float): Zone? = closeBands.entries.firstOrNull { it.value.contains(x, y) }?.key

    /** Every slot in the room (for the no-overlap check). */
    fun allSlots(): List<Pair<Zone, Rect>> = zones.flatMap { z -> (0 until z.capacity).map { z.zone to slot(z.zone, it) } }

    /** The shopping bag's bottom edge: the room's button bar goes below it. */
    const val BAG_BOTTOM = 768f

    /**
     * Scale that fits the whole room in [width] x [height] dp, and leaves [bar] dp under the bag's
     * bottom edge for the real-size buttons, so they never cover the bag (the floor strip shrinks with
     * the room; on short screens the room shrinks a little instead).
     */
    fun fitScaleWithBar(width: Float, height: Float, bar: Float): Float =
        if (width <= 0f || height <= bar) 0f else minOf(fitScale(width, height), (height - bar) / BAG_BOTTOM)

    /** Scale that fits the whole room in [width] x [height] (any unit), keeping its shape. */
    fun fitScale(width: Float, height: Float): Float =
        if (width <= 0f || height <= 0f) 0f else minOf(width / WIDTH, height / HEIGHT)
}

/** Setting: the room's first-run "Your kitchen" card was dismissed ("1"). Device-only (never in a backup). */
const val ROOM_COACH_KEY = "roomCoachSeen"

/**
 * Packs items [widths] wide into rows at most [max] wide with [gap] between them, in order (the
 * room's button bar: one row normally, more with large text or a narrow screen). An item wider
 * than [max] gets a row of its own. Indices per row.
 */
fun packRows(widths: List<Int>, max: Int, gap: Int): List<List<Int>> {
    val rows = mutableListOf<MutableList<Int>>()
    var used = 0
    widths.forEachIndexed { i, w ->
        val row = rows.lastOrNull()
        if (row != null && used + gap + w <= max) { row += i; used += gap + w }
        else { rows += mutableListOf(i); used = w }
    }
    return rows
}

/**
 * One tile on a shelf: one food in one zone ([roomGroupKey]). [batches] are its StockItems in
 * [eatFirstOrder]; [entry] is the first of them (the one to eat first), the only one when it's a
 * single batch. [soon]: any batch is due to eat soon.
 */
data class RoomTile(
    val entry: PantryEntry, val zone: Zone, val slot: RoomGeometry.Rect, val soon: Boolean,
    val batches: List<PantryEntry> = listOf(entry),
) {
    val grouped: Boolean get() = batches.size > 1
    /** The badge: everything left across the batches. */
    val total: Double get() = batches.sumOf { it.stock.qty }
    /** Stable per food and zone (a group's batches come and go, its tile stays the same node). */
    val key: String get() = zone.stored + "@" + entry.roomGroupKey()
}

/** The "+N" chip in a full zone's last slot: [hidden] tiles don't fit; [all] is every batch in the zone (for the sheet). */
data class RoomOverflow(val zone: Zone, val slot: RoomGeometry.Rect, val hidden: Int, val all: List<PantryEntry>)

/** [soon]: how many items in the whole room to eat soon (shown on the fridge door). [items]: batches per zone. */
data class RoomLayout(
    val tiles: List<RoomTile>, val overflows: List<RoomOverflow>, val soon: Int = 0, val items: Map<Zone, Int> = emptyMap(),
) {
    fun inZone(zone: Zone) = tiles.filter { it.zone == zone }
    /** How many batches are in [zone] (its label, the bag's badge): every item, not every tile. */
    fun itemCount(zone: Zone) = items[zone] ?: 0
    /** The fridge door's "Inside" peek: the items shown in the fridge, in shelf order, up to 6. */
    fun fridgePeek(): List<PantryEntry> = inZone(Zone.Fridge).take(6).map { it.pictureEntry }
    fun overflow(zone: Zone) = overflows.firstOrNull { it.zone == zone }
}

/** Where an item is: its stored place, else (not placed yet, or an unknown value) its home. */
fun PantryEntry.roomZone(): Zone =
    Zone.fromStored(stock.location) ?: homeFor(product.home, categoryName, product.name, product.variant)

/**
 * Shelf orders: shelf * [SHELF_STRIDE] + position on that shelf. Older orders (0, 1, 2…, from
 * R1) all ask for the top shelf and simply spill down, so they lay out as before.
 */
const val SHELF_STRIDE = 1000L

/** One zone's items as shown: per shelf, left to right, and those behind the "+N" chip. */
data class ZoneArrangement<T>(val shelves: List<List<T>>, val hidden: List<T>)

/**
 * Where each item of one zone shows: in (shelfOrder, id) order, each on the shelf its order asks
 * for, else the next shelf down with room, else the nearest one above. When there are more items
 * than slots ([chip]), the last slot holds the "+N" chip and the rest are [ZoneArrangement.hidden].
 * The one placement rule: the layout, drop targets and renumbering all use it.
 */
fun <T> arrangeZone(
    spec: RoomGeometry.ZoneSpec, items: List<T>, order: (T) -> Long, id: (T) -> Long,
    chip: Boolean = items.size > spec.capacity,
): ZoneArrangement<T> {
    val last = spec.shelfTops.size - 1
    val shelves = List(spec.shelfTops.size) { mutableListOf<T>() }
    val hidden = mutableListOf<T>()
    fun room(s: Int) = shelves[s].size < spec.limit(s, chip)
    for (item in items.sortedWith(compareBy(order, id))) {
        val want = (order(item) / SHELF_STRIDE).coerceIn(0L, last.toLong()).toInt()
        val s = (want..last).firstOrNull(::room) ?: (want - 1 downTo 0).firstOrNull(::room)
        if (s == null) hidden += item else shelves[s] += item
    }
    return ZoneArrangement(shelves, hidden)
}

/** Where a line restored from Recently deleted shows in its zone. */
sealed interface RestoredSpot {
    /** On shelf [index] (0 = top), as asked ([wanted] = the shelf its order asks for). */
    data class Shelf(val index: Int, val wanted: Int) : RestoredSpot
    /** Behind the "+N" chip, with [behind] items there. */
    data class Hidden(val behind: Int) : RestoredSpot
}

/** Where [me] lands among [others] in [zone] under the one placement rule ([arrangeZone]). */
fun restoredSpot(zone: Zone, me: Placed, others: List<Placed>): RestoredSpot {
    val spec = RoomGeometry.spec(zone)
    val a = arrangeZone(spec, others.filter { it.id != me.id } + me, Placed::order, Placed::id)
    val shelf = a.shelves.indexOfFirst { s -> s.any { it.id == me.id } }
    if (shelf < 0) return RestoredSpot.Hidden(a.hidden.size)
    return RestoredSpot.Shelf(shelf, (me.order / SHELF_STRIDE).coerceIn(0L, (spec.shelfTops.size - 1).toLong()).toInt())
}

/** "top shelf", "middle shelf", "bottom shelf" (or just "shelf" when the zone has one). */
fun shelfName(index: Int, shelves: Int): String = when {
    shelves <= 1 -> "shelf"
    index == 0 -> "top shelf"
    index == shelves - 1 -> "bottom shelf"
    shelves == 3 -> "middle shelf"
    else -> "shelf ${index + 1}"
}

/**
 * The snackbar after a restore, only when it didn't go back where it was: "Restored Milk to Fridge,
 * bottom shelf (its old spot was taken)." or "Restored Milk to Fridge (in +3 more)."; else null.
 */
fun restoredText(name: String?, zone: Zone, spot: RestoredSpot): String? {
    val who = name?.takeIf { it.isNotBlank() } ?: "1 item"
    return when (spot) {
        is RestoredSpot.Hidden -> "Restored $who to ${zone.title} (in +${spot.behind} more)."
        is RestoredSpot.Shelf -> if (spot.index == spot.wanted) null
            else "Restored $who to ${zone.title}, ${shelfName(spot.index, RoomGeometry.spec(zone).shelfTops.size)} (its old spot was taken)."
    }
}

/** Free slots on shelf [s]: all of them, except the "+N" chip's place on the last shelf. */
fun RoomGeometry.ZoneSpec.limit(s: Int, chip: Boolean) = perShelf - (if (chip && s == shelfTops.size - 1) 1 else 0)

/** The orders that store [a] exactly as arranged (hidden items after the last shelf's own). */
fun <T> canonicalOrders(a: ZoneArrangement<T>, id: (T) -> Long): Map<Long, Long> = buildMap {
    a.shelves.forEachIndexed { s, row -> row.forEachIndexed { j, t -> put(id(t), clampShelfOrder(s * SHELF_STRIDE + j)) } }
    val last = a.shelves.size - 1
    a.hidden.forEachIndexed { k, t -> put(id(t), clampShelfOrder(last * SHELF_STRIDE + a.shelves[last].size + k)) }
}

/**
 * Places every item: one tile per batch, in its zone, by [arrangeZone]. A zone with more items
 * than slots shows a "+N" chip in its last slot.
 */
fun roomLayout(entries: List<PantryEntry>, today: LocalDate): RoomLayout {
    val tiles = mutableListOf<RoomTile>()
    val overflows = mutableListOf<RoomOverflow>()
    val byZone = entries.groupBy { it.roomZone() }
    for (spec in RoomGeometry.zones) {
        // One tile per food (same name and variant); each tile takes one slot, where its first batch sits.
        val groups = groupBatches(byZone[spec.zone].orEmpty())
        val a = arrangeZone(spec, groups, { groupAnchor(it).stock.shelfOrder }, { groupAnchor(it).stock.id })
        a.shelves.forEachIndexed { s, row ->
            row.forEachIndexed { j, g ->
                tiles += RoomTile(g.first(), spec.zone, RoomGeometry.slot(spec.zone, s * spec.perShelf + j), g.any { it.eatSoon(today) }, g)
            }
        }
        if (a.hidden.isNotEmpty()) {
            overflows += RoomOverflow(spec.zone, RoomGeometry.slot(spec.zone, spec.capacity - 1), a.hidden.size, (a.shelves.flatten() + a.hidden).flatten())
        }
    }
    // The door's count is the whole pantry, like the Eat soon tab (every batch).
    return RoomLayout(tiles, overflows, entries.eatSoonCount(today), byZone.mapValues { it.value.size })
}

/** An item's place for the drop maths: its id and stored shelf order. */
data class Placed(val id: Long, val order: Long)

/** The zone under a point (design px), with the demo's 4 px of slack around each zone; null = none. */
fun zoneAt(x: Float, y: Float): Zone? = RoomGeometry.zones.firstOrNull { z ->
    x >= z.area.x - 4 && x <= z.area.right + 4 && y >= z.area.y - 4 && y <= z.area.bottom + 4
}?.zone

/** A drop worked out: every order to store in the zone, and how many are behind "+N" when the item is one of them (0 = it shows). */
data class DropPlan(val orders: Map<Long, Long>, val hiddenWithItem: Int)

/**
 * Drops item [id] into [spec]'s zone, whose items are [items] (it may be one of them: a move
 * within the zone). At ([x], [y]) in design px: the nearest shelf (by height) with a free slot,
 * at the position under the finger. With no point (Move to…), or no free slot anywhere, it goes
 * at the end, behind "+N" when the zone is past its slots: a full zone never refuses. Pure.
 */
fun planDrop(spec: RoomGeometry.ZoneSpec, items: List<Placed>, id: Long, x: Float? = null, y: Float? = null): DropPlan {
    val others = items.filter { it.id != id }
    val chip = others.size + 1 > spec.capacity
    val a = arrangeZone(spec, others, Placed::order, Placed::id, chip)
    val last = spec.shelfTops.size - 1
    val me = Placed(id, -1)
    val shelves = a.shelves.map { it.toMutableList() }
    val hidden = a.hidden.toMutableList()
    fun room(s: Int) = shelves[s].size < spec.limit(s, chip)
    val shelf = if (x == null || y == null) null else spec.shelfTops.indices
        .sortedBy { kotlin.math.abs(y - (spec.shelfTops[it] + RoomGeometry.SLOT_H / 2)) }
        .firstOrNull(::room)
    if (shelf != null) {
        val at = shelves[shelf].indices.count { j -> spec.x0 + j * RoomGeometry.SLOT_W + RoomGeometry.SLOT_W / 2 < x!! }
        shelves[shelf].add(at, me)
    } else {
        // The end: after the last item on the shelves, else the first free slot, else behind "+N".
        val lastUsed = (last downTo 0).firstOrNull { shelves[it].isNotEmpty() } ?: 0
        val s = (lastUsed..last).firstOrNull(::room) ?: (0..last).firstOrNull(::room)
        if (s != null) shelves[s].add(me) else hidden.add(me)
    }
    return DropPlan(canonicalOrders(ZoneArrangement(shelves, hidden), Placed::id), if (me in hidden) hidden.size else 0)
}

/** A line for "Put away": where it is now (null = not placed) and where it belongs. */
data class PutAwayLine(val id: Long, val zone: Zone?, val order: Long, val home: Zone)

/** "Put away" worked out: how many items change zone, and every line to rewrite (zone, order). */
data class PutAwayPlan(val moved: Int, val places: Map<Long, Pair<Zone, Long>>)

/**
 * "Put away": every item goes to its home. Items already there keep their order and the
 * newcomers join at the end of each zone (by their old order, then id). Nothing to move: 0, no places.
 */
fun planPutAway(lines: List<PutAwayLine>): PutAwayPlan {
    val moving = lines.filter { it.zone != it.home }
    if (moving.isEmpty()) return PutAwayPlan(0, emptyMap())
    val places = mutableMapOf<Long, Pair<Zone, Long>>()
    for (spec in RoomGeometry.zones) {
        val incoming = moving.filter { it.home == spec.zone }.sortedWith(compareBy({ it.order }, { it.id }))
        if (incoming.isEmpty()) continue
        val staying = lines.filter { it.zone == spec.zone && it.home == spec.zone }
        val before = arrangeZone(spec, staying, { it.order }, { it.id })
        // Rank decides: the staying items as shown, then the newcomers.
        val ranked = (before.shelves.flatten() + before.hidden + incoming).mapIndexed { i, l -> Placed(l.id, i.toLong()) }
        val a = arrangeZone(spec, ranked, Placed::order, Placed::id)
        val old = staying.associate { it.id to it.order }
        canonicalOrders(a, Placed::id).forEach { (id, order) -> if (old[id] != order) places[id] = spec.zone to order }
    }
    return PutAwayPlan(moving.size, places)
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
