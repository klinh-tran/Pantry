package app.mypantry.fridge.domain

/**
 * Room tiles group batches of the same food: one tile per food per zone. Only the picture is
 * grouped; every batch stays its own StockItem with its own date and quantity (Eat soon, the door
 * count and the pantry list still see each batch).
 *
 * Same food = same name and same variant, ignoring case, spacing and punctuation; the brand is
 * ignored ("Milk, Cravendale" and "Milk, Tesco" are one Milk tile; the batch sheet shows each brand).
 */
fun roomGroupKey(name: String, variant: String): String = groupWords(name) + "|" + groupWords(variant)

fun PantryEntry.roomGroupKey(): String = roomGroupKey(product.name, product.variant)

private val notWord = Regex("[^\\p{L}\\p{N}]+")
private fun groupWords(s: String): String = s.lowercase().replace(notWord, " ").trim()

/**
 * Which batch to eat first: one with some left before an empty one, then the earliest date (the
 * saved estimate), batches without a date after those with one, then the oldest added, then the
 * oldest entry (lowest id).
 */
val eatFirstOrder: Comparator<PantryEntry> = compareBy(
    { if (it.stock.qty > 0) 0 else 1 },
    { it.stock.effectiveUseBy() == null },
    { it.stock.effectiveUseBy() },
    { it.stock.addedOn },
    { it.stock.id },
)

/** One zone's batches as tiles: one list per food, each in [eatFirstOrder] (its first batch is the one to eat first). */
fun groupBatches(entries: List<PantryEntry>): List<List<PantryEntry>> =
    entries.groupBy { it.roomGroupKey() }.values.map { it.sortedWith(eatFirstOrder) }

/** Where a group sits: where its first batch in shelf order sits (lowest shelfOrder, then id). */
fun groupAnchor(batches: List<PantryEntry>): PantryEntry = batches.minWith(compareBy({ it.stock.shelfOrder }, { it.stock.id }))

/** A stored batch for the drop maths: its id, shelf order and food ([roomGroupKey]). */
data class PlacedBatch(val id: Long, val order: Long, val key: String)

/**
 * Drops one tile's batches ([ids], all of food [key]: a whole group, or a single batch) into
 * [spec]'s zone, whose stored batches are [batches] (they may include [ids]: a move within the zone).
 * - The zone already has that food (not counting [ids]): they join its tile. They take its order
 *   and nothing else moves (the tiles count stays the same, so no shelf reshuffles).
 * - Otherwise the tile is placed by [planDrop], with each other food counted as ONE item (one tile,
 *   one slot), and every batch of a tile gets its tile's order.
 * One rule for drags, "Move to…" and TalkBack moves. Pure.
 */
fun planGroupDrop(
    spec: RoomGeometry.ZoneSpec, batches: List<PlacedBatch>, ids: Set<Long>, key: String, x: Float? = null, y: Float? = null,
): DropPlan {
    require(ids.isNotEmpty()) { "Nothing to move" }
    val others = batches.filter { it.id !in ids }
    val anchors = others.groupBy { it.key }.mapValues { (_, b) -> b.minWith(compareBy(PlacedBatch::order, PlacedBatch::id)) }
    anchors[key]?.let { anchor ->
        val a = arrangeZone(spec, anchors.values.toList(), PlacedBatch::order, PlacedBatch::id)
        return DropPlan(ids.associateWith { anchor.order }, if (anchor in a.hidden) a.hidden.size else 0)
    }
    val rep = ids.min()
    val plan = planDrop(spec, anchors.values.map { Placed(it.id, it.order) }, rep, x, y)
    val orders = buildMap {
        others.forEach { b -> put(b.id, plan.orders.getValue(anchors.getValue(b.key).id)) }
        ids.forEach { put(it, plan.orders.getValue(rep)) }
    }
    return DropPlan(orders, plan.hiddenWithItem)
}

/**
 * [restoredSpot] with tiles grouped: where the tile of [me] (a line back from Recently deleted, or
 * an undone Delete, with its own old order) shows among [others] in [zone]. Joining a food already
 * there counts as its own spot (no "its old spot was taken" message): it shows in that food's tile.
 */
fun restoredGroupSpot(zone: Zone, me: PlacedBatch, others: List<PlacedBatch>): RestoredSpot {
    val spec = RoomGeometry.spec(zone)
    val rest = others.filter { it.id != me.id }
    val joins = rest.any { it.key == me.key }
    val anchors = (rest + me).groupBy { it.key }.values.map { g -> g.minWith(compareBy(PlacedBatch::order, PlacedBatch::id)) }
    val a = arrangeZone(spec, anchors, PlacedBatch::order, PlacedBatch::id)
    val shelf = a.shelves.indexOfFirst { s -> s.any { it.key == me.key } }
    if (shelf < 0) return RestoredSpot.Hidden(a.hidden.size)
    val wanted = if (joins) shelf else (me.order / SHELF_STRIDE).coerceIn(0L, (spec.shelfTops.size - 1).toLong()).toInt()
    return RestoredSpot.Shelf(shelf, wanted)
}

/**
 * A tile's count badge: a group always shows its total across batches; a single batch shows its
 * quantity only above 1 (as before grouping). Null = no badge.
 */
val RoomTile.badge: String?
    get() = when {
        grouped -> formatQty(total)
        entry.stock.qty > 1.0 -> formatQty(entry.stock.qty)
        else -> null
    }

/**
 * The batch whose picture the tile (and the fridge peek) shows: the first in eat-first order that
 * has an image or photo (a real photo wins over a drawing, whichever batch has it), else the
 * batch to eat first.
 */
val RoomTile.pictureEntry: PantryEntry
    get() = batches.firstOrNull { it.product.officialImageUrl != null || it.stock.userPhotoPath != null } ?: entry
