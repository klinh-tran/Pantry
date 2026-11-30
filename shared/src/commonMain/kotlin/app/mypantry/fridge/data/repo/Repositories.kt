package app.mypantry.fridge.data.repo

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import app.mypantry.fridge.data.db.SeedCategories
import app.mypantry.fridge.db.Category
import app.mypantry.fridge.db.PantryDatabase
import app.mypantry.fridge.db.Product
import app.mypantry.fridge.db.StockItem
import app.mypantry.fridge.domain.BIN_DAYS
import app.mypantry.fridge.domain.DAY_MS
import app.mypantry.fridge.domain.MAX_USE_BY_DAYS
import app.mypantry.fridge.domain.PantryEntry
import app.mypantry.fridge.domain.Streak
import app.mypantry.fridge.domain.FieldLimits
import app.mypantry.fridge.domain.ImageLinks
import app.mypantry.fridge.domain.SafeText
import app.mypantry.fridge.domain.SaveResult
import app.mypantry.fridge.domain.MAX_SHELF_ORDER
import app.mypantry.fridge.domain.PlacedBatch
import app.mypantry.fridge.domain.planGroupDrop
import app.mypantry.fridge.domain.roomGroupKey
import app.mypantry.fridge.domain.Zone
import app.mypantry.fridge.domain.homeFor
import app.mypantry.fridge.domain.RestoredSpot
import app.mypantry.fridge.domain.restoredGroupSpot
import app.mypantry.fridge.domain.PutAwayLine
import app.mypantry.fridge.domain.PutAwayPlan
import app.mypantry.fridge.domain.RoomGeometry
import app.mypantry.fridge.domain.clampShelfOrder
import app.mypantry.fridge.domain.planPutAway
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate
import kotlin.coroutines.CoroutineContext

class CategoryRepo(private val db: PantryDatabase, private val ctx: CoroutineContext = Dispatchers.IO) {
    private val q get() = db.categoryQueries

    /**
     * Inserts the default categories on first run, and adds any built-in category an older version
     * or an older backup didn't have (Sauces) by [ensureBuiltIns]. Safe to call on every launch.
     */
    fun seedIfEmpty() = db.transaction {
        if (q.count().executeAsOne() == 0L) {
            SeedCategories.forEachIndexed { i, c -> q.insert(c.name, c.emoji, i.toLong()) }
        } else {
            ensureBuiltIns()
        }
    }

    /**
     * Adds each built-in category missing by name (any case) straight after the built-in before it
     * (Sauces after Cupboard), moving the later ones down one place. Nothing else changes: no item
     * moves category. One transaction; returns how many were added.
     */
    fun ensureBuiltIns(): Int = db.transactionWithResult {
        var added = 0
        SeedCategories.forEachIndexed { i, seed ->
            val have = q.selectAll().executeAsList()
            if (have.any { it.name.trim().equals(seed.name, ignoreCase = true) }) return@forEachIndexed
            val before = SeedCategories.take(i).asReversed()
                .firstNotNullOfOrNull { b -> have.firstOrNull { it.name.trim().equals(b.name, ignoreCase = true) } }
            val after = before?.sortOrder ?: -1L
            q.shiftAfter(after)
            q.insert(seed.name, seed.emoji, after + 1)
            added++
        }
        added
    }

    fun all(): List<Category> = q.selectAll().executeAsList()
    fun observeAll(): Flow<List<Category>> = q.selectAll().asFlow().mapToList(ctx)
}

class ProductRepo(private val db: PantryDatabase) {
    private val q get() = db.productQueries

    fun insert(
        name: String, categoryId: Long, brand: String = "", variant: String = "",
        barcode: String? = null, officialImageUrl: String? = null,
    ): Long {
        val (n, b, v) = Triple(tidy(name), tidy(brand), tidy(variant))
        requireProduct(n, b, v, barcode, officialImageUrl)
        return db.transactionWithResult {
            q.insert(n, b, v, barcode, categoryId, officialImageUrl)
            q.lastInsertRowId().executeAsOne()
        }
    }

    fun update(p: Product) {
        val (n, b, v) = Triple(tidy(p.name), tidy(p.brand), tidy(p.variant))
        requireProduct(n, b, v, p.barcode, p.officialImageUrl)
        q.update(n, b, v, p.barcode, p.categoryId, p.officialImageUrl, p.id)
    }

    fun byId(id: Long): Product? = q.selectById(id).executeAsOneOrNull()

    /** Remembers where the user keeps this product (null = forget, use the suggestion). The bag is never a home. */
    fun setHome(id: Long, home: Zone?) {
        require(home != Zone.Bag) { "The shopping bag isn't a home" }
        q.setHome(home?.stored, id)
    }

    /**
     * Same name + brand + variant (case-insensitive) reuses the product; otherwise a new one.
     * The user's chosen category wins, so a reused product moves if they picked a different one. */
    fun findOrCreate(name: String, categoryId: Long, brand: String = "", variant: String = ""): Long =
        db.transactionWithResult {
            requireProduct(tidy(name), tidy(brand), tidy(variant), null)
            val existing = q.selectByIdentity(tidy(name), tidy(brand), tidy(variant)).executeAsOneOrNull()
            when {
                existing == null -> insert(name, categoryId, brand, variant)
                existing.categoryId != categoryId -> { update(existing.copy(categoryId = categoryId)); existing.id }
                else -> existing.id
            }
        }
    fun byBarcode(barcode: String): Product? = q.selectByBarcode(barcode).executeAsOneOrNull()

    /**
     * Moves [productIds] (all their stock lines) to [categoryId] in one transaction. Returns each moved
     * product's previous category (for Undo); gone products and ones already there are skipped.
     */
    fun moveToCategory(productIds: Collection<Long>, categoryId: Long): Map<Long, Long> = db.transactionWithResult {
        require(db.categoryQueries.selectAll().executeAsList().any { it.id == categoryId }) { "unknown category" }
        val before = mutableMapOf<Long, Long>()
        for (id in productIds.distinct()) {
            val p = q.selectById(id).executeAsOneOrNull() ?: continue
            if (p.categoryId == categoryId) continue
            before[id] = p.categoryId
            q.setCategory(categoryId, id)
        }
        before
    }

    /**
     * Undo of [moveToCategory]: puts each product back in its previous category, but only if it is
     * still in [movedTo] and the old category still exists (anything changed since is left alone).
     * One transaction; returns how many went back.
     */
    fun restoreCategories(previous: Map<Long, Long>, movedTo: Long): Int = db.transactionWithResult {
        val cats = db.categoryQueries.selectAll().executeAsList().map { it.id }.toSet()
        var n = 0
        for ((id, old) in previous) {
            val p = q.selectById(id).executeAsOneOrNull() ?: continue
            if (p.categoryId != movedTo || old !in cats) continue
            q.setCategory(old, id)
            n++
        }
        n
    }

    /**
     * Gives [pid] this barcode. A barcode another product already has stays where it is: with
     * [strict] that's an error the user sees (they typed it), otherwise it's skipped (a scan line
     * the user renamed). Without [replace], a product that already has a barcode keeps it.
     * Never hits the database's unique rule, so it can't crash.
     */
    fun setBarcode(pid: Long, barcode: String?, strict: Boolean, replace: Boolean = true) = db.transaction {
        val p = byId(pid) ?: return@transaction
        val code = barcode?.trim()?.ifEmpty { null }
        if (code == p.barcode || (!replace && p.barcode != null)) return@transaction
        if (code != null) {
            val owner = byBarcode(code)
            if (owner != null && owner.id != pid) {
                require(!strict) { "That barcode is already on ${owner.name}" }
                return@transaction
            }
        }
        update(p.copy(barcode = code))
    }

    /**
     * A scanned [barcode] saved on [pid]. When another product holds it, the user corrected the
     * scanned line ("Not this product?", or a typed name): the barcode moves to [pid] (taken off the
     * other one, replacing any barcode [pid] had), so the next scan finds what they saved. Otherwise
     * the usual rule: set only when [pid] has no barcode yet. One transaction; the unique rule holds.
     */
    fun claimBarcode(pid: Long, barcode: String?) = db.transaction {
        val code = barcode?.trim()?.ifEmpty { null } ?: return@transaction
        val p = byId(pid) ?: return@transaction
        if (p.barcode == code) return@transaction
        val owner = byBarcode(code)
        if (owner == null) {
            if (p.barcode == null) update(p.copy(barcode = code))
            return@transaction
        }
        update(owner.copy(barcode = null))
        update(p.copy(barcode = code))
    }

    /** Fills in the official image when the product has none (images only from Open Food Facts). */
    fun fillImage(pid: Long, imageUrl: String?) {
        if (imageUrl == null || !ImageLinks.isAllowed(imageUrl)) return
        val p = byId(pid) ?: return
        if (p.officialImageUrl == null) update(p.copy(officialImageUrl = imageUrl))
    }
    fun search(query: String): List<Product> = q.search(query.trim()).executeAsList()
    fun delete(id: Long) = q.delete(id)

    /** Remember that a receipt line means this product (learns from user corrections). */
    fun learnAlias(rawText: String, productId: Long) =
        db.receiptAliasQueries.upsert(normaliseAlias(rawText), productId)

    fun productForAlias(rawText: String): Long? =
        db.receiptAliasQueries.productIdFor(normaliseAlias(rawText)).executeAsOneOrNull()
}

/** One confirmed line from the Add review screen. */
data class NewStock(
    val name: String, val categoryId: Long, val brand: String = "", val variant: String = "",
    val qty: Double = 1.0, val useByDays: Long? = null, val photoPath: String? = null,
    /** From a scan or typed: put on the product when it has none (moved off another product only with [claimBarcode]). */
    val barcode: String? = null, val imageUrl: String? = null,
    /** ReceiptAlias key to learn for this line (a corrected receipt line), or null. */
    val aliasRaw: String? = null,
    /** Show the user's photo instead of the Open Food Facts image (only matters when there are both). */
    val showOwnPhoto: Boolean = false,
    /** A use-by date the user typed (then [useByDays] is null). */
    val useByDate: LocalDate? = null,
    /**
     * The line was scanned in this Add flow: the barcode goes to the product being saved, taken off
     * any other product (the user's correction of a wrong record wins next time).
     */
    val claimBarcode: Boolean = false,
)

/** Typed, scanned and restored text: no control or bidi characters, trimmed. */
internal fun tidy(s: String): String = SafeText.line(s).trim()

private fun requireName(name: String) = require(name.isNotBlank()) { "Product name must not be blank" }

/** Same limits as the backup check, so whatever is saved can be restored. */
private fun requireProduct(name: String, brand: String, variant: String, barcode: String?, imageUrl: String? = null) {
    require(imageUrl == null || ImageLinks.isAllowed(imageUrl)) { "Images can only come from Open Food Facts (https)" }
    requireName(name)
    require(listOf(name, brand, variant).all { it.trim().length <= FieldLimits.TEXT }) { "Name, brand and flavour must be ${FieldLimits.TEXT} characters or fewer" }
    require((barcode?.length ?: 0) <= FieldLimits.BARCODE) { "Barcode too long" }
}

/**
 * A quantity the user set: at most [app.mypantry.fridge.domain.MAX_QTY], except that a bigger one
 * already stored ([before], from an old backup) may stay as it is or come down.
 */
private fun requireTypedQty(qty: Double, before: Double? = null) =
    require(qty <= app.mypantry.fridge.domain.MAX_QTY || (before != null && qty <= before)) { "Quantity must be 999 or fewer" }

private fun requireStock(qty: Double, useByDays: Long?, unit: String? = null, note: String = "") {
    require(qty.isFinite() && qty >= 0) { "Quantity must not be negative" }
    require((unit?.length ?: 0) <= FieldLimits.UNIT) { "Unit too long" }
    require(note.length <= FieldLimits.NOTE) { "Note too long" }
    require(useByDays == null || useByDays >= 0) { "Use-by days must not be negative" }
    require(useByDays == null || useByDays <= MAX_USE_BY_DAYS) { "Use-by days must be at most $MAX_USE_BY_DAYS" }
}

internal fun normaliseAlias(raw: String) = SafeText.line(raw).trim().lowercase().replace(Regex("\\s+"), " ")

/** A used-up line and the streak and saved count before it, so "Undo" can put everything back. */
/** Where a line was (for undo). */
data class LinePlace(val id: Long, val location: String?, val order: Long)
/** A product's remembered home before a move (null = none). */
data class HomeWas(val productId: Long, val home: String?)
/** Where "Put away" / "Reset room" left each line it moved. */
private fun PutAwayPlan.afterPlaces() = places.map { (k, p) -> LinePlace(k, p.first.stored, p.second) }

/**
 * Everything a move or "Put away" changed, to put back: [lines] and [homes] as they were before,
 * [after] and [homesAfter] as the action left them. Undo only goes ahead while the data still
 * matches [after] / [homesAfter], so it never puts back stale places over a later change.
 */
data class PlacesSnapshot(
    val lines: List<LinePlace>,
    val homes: List<HomeWas>,
    val after: List<LinePlace> = emptyList(),
    val homesAfter: List<HomeWas> = emptyList(),
)

sealed interface MoveResult {
    /** Moved; [hiddenWithItem] > 0 when it went behind the zone's "+N" (that many there). */
    data class Moved(val snapshot: PlacesSnapshot, val hiddenWithItem: Int) : MoveResult
    data object Unchanged : MoveResult
    data object Gone : MoveResult
}

data class PutAwayResult(val snapshot: PlacesSnapshot, val moved: Int)

/** A line back from the bin: its room [zone] and where it shows there ([spot]); nulls when it had no place. */
data class Restored(val name: String?, val zone: Zone?, val spot: RestoredSpot?)

data class UsedUp(val line: StockItem, val streakBefore: String?, val savedBefore: String?, val streak: Streak)

/** A quantity change as stored: the amount before and after (never below 0). */
data class QtyChange(val before: Double, val after: Double) {
    /** The minus took it from above 0 to 0: ask "Used up?". */
    val reachedZero: Boolean get() = before > 0 && after <= 0
}

class StockRepo(private val db: PantryDatabase, private val ctx: CoroutineContext = Dispatchers.IO) {
    private val q get() = db.stockItemQueries

    fun add(
        productId: Long, addedOn: LocalDate, qty: Double = 1.0, unit: String? = null,
        useByDays: Long? = null, useByDate: LocalDate? = null,
        userPhotoPath: String? = null, note: String = "", showOwnPhoto: Boolean = false,
        location: Zone? = Zone.NEW_ITEMS, shelfOrder: Long? = null,
        /** Set by the user (not restored from a backup): the quantity is at most 999. */
        typed: Boolean = false,
    ): Long {
        val u = unit?.let(::tidy)?.ifEmpty { null }
        val n = SafeText.multiline(note)
        requireStock(qty, useByDays, u, n)
        require(shelfOrder == null || shelfOrder in 0..MAX_SHELF_ORDER) { "Shelf order out of range" }
        if (typed) requireTypedQty(qty)
        return db.transactionWithResult {
            // New items go to the end of their zone; null location = placed later by [placeUnplaced].
            val order = shelfOrder ?: location?.let(::nextShelfOrder) ?: 0L
            q.insert(productId, qty, u, addedOn, useByDays, useByDate, userPhotoPath, n, showOwnPhoto, location?.stored, order)
            db.productQueries.lastInsertRowId().executeAsOne()
        }
    }

    private fun nextShelfOrder(zone: Zone): Long = q.nextShelfOrder(zone.stored).executeAsOne().coerceAtMost(MAX_SHELF_ORDER)

    /**
     * The user moved an item: it goes to [zone] (at [shelfOrder], else the end), and the product
     * remembers [zone] as its home so "Put away" sends it there next time (not for the bag).
     * False if the item is gone. One transaction.
     */
    fun moveTo(id: Long, zone: Zone, shelfOrder: Long? = null, products: ProductRepo): Boolean = db.transactionWithResult {
        require(shelfOrder == null || shelfOrder in 0..MAX_SHELF_ORDER) { "Shelf order out of range" }
        val line = q.selectById(id).executeAsOneOrNull() ?: return@transactionWithResult false
        q.place(zone.stored, shelfOrder ?: nextShelfOrder(zone), id)
        if (zone != Zone.Bag) products.setHome(line.productId, zone)
        true
    }

    /** [moveBatchesToSpot] for one batch (the edit sheet's "Move to…", a single batch in the batch sheet). */
    fun moveToSpot(id: Long, zone: Zone, products: ProductRepo, x: Float? = null, y: Float? = null): MoveResult =
        moveBatchesToSpot(listOf(id), zone, products, x, y)

    /**
     * The user dropped a tile in [zone] at ([x], [y]) in room design px, or chose "Move to…" (no
     * point: the end of the zone). [ids] are the tile's batches (one food), which all move together.
     * Uses [planGroupDrop] on the zone as stored (each food one tile, as the room shows it); a full
     * zone takes it behind "+N", and a zone that already has this food takes it into that tile.
     * Renumbers the zone's orders and remembers [zone] as the home of each product moved (never the
     * bag). One transaction, so one Undo.
     */
    fun moveBatchesToSpot(ids: List<Long>, zone: Zone, products: ProductRepo, x: Float? = null, y: Float? = null): MoveResult = db.transactionWithResult {
        val lines = ids.distinct().mapNotNull { q.selectById(it).executeAsOneOrNull() }
        if (lines.isEmpty()) return@transactionWithResult MoveResult.Gone
        val moving = lines.associateBy { it.id }
        val rows = q.inZone(zone.stored).executeAsList()
        val key = products.byId(lines.first().productId)?.let { roomGroupKey(it.name, it.variant) } ?: "#${lines.first().productId}"
        val plan = planGroupDrop(
            RoomGeometry.spec(zone), rows.map { PlacedBatch(it.id, it.shelfOrder, roomGroupKey(it.name, it.variant)) },
            moving.keys, key, x, y,
        )
        val current = rows.associate { it.id to it.shelfOrder }
        val changed = plan.orders.filter { (k, v) -> moving[k]?.let { it.location != zone.stored } == true || current[k] != v }
        if (changed.isEmpty()) return@transactionWithResult MoveResult.Unchanged
        val before = changed.keys.mapNotNull { k ->
            (moving[k] ?: q.selectById(k).executeAsOneOrNull())?.let { LinePlace(it.id, it.location, it.shelfOrder) }
        }
        changed.forEach { (k, order) -> q.place(zone.stored, order, k) }
        val homes = if (zone == Zone.Bag) emptyList() else lines.map { it.productId }.distinct().mapNotNull { pid ->
            products.byId(pid)?.takeIf { it.home != zone.stored }?.let { p ->
                products.setHome(p.id, zone)
                HomeWas(p.id, p.home)
            }
        }
        val after = changed.map { (k, order) -> LinePlace(k, zone.stored, order) }
        val homesAfter = homes.map { HomeWas(it.productId, zone.stored) }
        MoveResult.Moved(PlacesSnapshot(before, homes, after, homesAfter), plan.hiddenWithItem)
    }

    /**
     * "Put away": every item to its product's remembered home, else its suggested home, joining
     * the end of that zone. Doesn't change any remembered home (a suggestion isn't the user's
     * choice). Null when everything is already in its place. One transaction.
     */
    fun putAway(): PutAwayResult? = db.transactionWithResult {
        val rows = q.allPlaces().executeAsList()
        val plan = planPutAway(rows.map { PutAwayLine(it.id, Zone.fromStored(it.location), it.shelfOrder, homeFor(it.home, it.categoryName, it.name, it.variant)) })
        if (plan.moved == 0) return@transactionWithResult null
        val byId = rows.associateBy { it.id }
        val before = plan.places.keys.mapNotNull { k -> byId[k]?.let { LinePlace(it.id, it.location, it.shelfOrder) } }
        plan.places.forEach { (k, p) -> q.place(p.first.stored, p.second, k) }
        PutAwayResult(PlacesSnapshot(before, emptyList(), plan.afterPlaces()), plan.moved)
    }

    /**
     * "Reset room": forgets every remembered home and sends every item to its suggested home
     * (never the bag), joining the end of that zone. Null when nothing would change (no remembered
     * homes and everything already there). One transaction; the snapshot undoes all of it.
     */
    fun resetRoom(): PutAwayResult? = db.transactionWithResult {
        val rows = q.allPlaces().executeAsList()
        val homes = db.productQueries.withHome().executeAsList()
        val plan = planPutAway(rows.map { PutAwayLine(it.id, Zone.fromStored(it.location), it.shelfOrder, homeFor(null, it.categoryName, it.name, it.variant)) })
        if (plan.moved == 0 && homes.isEmpty()) return@transactionWithResult null
        val byId = rows.associateBy { it.id }
        val before = plan.places.keys.mapNotNull { k -> byId[k]?.let { LinePlace(it.id, it.location, it.shelfOrder) } }
        plan.places.forEach { (k, p) -> q.place(p.first.stored, p.second, k) }
        db.productQueries.clearHomes()
        PutAwayResult(
            PlacesSnapshot(before, homes.map { HomeWas(it.id, it.home) }, plan.afterPlaces(), homes.map { HomeWas(it.id, null) }),
            plan.moved,
        )
    }

    /**
     * Undo for a move, "Put away" or "Reset room": every line back where it was, and the remembered
     * home as it was. Gone lines are skipped. False (and nothing changed) when anything the action
     * touched has changed since, e.g. a later move saved first: putting it back would be stale.
     */
    fun restorePlaces(s: PlacesSnapshot, products: ProductRepo): Boolean = db.transactionWithResult {
        val stale = s.after.any { a -> q.selectById(a.id).executeAsOneOrNull()?.let { it.location != a.location || it.shelfOrder != a.order } == true } ||
            s.homesAfter.any { h -> products.byId(h.productId)?.let { it.home != h.home } == true }
        if (stale) return@transactionWithResult false
        s.lines.forEach { l -> if (q.selectById(l.id).executeAsOneOrNull() != null) q.place(l.location, clampShelfOrder(l.order), l.id) }
        s.homes.forEach { h -> if (products.byId(h.productId) != null) products.setHome(h.productId, Zone.fromStored(h.home)?.takeIf { it != Zone.Bag }) }
        true
    }

    /**
     * Stores a home for every item that has none (after the schema 4 migration, or a backup made
     * before room mode): the product's remembered home, else its suggested home, at the end of that
     * zone. One transaction, so an app killed half-way leaves nothing half-done; running it again
     * only touches items still unplaced. Returns how many were placed.
     */
    fun placeUnplaced(): Int = db.transactionWithResult {
        val rows = q.unplaced().executeAsList()
        rows.forEach { r ->
            val zone = homeFor(r.home, r.categoryName, r.name, r.variant)
            q.place(zone.stored, nextShelfOrder(zone), r.id)
        }
        rows.size
    }

    fun update(s: StockItem) {
        val u = s.unit?.let(::tidy)?.ifEmpty { null }
        val n = SafeText.multiline(s.note)
        requireStock(s.qty, s.useByDays, u, n)
        requireTypedQty(s.qty, before = q.selectById(s.id).executeAsOneOrNull()?.qty) // an old big value may stay
        q.update(s.productId, s.qty, u, s.useByDays, s.useByDate, s.userPhotoPath, n, s.showOwnPhoto, s.id)
    }

    /** Atomic +/- for the steppers: computed in SQL so fast taps can't be lost; never below zero. */
    fun adjustQty(id: Long, delta: Double) = q.adjustQty(delta, id)

    /**
     * [adjustQty] that says what the stored amount was before and after, read in the same
     * transaction, so "Used up?" is decided on the real amount, never the one on screen (quick
     * double taps). Null (nothing changed) if the line is gone or in the bin.
     */
    fun adjustQtyReporting(id: Long, delta: Double): QtyChange? = db.transactionWithResult {
        val before = q.selectById(id).executeAsOneOrNull()?.takeIf { it.deletedAt == null }?.qty ?: return@transactionWithResult null
        q.adjustQty(delta, id)
        QtyChange(before, q.selectById(id).executeAsOne().qty)
    }

    /** Stepper; never goes below zero. Removing the item is an explicit "Use up". */
    fun setQty(id: Long, qty: Double) = q.updateQty(qty.coerceAtLeast(0.0), id)

    fun useUp(id: Long) = q.delete(id)

    /**
     * "Use up" plus the streak, in one transaction. Returns the new streak, or null (and nothing
     * changes) if the item was already gone, so a double tap can't bump the streak twice.
     */
    fun useUpWithStreak(id: Long, today: LocalDate, settings: SettingsRepo): Streak? = db.transactionWithResult {
        // Gone, or already in the bin (a stale tap): nothing happens, so there is nothing to undo either.
        if (q.selectById(id).executeAsOneOrNull()?.takeIf { it.deletedAt == null } == null) return@transactionWithResult null
        q.delete(id)
        val next = Streak.fromStored(settings.get(Streak.KEY)).record(today)
        settings.put(Streak.KEY, next.stored)
        settings.put(Streak.SAVED_KEY, (Streak.savedFromStored(settings.get(Streak.SAVED_KEY)) + 1).toString())
        next
    }

    /**
     * [useUpWithStreak], keeping what's needed to undo it: the whole line and the streak and saved
     * count as they were. Null (nothing changed) if the item was already gone.
     */
    fun useUpWithUndo(id: Long, today: LocalDate, settings: SettingsRepo): UsedUp? = db.transactionWithResult {
        val line = q.selectById(id).executeAsOneOrNull() ?: return@transactionWithResult null
        val streakBefore = settings.get(Streak.KEY)
        val savedBefore = settings.get(Streak.SAVED_KEY)
        val next = useUpWithStreak(id, today, settings) ?: return@transactionWithResult null
        UsedUp(line, streakBefore, savedBefore, next)
    }

    /**
     * Undo: puts the line back exactly as it was (same id, quantity, unit, dates, note, photo and
     * photo choice; its product, so brand and flavour, was never removed) and the streak and saved
     * count as they were, in one transaction. [photoPath] replaces the photo path when the file was
     * moved meanwhile. Throws if the product is gone.
     */
    fun undoUseUp(u: UsedUp, settings: SettingsRepo, photoPath: String? = u.line.userPhotoPath) = db.transaction {
        val s = u.line
        requireStock(s.qty, s.useByDays, s.unit, s.note)
        q.insertWithId(s.id, s.productId, s.qty, s.unit, s.addedOn, s.useByDays, s.useByDate, photoPath, s.note, s.showOwnPhoto, null, s.location, s.shelfOrder)
        settings.restore(Streak.KEY, u.streakBefore)
        settings.restore(Streak.SAVED_KEY, u.savedBefore)
    }

    /** Adds every reviewed line in one transaction: one bad line and nothing is saved. Returns new stock ids. */
    fun addAll(lines: List<NewStock>, today: LocalDate, products: ProductRepo): List<Long> {
        require(lines.isNotEmpty()) { "Nothing to add" }
        lines.forEach {
            requireProduct(tidy(it.name), tidy(it.brand), tidy(it.variant), it.barcode, it.imageUrl)
            require(it.qty > 0) { "Quantity must be more than 0" }
            requireStock(it.qty, it.useByDays)
            requireTypedQty(it.qty)
        }
        return db.transactionWithResult {
            lines.map {
                val pid = products.findOrCreate(it.name, it.categoryId, it.brand, it.variant)
                if (it.claimBarcode) products.claimBarcode(pid, it.barcode) else products.setBarcode(pid, it.barcode, strict = false, replace = false)
                products.fillImage(pid, it.imageUrl)
                it.aliasRaw?.takeIf { r -> r.isNotBlank() }?.let { r -> products.learnAlias(r.take(FieldLimits.TEXT), pid) }
                add(pid, today, qty = it.qty, useByDays = it.useByDays, useByDate = it.useByDate, userPhotoPath = it.photoPath, showOwnPhoto = it.showOwnPhoto)
            }
        }
    }

    /**
     * [addAll] that never throws: invalid lines or a database error give [SaveResult.Failed] with a
     * friendly message, and (thanks to the transaction) nothing is saved, so the user can retry.
     */
    fun tryAddAll(lines: List<NewStock>, today: LocalDate, products: ProductRepo): SaveResult = try {
        SaveResult.Saved(addAll(lines, today, products).size)
    } catch (e: CancellationException) {
        throw e
    } catch (e: IllegalArgumentException) {
        SaveResult.Failed("Nothing was added: ${e.message}. Your lines are still here. Fix them and try again.")
    } catch (e: Exception) {
        SaveResult.Failed("Couldn't save, so nothing was added. Your lines are still here. Please try again.")
    }

    /**
     * Saves an edited line [s] (already pointing at [s].productId = the product for the edited
     * name/brand/flavour) that used to belong to [oldPid]. When it was re-pointed, the new product gets
     * the old one's image if it has none, and the barcode moves too when no other line still uses the
     * old product. A barcode the user changed is set as typed. One transaction.
     */
    fun saveEdit(s: StockItem, oldPid: Long, barcode: String?, products: ProductRepo) = db.transaction {
        val old = products.byId(oldPid)
        update(s)
        val newPid = s.productId
        val code = barcode?.trim()?.ifEmpty { null }
        if (old != null && newPid != oldPid) products.fillImage(newPid, old.officialImageUrl)
        when {
            old == null || code != old.barcode -> products.setBarcode(newPid, code, strict = true)
            newPid != oldPid && code != null && q.countForProduct(oldPid).executeAsOne() == 0L &&
                products.byId(newPid)?.barcode == null -> {
                products.update(old.copy(barcode = null)) // clear first: barcodes are unique
                products.setBarcode(newPid, code, strict = true)
            }
        }
    }

    /** How many lines use this photo file (so it's only deleted when none do). */
    fun photoInUse(path: String): Boolean = q.countWithPhoto(path).executeAsOne() > 0
    fun photoPaths(): Set<String> = q.photoPaths().executeAsList().mapNotNull { it }.toSet()

    /** Points every line using photo [oldPath] at [newPath], in one transaction. False (nothing changed) if none uses it. */
    fun replacePhoto(oldPath: String, newPath: String): Boolean = db.transactionWithResult {
        if (!photoInUse(oldPath)) return@transactionWithResult false
        q.replacePhoto(newPath, oldPath)
        true
    }

    // ---------- Recently deleted (the bin) ----------

    /**
     * "Delete": moves a pantry line to the bin at [at] (epoch ms). Its photo, product and dates are
     * kept, so Restore puts it back as it was. False (nothing changed) if it was gone or already binned.
     */
    fun moveToBin(id: Long, at: Long): Boolean = db.transactionWithResult {
        require(at >= 0) { "Deleted time must not be negative" }
        q.moveToBin(at, id)
        q.selectById(id).executeAsOneOrNull()?.deletedAt == at
    }

    /** Puts a binned line back in the pantry. False if it isn't in the bin (restored or purged meanwhile). */
    fun restore(id: Long): Boolean = restoreReporting(id) != null

    /**
     * [restore], and where the line now shows in the room (its zone kept, its old order asked for;
     * the zone may have filled up meanwhile). Null if it wasn't in the bin. [Restored.spot] is null
     * when it has no place yet (it gets its suggested home).
     */
    fun restoreReporting(id: Long): Restored? = db.transactionWithResult {
        val line = q.selectById(id).executeAsOneOrNull()?.takeIf { it.deletedAt != null } ?: return@transactionWithResult null
        q.restoreFromBin(id)
        val product = db.productQueries.selectById(line.productId).executeAsOneOrNull()
        val name = product?.name
        val zone = Zone.fromStored(line.location) ?: return@transactionWithResult Restored(name, null, null)
        // Tiles are one per food (name + variant), as the room shows them.
        val others = q.inZone(zone.stored).executeAsList().map { PlacedBatch(it.id, it.shelfOrder, roomGroupKey(it.name, it.variant)) }
        val key = product?.let { roomGroupKey(it.name, it.variant) } ?: "#${line.productId}"
        // Its own old order is kept (so undoing a Delete puts a group's tile back where it was).
        Restored(name, zone, restoredGroupSpot(zone, PlacedBatch(id, line.shelfOrder, key), others))
    }

    /**
     * "Delete forever" for one binned line. Returns its photo path (the caller deletes the file if no
     * other line uses it), or null. Pantry lines are never touched.
     */
    fun deleteForever(id: Long): String? = db.transactionWithResult {
        val line = q.selectById(id).executeAsOneOrNull()?.takeIf { it.deletedAt != null } ?: return@transactionWithResult null
        q.deleteFromBin(id)
        line.userPhotoPath
    }

    /**
     * Removes bin lines deleted more than [BIN_DAYS] days before [now] (epoch ms), in one transaction.
     * Returns their photo paths (delete the files no other line uses).
     */
    fun purgeBin(now: Long): List<String> = db.transactionWithResult {
        val cutoff = now - BIN_DAYS * DAY_MS
        val photos = q.binPathsOlderThan(cutoff).executeAsList().mapNotNull { it }
        q.purgeBinOlderThan(cutoff)
        photos
    }

    fun observeBin(): Flow<List<PantryEntry>> =
        q.selectBin { id, productId, qty, unit, addedOn, useByDays, useByDate, userPhotoPath, note, showOwnPhoto, deletedAt,
                      location, shelfOrder,
                      name, brand, variant, barcode, categoryId, officialImageUrl, home,
                      categoryName, categoryEmoji, categorySortOrder ->
            PantryEntry(
                stock = StockItem(id, productId, qty, unit, addedOn, useByDays, useByDate, userPhotoPath, note, showOwnPhoto, deletedAt, location, shelfOrder),
                product = Product(productId, name, brand, variant, barcode, categoryId, officialImageUrl, home),
                categoryName = categoryName, categoryEmoji = categoryEmoji, categorySortOrder = categorySortOrder,
            )
        }.asFlow().mapToList(ctx)

    /** Lines in the pantry (the bin not counted). */
    fun liveCount(): Long = q.countLive().executeAsOne()

    fun byId(id: Long): StockItem? = q.selectById(id).executeAsOneOrNull()
    /** Every line, the bin included (backups, photo bookkeeping). */
    fun all(): List<StockItem> = q.selectAll().executeAsList()
    fun observeAll(): Flow<List<StockItem>> = q.selectAll().asFlow().mapToList(ctx)
    /** The pantry: every line not in the bin. */
    fun observeEntries(): Flow<List<PantryEntry>> =
        q.selectAllWithProduct { id, productId, qty, unit, addedOn, useByDays, useByDate, userPhotoPath, note, showOwnPhoto,
                                 location, shelfOrder,
                                 name, brand, variant, barcode, categoryId, officialImageUrl, home,
                                 categoryName, categoryEmoji, categorySortOrder ->
            PantryEntry(
                stock = StockItem(id, productId, qty, unit, addedOn, useByDays, useByDate, userPhotoPath, note, showOwnPhoto, null, location, shelfOrder),
                product = Product(productId, name, brand, variant, barcode, categoryId, officialImageUrl, home),
                categoryName = categoryName, categoryEmoji = categoryEmoji, categorySortOrder = categorySortOrder,
            )
        }.asFlow().mapToList(ctx)

    fun totalQty(productId: Long): Double = q.totalQtyForProduct(productId).executeAsOne()
}

class SettingsRepo(private val db: PantryDatabase, private val ctx: CoroutineContext = Dispatchers.IO) {
    private val q get() = db.settingQueries
    fun get(key: String): String? = q.get(key).executeAsOneOrNull()
    fun put(key: String, value: String) {
        require(key.isNotBlank()) { "Setting key must not be blank" }
        require(value.length <= 500) { "Setting value too long" }
        q.put(key, value)
    }
    fun observe(key: String): Flow<String?> = q.get(key).asFlow().mapToOneOrNull(ctx)
    fun remove(key: String) = q.delete(key)
    /** Puts back a value read earlier with [get] (null = there was none). */
    fun restore(key: String, value: String?) = if (value == null) remove(key) else put(key, value)
}
