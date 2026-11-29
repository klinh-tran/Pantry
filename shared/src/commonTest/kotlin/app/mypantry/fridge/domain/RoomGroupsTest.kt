package app.mypantry.fridge.domain

import app.mypantry.fridge.db.Product
import app.mypantry.fridge.db.StockItem
import app.mypantry.fridge.ui.room.TileAction
import app.mypantry.fridge.ui.room.batchSheetTitle
import app.mypantry.fridge.ui.room.tileActionLabels
import app.mypantry.fridge.ui.room.tileDescription
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Room tiles group the batches of one food in one zone; the batches themselves stay separate. */
class RoomGroupsTest {
    private val today = LocalDate(2026, 11, 29)
    private var nextId = 1L
    private fun day(n: Int) = today.plus(n, DateTimeUnit.DAY)

    private fun e(
        name: String, location: String = "fridge", qty: Double = 1.0, added: LocalDate = today, useByDays: Long? = null,
        brand: String = "", variant: String = "", order: Long = 0, id: Long = nextId++,
    ) = PantryEntry(
        StockItem(id, id, qty, null, added, useByDays, null, null, "", false, null, location, order),
        Product(id, name, brand, variant, null, 1, null, null), CategoryNames.FRUIT_VEG, "🥕", 0,
    )

    private fun tiles(vararg entries: PantryEntry, zone: Zone = Zone.Fridge) = roomLayout(entries.toList(), today).inZone(zone)

    @Test fun sameNameSameZoneIsOneTile() {
        val a = e("Cucumber", qty = 2.0)
        val b = e("  cucumber ", qty = 1.0)
        val t = tiles(a, b).single()
        assertTrue(t.grouped)
        assertEquals(setOf(a, b), t.batches.toSet())
        assertEquals(3.0, t.total)
        assertEquals("3", t.badge)
        assertEquals(RoomGeometry.slot(Zone.Fridge, 0), t.slot)
    }

    @Test fun caseSpacingAndPunctuationDontSplitAFood() {
        assertEquals(roomGroupKey("Semi-skimmed milk", ""), roomGroupKey("semi skimmed  MILK", ""))
        assertEquals(1, tiles(e("Semi-skimmed milk"), e("semi skimmed MILK")).size)
    }

    @Test fun differentZonesAreNotGrouped() {
        val layout = roomLayout(listOf(e("Peas", "fridge"), e("Peas", "freezer")), today)
        assertEquals(1, layout.inZone(Zone.Fridge).size)
        assertEquals(1, layout.inZone(Zone.Freezer).size)
        assertTrue(layout.tiles.none { it.grouped })
    }

    @Test fun differentNamesOrVariantsAreNotGroupedButBrandsAre() {
        assertEquals(2, tiles(e("Cucumber"), e("Courgette")).size)
        assertEquals(2, tiles(e("Yoghurt", variant = "Strawberry"), e("Yoghurt", variant = "Peach")).size)
        val t = tiles(e("Milk", brand = "Cravendale"), e("Milk", brand = "Tesco")).single()
        assertEquals(setOf("Cravendale", "Tesco"), t.batches.map { it.product.brand }.toSet())
    }

    @Test fun eatFirstIsTheEarliestDate() {
        val later = e("Milk", added = day(-5), useByDays = 10) // around day 5
        val sooner = e("Milk", added = day(-1), useByDays = 3) // around day 2, though added later
        val t = tiles(later, sooner).single()
        assertEquals(sooner, t.entry)
        assertEquals(listOf(sooner, later), t.batches)
    }

    @Test fun sameDateThenOldestAdded() {
        val newer = e("Milk", added = day(-1), useByDays = 4) // day 3
        val older = e("Milk", added = day(-3), useByDays = 6) // day 3 too
        assertEquals(older, tiles(newer, older).single().entry)
    }

    @Test fun missingDatesComeAfterDatesThenOldestAdded() {
        val undatedOld = e("Bread", added = day(-9))
        val undatedNew = e("Bread", added = day(-1))
        val dated = e("Bread", added = day(-1), useByDays = 20)
        assertEquals(listOf(dated, undatedOld, undatedNew), tiles(undatedNew, dated, undatedOld).single().batches)
        // None dated: the oldest added first.
        assertEquals(undatedOld, tiles(undatedNew, undatedOld).single().entry)
    }

    @Test fun anEmptyBatchIsNeverEatenFirst() {
        val empty = e("Milk", qty = 0.0, useByDays = 0)
        val full = e("Milk", useByDays = 5)
        assertEquals(full, tiles(empty, full).single().entry)
    }

    @Test fun anyBatchDueSetsTheDot() {
        val due = e("Cucumber", useByDays = 1)
        val notDue = e("Cucumber", useByDays = 20)
        assertTrue(tiles(notDue, due).single().soon)
        assertFalse(tiles(notDue, e("Cucumber")).single().soon)
        // The door's count stays per batch (the Eat soon rule), not per tile.
        assertEquals(2, roomLayout(listOf(e("Cucumber", useByDays = 1), e("Cucumber", useByDays = 2)), today).soon)
    }

    @Test fun aSingleBatchIsUntouched() {
        val one = e("Milk", qty = 1.0)
        val t = tiles(one).single()
        assertFalse(t.grouped)
        assertEquals(listOf(one), t.batches)
        assertNull(t.badge)
        assertEquals("2", tiles(e("Milk", qty = 2.0)).single().badge)
        assertEquals("Milk, in Fridge", tileDescription(t))
        assertEquals(listOf("Use up Milk", "Delete Milk"), tileActionLabels(t).map { it.first }.takeLast(2))
        assertTrue(tileActionLabels(t).none { it.second == TileAction.OpenBatches })
    }

    @Test fun downToOneBatchIsANormalTileAgain() {
        val a = e("Cucumber", useByDays = 1)
        val b = e("Cucumber", useByDays = 5)
        assertTrue(tiles(a, b).single().grouped)
        // a used up or deleted: b alone, no group, no badge (1 left).
        val t = tiles(b).single()
        assertFalse(t.grouped)
        assertNull(t.badge)
        assertEquals("Cucumber, in Fridge", tileDescription(t))
    }

    @Test fun talkBackReadsTheGroupAndActsOnTheBatchToEatFirst() {
        val t = tiles(e("Cucumber", qty = 2.0, useByDays = 1), e("Cucumber", qty = 1.0, useByDays = 6)).single()
        assertEquals("Cucumber, 2 batches, 3 in total, in Fridge, eat soon", tileDescription(t))
        val labels = tileActionLabels(t)
        assertEquals("Open batches" to TileAction.OpenBatches, labels.first())
        assertTrue("Use up Cucumber, the batch to eat first" to TileAction.UseUp in labels)
        assertTrue("Delete Cucumber, the batch to eat first" to TileAction.Delete in labels)
        assertTrue("Move to Freezer" to TileAction.MoveTo(Zone.Freezer) in labels)
        assertEquals("Cucumber, 2 batches", batchSheetTitle(t))
    }

    @Test fun aGroupTakesOneSlotAndPlusNCountsHiddenTiles() {
        // 9 fridge slots: 6 foods with 2 batches each fit with room to spare (12 batches, 6 tiles).
        val sixFoods = (1..6).flatMap { n -> listOf(e("Food $n", order = n.toLong()), e("Food $n", order = n.toLong())) }
        val layout = roomLayout(sixFoods, today)
        assertEquals(6, layout.inZone(Zone.Fridge).size)
        assertNull(layout.overflow(Zone.Fridge))
        assertEquals(12, layout.itemCount(Zone.Fridge)) // the label still counts items
        // 11 foods (one with 3 batches): 8 tiles + "+3" (hidden tiles), and its sheet lists every batch.
        val elevenFoods = (1..11).map { n -> e("Food $n", order = n.toLong()) } + e("Food 11", order = 11) + e("Food 11", order = 11)
        val full = roomLayout(elevenFoods, today)
        assertEquals(8, full.inZone(Zone.Fridge).size)
        assertEquals(3, full.overflow(Zone.Fridge)!!.hidden)
        assertEquals(13, full.overflow(Zone.Fridge)!!.all.size)
        assertEquals(13, full.itemCount(Zone.Fridge))
    }

    @Test fun aGroupSitsWhereItsFirstBatchInShelfOrderSits() {
        val milkLate = e("Milk", order = 5, id = 50)
        val cheese = e("Cheese", order = 1, id = 51)
        val milkEarly = e("Milk", order = 0, id = 52)
        assertEquals(listOf("Milk", "Cheese"), tiles(milkLate, cheese, milkEarly).map { it.entry.product.name })
    }

    @Test fun aPhotoOnAnyBatchIsTheTilesPicture() {
        val first = e("Cucumber", useByDays = 1)
        val photographed = e("Cucumber", useByDays = 6).let { it.copy(stock = it.stock.copy(userPhotoPath = "/photos/c.jpg")) }
        val t = tiles(first, photographed).single()
        assertEquals(first, t.entry) // eat first and Use up still act on this one
        assertEquals(photographed, t.pictureEntry)
        assertEquals(listOf(photographed), roomLayout(listOf(first, photographed), today).fridgePeek())
        assertEquals(first, tiles(first, e("Cucumber")).single().pictureEntry) // no photos: the batch to eat first
    }

    // Drags: planGroupDrop ---------------------------------------------------------------------

    private val fridge = RoomGeometry.spec(Zone.Fridge)
    private fun center(index: Int) = RoomGeometry.slot(Zone.Fridge, index).let { it.x + it.w / 2 to it.y + it.h / 2 }

    @Test fun draggingAGroupMovesAllItsBatchesTogether() {
        val inFridge = listOf(PlacedBatch(1, 0, "cheese|"), PlacedBatch(2, 1, "butter|"))
        val (x, y) = center(0)
        val plan = planGroupDrop(fridge, inFridge, setOf(10, 11, 12), "cucumber|", x, y)
        assertEquals(setOf(1L, 2L, 10L, 11L, 12L), plan.orders.keys)
        assertEquals(1, setOf(plan.orders[10], plan.orders[11], plan.orders[12]).size) // one tile, one order
        assertEquals(0L, plan.orders[10]) // where the finger was: the first slot
        assertEquals(0, plan.hiddenWithItem)
    }

    @Test fun droppingIntoAZoneThatHasTheFoodJoinsItsTile() {
        val inFridge = listOf(PlacedBatch(1, 0, "cheese|"), PlacedBatch(2, 1, "cucumber|"), PlacedBatch(3, 1, "cucumber|"))
        val plan = planGroupDrop(fridge, inFridge, setOf(10), "cucumber|", 30f, 300f)
        assertEquals(mapOf(10L to 1L), plan.orders) // takes the cucumbers' order; nothing else moves
        // And the room shows one cucumber tile with all three.
        val after = tiles(e("Cheese", order = 0), e("Cucumber", order = 1), e("Cucumber", order = 1), e("Cucumber", order = 1))
        assertEquals(2, after.size)
        assertEquals(3, after.single { it.grouped }.batches.size)
    }

    @Test fun aSingleBatchDropIsPlacedAsBefore() {
        // With no groups, the plan is exactly planDrop's.
        val inFridge = listOf(PlacedBatch(1, 0, "a|"), PlacedBatch(2, 1, "b|"))
        val (x, y) = center(1)
        val grouped = planGroupDrop(fridge, inFridge, setOf(9), "c|", x, y)
        val single = planDrop(fridge, listOf(Placed(1, 0), Placed(2, 1)), 9, x, y)
        assertEquals(single, grouped)
    }

    @Test fun capacityCountsTilesWhenDropping() {
        // 8 foods with 2 batches each = 16 batches but 8 tiles: a 9th food still gets a slot (no "+N").
        val inFridge = (0 until 8).flatMap { n -> listOf(PlacedBatch(n * 2L + 1, n.toLong(), "f$n|"), PlacedBatch(n * 2L + 2, n.toLong(), "f$n|")) }
        val plan = planGroupDrop(fridge, inFridge, setOf(100), "new|")
        assertEquals(0, plan.hiddenWithItem)
    }

    @Test fun aRestoredBatchJoiningItsFoodIsNotOutOfPlace() {
        val others = listOf(PlacedBatch(1, 0, "cheese|"), PlacedBatch(2, 2000, "milk|"))
        // Back at its old order (top shelf): the milk tile goes back up with it, no message.
        val spot = restoredGroupSpot(Zone.Fridge, PlacedBatch(3, 0, "milk|"), others)
        assertEquals(RestoredSpot.Shelf(0, 0), spot)
        assertNull(restoredText("Milk", Zone.Fridge, spot))
        // A batch of a food that isn't there, whose old spot was taken, still says so.
        val full = (1..3).map { PlacedBatch(it.toLong(), 0, "f$it|") }
        val moved = restoredGroupSpot(Zone.Fridge, PlacedBatch(30, 0, "milk|"), full)
        assertEquals(RestoredSpot.Shelf(1, 0), moved)
    }
}
