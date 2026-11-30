package app.mypantry.fridge.domain

import app.mypantry.fridge.db.Product
import app.mypantry.fridge.db.StockItem
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RoomLayoutTest {
    private val today = LocalDate(2026, 11, 28)
    private var nextId = 1L

    private fun e(
        name: String, category: String = CategoryNames.OTHER, location: String? = null, order: Long = 0,
        qty: Double = 1.0, useBy: LocalDate? = null, home: String? = null, id: Long = nextId++,
    ) = PantryEntry(
        StockItem(id, id, qty, null, today, null, useBy, null, "", false, null, location, order),
        Product(id, name, "", "", null, 1, null, home), category, "📦", 0,
    )

    @Test fun storedPlaceElseHome() {
        assertEquals(Zone.Freezer, e("Milk", CategoryNames.DAIRY, location = "freezer").roomZone())
        assertEquals(Zone.Fridge, e("Milk", CategoryNames.DAIRY).roomZone()) // not placed yet: suggested home
        assertEquals(Zone.Counter, e("Milk", CategoryNames.DAIRY, home = "counter").roomZone()) // remembered home
        assertEquals(Zone.Fridge, e("Milk", CategoryNames.DAIRY, location = "attic").roomZone()) // unknown value
        assertEquals(Zone.Bag, e("Milk", CategoryNames.DAIRY, location = "bag").roomZone())
    }

    @Test fun oneTilePerFoodInShelfOrderThenId() {
        val a = e("Milk", location = "fridge", order = 2, id = 10)
        val b = e("Butter", location = "fridge", order = 0, id = 30)
        val c = e("Cheese", location = "fridge", order = 0, id = 20)
        val layout = roomLayout(listOf(a, b, c), today)
        assertEquals(listOf(20L, 30L, 10L), layout.inZone(Zone.Fridge).map { it.entry.stock.id })
        assertEquals(
            listOf(RoomGeometry.slot(Zone.Fridge, 0), RoomGeometry.slot(Zone.Fridge, 1), RoomGeometry.slot(Zone.Fridge, 2)),
            layout.inZone(Zone.Fridge).map { it.slot },
        )
        assertTrue(layout.overflows.isEmpty())
    }

    @Test fun shelvesFillLeftToRightThenDown() {
        assertEquals(RoomGeometry.Rect(24f, 282f, 54f, 70f), RoomGeometry.slot(Zone.Fridge, 0))
        assertEquals(RoomGeometry.Rect(132f, 282f, 54f, 70f), RoomGeometry.slot(Zone.Fridge, 2))
        assertEquals(RoomGeometry.Rect(24f, 370f, 54f, 70f), RoomGeometry.slot(Zone.Fridge, 3))
        assertEquals(RoomGeometry.Rect(292f, 166f, 54f, 70f), RoomGeometry.slot(Zone.Cupboard, 11))
        assertFailsWith<IllegalArgumentException> { RoomGeometry.slot(Zone.Bag, 3) }
        assertFailsWith<IllegalArgumentException> { RoomGeometry.slot(Zone.Bag, -1) }
        assertEquals(mapOf(Zone.Cupboard to 12, Zone.Fridge to 9, Zone.Freezer to 6, Zone.Counter to 6, Zone.UnderCounter to 3, Zone.Bag to 3),
            RoomGeometry.zones.associate { it.zone to it.capacity })
    }

    @Test fun aFullZoneFitsExactly() {
        val bag = List(3) { e("Thing $it", location = "bag") }
        val layout = roomLayout(bag, today)
        assertEquals(3, layout.inZone(Zone.Bag).size)
        assertNull(layout.overflow(Zone.Bag))
    }

    @Test fun overflowShowsPlusNInTheLastSlot() {
        val bag = List(5) { e("Thing $it", location = "bag", order = it.toLong()) }
        val layout = roomLayout(bag, today)
        assertEquals(2, layout.inZone(Zone.Bag).size) // capacity 3: two tiles and the chip
        val more = layout.overflow(Zone.Bag)!!
        assertEquals(3, more.hidden)
        assertEquals(RoomGeometry.slot(Zone.Bag, 2), more.slot)
        assertEquals(bag.map { it.stock.id }, more.all.map { it.stock.id }) // the sheet lists all five, in order
        assertTrue(layout.tiles.none { it.slot == more.slot })
    }

    @Test fun everyItemIsShownOrCounted() {
        val many = List(40) { i -> e("Item $i", location = Zone.entries[i % Zone.entries.size].stored) }
        val layout = roomLayout(many, today)
        assertEquals(40, layout.tiles.size + layout.overflows.sumOf { it.hidden })
        assertEquals(many.map { it.stock.id }.toSet(), (layout.tiles.map { it.entry } + layout.overflows.flatMap { it.all }).map { it.stock.id }.toSet())
    }

    @Test fun tileHitAreasNeverOverlapAndStayInTheRoom() {
        val slots = RoomGeometry.allSlots().map { it.second }
        for (i in slots.indices) for (j in i + 1 until slots.size) {
            assertFalse(slots[i].overlaps(slots[j]), "slots $i and $j overlap: ${slots[i]} ${slots[j]}")
        }
        slots.forEach { assertTrue(it.x >= 0f && it.y >= 0f && it.right <= RoomGeometry.WIDTH && it.bottom <= RoomGeometry.HEIGHT, "$it outside") }
        // Touching edges (54 apart) is not an overlap.
        assertFalse(RoomGeometry.Rect(0f, 0f, 54f, 70f).overlaps(RoomGeometry.Rect(54f, 0f, 54f, 70f)))
        assertTrue(RoomGeometry.Rect(0f, 0f, 54f, 70f).overlaps(RoomGeometry.Rect(53f, 0f, 54f, 70f)))
    }

    @Test fun eatSoonMatchesTheRestOfTheApp() {
        val soon = e("Milk", location = "fridge", useBy = LocalDate(2026, 11, 30))
        val later = e("Cheese", location = "fridge", useBy = LocalDate(2026, 12, 5))
        val gone = e("Ham", location = "fridge", qty = 0.0, useBy = LocalDate(2026, 11, 28))
        val layout = roomLayout(listOf(soon, later, gone), today)
        assertEquals(listOf(true, false, false), layout.inZone(Zone.Fridge).map { it.soon })
        assertEquals(1, layout.soon)
    }

    @Test fun typedUseByDateDrivesTheDotAndTalkBack() {
        // A typed date (useByDate only, no days), as the edit sheet's Date mode saves it.
        val typed = e("Oat drink", location = "fridge", useBy = LocalDate(2026, 11, 29))
        val far = e("Soft cheese", location = "fridge", useBy = LocalDate(2027, 1, 10))
        val tiles = roomLayout(listOf(typed, far), today).inZone(Zone.Fridge)
        assertEquals(listOf(true, false), tiles.map { it.soon })
        assertEquals("Oat drink, in Fridge, eat soon", app.mypantry.fridge.ui.room.tileDescription(tiles[0]))
        assertEquals("Soft cheese, in Fridge", app.mypantry.fridge.ui.room.tileDescription(tiles[1]))
    }

    @Test fun soonCountIncludesItemsHiddenInOverflow() {
        val bag = List(6) { e("Thing $it", location = "bag", useBy = today) }
        assertEquals(6, roomLayout(bag, today).soon)
    }

    @Test fun fitScaleKeepsTheShapeAndNeverClips() {
        assertEquals(1f, RoomGeometry.fitScale(390f, 844f))
        assertEquals(0.8f, RoomGeometry.fitScale(312f, 675.2f), 1e-4f)
        // Height-limited (e.g. a phone with the bars shown) and width-limited (a wide or folded screen).
        listOf(412f to 700f, 360f to 560f, 673f to 841f, 260f to 300f, 1000f to 400f).forEach { (w, h) ->
            val s = RoomGeometry.fitScale(w, h)
            assertTrue(RoomGeometry.WIDTH * s <= w + 1e-3f && RoomGeometry.HEIGHT * s <= h + 1e-3f, "clipped at $w x $h")
            assertTrue(RoomGeometry.WIDTH * s >= w - 1e-3f || RoomGeometry.HEIGHT * s >= h - 1e-3f, "not as big as it can be at $w x $h")
        }
        assertEquals(0f, RoomGeometry.fitScale(0f, 500f))
        assertEquals(0f, RoomGeometry.fitScale(-1f, 500f))
    }

    @Test fun foodIcons() {
        assertEquals(FoodIcon.Milk, foodIconFor("Semi-skimmed milk"))
        assertEquals(FoodIcon.Eggs, foodIconFor("Free range eggs"))
        assertEquals(FoodIcon.Bananas, foodIconFor("Bananas"))
        assertEquals(FoodIcon.IceCream, foodIconFor("Vanilla ice cream")) // longest match over "cream"
        assertEquals(FoodIcon.Noodles, foodIconFor("Chicken noodles")) // the head noun wins
        assertEquals(FoodIcon.Chicken, foodIconFor("Chicken thighs"))
        assertEquals(FoodIcon.Beans, foodIconFor("Baked beans"))
        assertEquals(FoodIcon.Peas, foodIconFor("Frozen peas"))
        assertEquals(FoodIcon.Bread, foodIconFor("Wholemeal bread"))
        assertEquals(FoodIcon.Potato, foodIconFor("Sweet potatoes"))
        assertEquals(FoodIcon.Onion, foodIconFor("Red onions"))
        assertEquals(FoodIcon.Yoghurt, foodIconFor("Greek yogurt"))
        assertEquals(FoodIcon.Apples, foodIconFor("Granny Smith apples"))
        assertEquals(FoodIcon.Pasta, foodIconFor("Spaghetti"))
        assertEquals(FoodIcon.Sausages, foodIconFor("Pork sausages"))
        assertEquals(FoodIcon.Rice, foodIconFor("Basmati rice"))
        assertEquals(FoodIcon.Carrots, foodIconFor("Carrots"))
        assertNull(foodIconFor("Cheddar")) // no drawing: category emoji
        assertNull(foodIconFor("Peanut butter")) // whole words only
        listOf("", "   ", "🍌", "\u0000", "x".repeat(10_000), "신라면").forEach { foodIconFor(it) }
    }

    @Test fun roomViewIsStored() {
        assertEquals(PantryView.Room, PantryView.fromStored("room"))
        assertEquals("room", PantryView.Room.stored)
        assertEquals(PantryView.Scroll, PantryView.fromStored("kitchen"))
    }

    // ---------- R3: shelves, drop targets, renumbering, Put away ----------

    private val counter = RoomGeometry.spec(Zone.Counter) // 2 shelves x 3, tops 290 / 376
    private val bag = RoomGeometry.spec(Zone.Bag) // 1 shelf x 3
    private fun p(id: Long, order: Long) = Placed(id, order)
    private fun ids(a: ZoneArrangement<Placed>) = a.shelves.map { s -> s.map { it.id } } to a.hidden.map { it.id }
    private fun arrange(spec: RoomGeometry.ZoneSpec, vararg items: Placed) = arrangeZone(spec, items.toList(), Placed::order, Placed::id)

    @Test fun olderFlatOrdersSpillDownLikeBefore() {
        // R1/R2 orders 0, 1, 2… all ask for the top shelf: they fill it, then the next.
        val a = arrange(counter, p(1, 0), p(2, 1), p(3, 2), p(4, 3), p(5, 4))
        assertEquals(listOf(listOf(1L, 2L, 3L), listOf(4L, 5L)) to emptyList<Long>(), ids(a))
    }

    @Test fun ordersChooseTheShelf() {
        val a = arrange(counter, p(1, 1000), p(2, 0), p(3, 1001))
        assertEquals(listOf(listOf(2L), listOf(1L, 3L)) to emptyList<Long>(), ids(a))
        // A full lower shelf sends the rest up to the nearest shelf with room.
        val b = arrange(counter, p(1, 1000), p(2, 1001), p(3, 1002), p(4, 1003))
        assertEquals(listOf(listOf(4L), listOf(1L, 2L, 3L)) to emptyList<Long>(), ids(b))
        // Past capacity: the chip takes the last slot.
        val c = arrange(bag, p(1, 0), p(2, 1), p(3, 2), p(4, 3))
        assertEquals(listOf(listOf(1L, 2L)) to listOf(3L, 4L), ids(c))
    }

    @Test fun canonicalOrdersLayOutTheSameAgain() {
        val a = arrange(counter, p(1, 5), p(2, 0), p(3, 1000), p(4, 7), p(5, 2), p(6, 9999))
        val again = arrangeZone(counter, canonicalOrders(a, Placed::id).map { (id, o) -> p(id, o) }, Placed::order, Placed::id)
        assertEquals(ids(a), ids(again))
        val full = arrange(bag, *Array(6) { p(it.toLong(), it.toLong()) })
        val fullAgain = arrangeZone(bag, canonicalOrders(full, Placed::id).map { (id, o) -> p(id, o) }, Placed::order, Placed::id)
        assertEquals(ids(full), ids(fullAgain))
    }

    @Test fun zoneUnderTheFingerHasFourPxSlack() {
        assertEquals(Zone.Counter, zoneAt(206f, 280f))
        assertEquals(Zone.Counter, zoneAt(202.5f, 277f))
        assertNull(zoneAt(200f, 300f)) // the gap between fridge and counter
        assertEquals(Zone.Fridge, zoneAt(190f, 300f))
        assertNull(zoneAt(5f, 20f)) // the wall
        assertNull(zoneAt(195f, 800f)) // the floor
        assertEquals(Zone.Bag, zoneAt(300f, 700f))
    }

    @Test fun dropGoesToTheNearestShelfWithRoomAtTheFingersPosition() {
        // Lower shelf (376) near y = 420; between the two items there: index 1.
        val plan = planDrop(counter, listOf(p(1, 1000), p(2, 1001)), id = 9, x = 264f, y = 420f)
        assertEquals(mapOf(1L to 1000L, 9L to 1001L, 2L to 1002L), plan.orders)
        assertEquals(0, plan.hiddenWithItem)
        // Lower shelf full: the top shelf, the nearest one with room.
        val up = planDrop(counter, listOf(p(1, 1000), p(2, 1001), p(3, 1002)), id = 9, x = 380f, y = 420f)
        assertEquals(0L, up.orders[9])
        // Far right of a shelf: at its end.
        val end = planDrop(counter, listOf(p(1, 0)), id = 9, x = 370f, y = 300f)
        assertEquals(1L, end.orders[9])
    }

    @Test fun aFullZoneNeverRefusesTheItemGoesBehindPlusN() {
        // Exactly full, then one more: the chip takes a slot, so two are behind "+N", the item last.
        val full = listOf(p(1, 0), p(2, 1), p(3, 2))
        val plan = planDrop(bag, full, id = 9, x = 240f, y = 700f)
        assertEquals(2, plan.hiddenWithItem)
        val after = arrangeZone(bag, plan.orders.map { (id, o) -> p(id, o) }, Placed::order, Placed::id)
        assertEquals(listOf(listOf(1L, 2L)) to listOf(3L, 9L), ids(after))
        // "Move to…" (no point) also goes to the end.
        assertEquals(3, planDrop(bag, full + p(4, 3), id = 9).hiddenWithItem)
        // Moving within a full zone: its own slot counts as free, so it still shows.
        val within = planDrop(bag, full, id = 1, x = 350f, y = 700f)
        assertEquals(0, within.hiddenWithItem)
        assertEquals(mapOf(2L to 0L, 3L to 1L, 1L to 2L), within.orders)
    }

    @Test fun moveToWithoutAPointGoesAfterTheLastItem() {
        val plan = planDrop(counter, listOf(p(1, 0), p(2, 1000)), id = 9)
        assertEquals(1001L, plan.orders[9]) // after the item on the lower shelf, not the gap at the top
        assertEquals(0L, planDrop(counter, emptyList(), id = 9).orders[9])
    }

    @Test fun putAwayPlan() {
        val lines = listOf(
            PutAwayLine(1, Zone.Fridge, 0, Zone.Fridge), // already home: untouched
            PutAwayLine(2, Zone.Bag, 0, Zone.Fridge),
            PutAwayLine(3, null, 0, Zone.Freezer), // not placed yet
            PutAwayLine(4, Zone.Counter, 3, Zone.Counter),
        )
        val plan = planPutAway(lines)
        assertEquals(2, plan.moved)
        assertEquals(mapOf(2L to (Zone.Fridge to 1L), 3L to (Zone.Freezer to 0L)), plan.places)
        assertEquals(PutAwayPlan(0, emptyMap()), planPutAway(lines.filter { it.zone == it.home }))
    }

    @Test fun theButtonBarNeverCoversTheBag() {
        // S26 Ultra-ish, Flip main, Flip 5 cover (full screen), tiny and wide spaces.
        listOf(412f to 700f, 412f to 820f, 360f to 560f, 306f to 318f, 260f to 300f, 1000f to 400f).forEach { (w, h) ->
            val s = RoomGeometry.fitScaleWithBar(w, h, 56f)
            assertTrue(s > 0f)
            assertTrue(RoomGeometry.WIDTH * s <= w + 1e-3f && RoomGeometry.HEIGHT * s <= h + 1e-3f, "clipped at $w x $h")
            assertTrue(RoomGeometry.BAG_BOTTOM * s + 56f <= h + 1e-3f, "bar over the bag at $w x $h")
        }
        assertEquals(0f, RoomGeometry.fitScaleWithBar(300f, 40f, 56f))
    }

    @Test fun manyItemsLayOutQuickly() {
        val many = List(300) { i -> e("Item $i", location = Zone.entries[i % Zone.entries.size].stored, order = (i * 7 % 50).toLong()) }
        val layout = roomLayout(many, today)
        assertEquals(300, layout.tiles.size + layout.overflows.sumOf { it.hidden })
        assertTrue(layout.tiles.size <= RoomGeometry.zones.sumOf { it.capacity })
        val slots = layout.tiles.map { it.slot }
        assertEquals(slots.size, slots.toSet().size) // no two tiles in one slot
    }

    @Test fun barPacksIntoRowsThatFit() {
        // Put away, + Add, more options (dp at normal text): one row on a Flip 5 cover screen.
        assertEquals(listOf(listOf(0, 1, 2)), packRows(listOf(110, 84, 48), 306, 12))
        // Large text: wraps, in order, every row within the width.
        val big = listOf(190, 140, 48)
        val rows = packRows(big, 306, 12)
        assertEquals(listOf(listOf(0), listOf(1, 2)), rows)
        rows.forEach { r -> assertTrue(r.sumOf { big[it] } + 12 * (r.size - 1) <= 306) }
        // Wider than the screen: a row of its own (it is measured at most that wide).
        assertEquals(listOf(listOf(0), listOf(1)), packRows(listOf(400, 48), 306, 12))
        assertEquals(emptyList(), packRows(emptyList(), 306, 12))
    }

    @Test fun aTallerBarShrinksTheRoomButNeverCoversTheBag() {
        listOf(56f, 112f, 170f).forEach { bar ->
            listOf(306f to 318f, 412f to 700f).forEach { (w, h) ->
                val s = RoomGeometry.fitScaleWithBar(w, h, bar)
                assertTrue(RoomGeometry.BAG_BOTTOM * s + bar <= h + 1e-3f, "bar $bar at $w x $h")
            }
        }
        assertTrue(RoomGeometry.fitScaleWithBar(306f, 318f, 112f) < RoomGeometry.fitScaleWithBar(306f, 318f, 56f))
    }

    @Test fun talkBackReadsZonesTopToBottomThenTheirItems() {
        assertEquals(listOf(Zone.Cupboard, Zone.Fridge, Zone.Counter, Zone.UnderCounter, Zone.Freezer, Zone.Bag), RoomGeometry.readingOrder)
        val order = RoomGeometry.readingOrder.flatMap { z ->
            listOf(RoomGeometry.traversal(z), RoomGeometry.traversal(z, door = true)) +
                (0 until RoomGeometry.spec(z).capacity).map { RoomGeometry.traversal(z, RoomGeometry.slot(z, it)) }
        }
        assertEquals(order.sorted(), order) // name, door, then slots shelf by shelf, left to right; zone after zone
        assertEquals(order.size, order.toSet().size)
    }

    @Test fun moveMessages() {
        assertEquals("Moved Milk to Cupboard (in +3 more).", app.mypantry.fridge.ui.movedText("Milk", Zone.Cupboard, 3))
        assertEquals("Couldn't move Milk. Try again.", app.mypantry.fridge.ui.moveFailedText("Milk"))
        assertEquals("Couldn't move it. Try again.", app.mypantry.fridge.ui.moveFailedText(" "))
    }

    @Test fun doorCloseAreasNeverOverlapTilesOrEachOther() {
        val slots = RoomGeometry.allSlots()
        val areas = RoomGeometry.closeAreas.entries.toList()
        assertEquals(7, areas.size) // 2 cupboard doors, 2 fridge doors, the drawer, 2 under-counter doors
        areas.forEach { (door, a) ->
            slots.forEach { (zone, slot) -> assertFalse(a.overlaps(slot), "$door close area $a overlaps a $zone slot $slot") }
            assertTrue(a.x >= 0f && a.y >= 0f && a.right <= RoomGeometry.WIDTH && a.bottom <= RoomGeometry.HEIGHT, "$door $a outside")
            val z = RoomGeometry.spec(door.first).area
            val touching = RoomGeometry.Rect(z.x - 1f, z.y - 1f, z.w + 2f, z.h + 2f) // overlapping or touching its zone
            assertTrue(a.overlaps(touching), "$door $a is not at its zone")
        }
        for (i in areas.indices) for (j in i + 1 until areas.size) {
            assertFalse(areas[i].value.overlaps(areas[j].value), "${areas[i].key} and ${areas[j].key} overlap")
        }
        // The drawer front is at least 48 dp tall even when the room is shown at 0.41x.
        assertTrue(RoomGeometry.closeAreas.getValue(Zone.Freezer to RoomGeometry.Edge.Bottom).h * 0.41f >= 48f)
    }

    @Test fun theBandAboveTheUnderCounterItemsClosesItAndOverlapsNothing() {
        val band = RoomGeometry.closeBands.getValue(Zone.UnderCounter)
        assertEquals(76f, band.h)
        assertEquals(RoomGeometry.spec(Zone.UnderCounter).shelfTops.first(), band.bottom) // ends where its items start
        RoomGeometry.allSlots().forEach { (zone, slot) -> assertFalse(band.overlaps(slot), "band overlaps a $zone slot $slot") }
        RoomGeometry.closeAreas.forEach { (door, a) -> assertFalse(band.overlaps(a), "band overlaps $door close area $a") }
        // A tap in the band closes the under-counter; just above, below or beside it does nothing.
        assertEquals(Zone.UnderCounter, RoomGeometry.closeBandAt(band.x + band.w / 2, band.y + band.h / 2))
        assertEquals(Zone.UnderCounter, RoomGeometry.closeBandAt(band.x, band.y))
        assertEquals(null, RoomGeometry.closeBandAt(band.x + 10f, band.y - 0.5f)) // counter's lower slots
        assertEquals(null, RoomGeometry.closeBandAt(band.x + 10f, band.bottom)) // the under-counter's first slot
        assertEquals(null, RoomGeometry.closeBandAt(band.x - 0.5f, band.y + 30f)) // its left hinge strip / door edge
        assertEquals(null, RoomGeometry.closeBandAt(band.right, band.y + 30f)) // its right hinge strip
    }

    /** A pantry like the one on the phone: items in several zones, use-bys from past to none. */
    private fun mixedPantry(): List<PantryEntry> = listOf(
        e("Milk", location = "fridge", useBy = today.plus(1, kotlinx.datetime.DateTimeUnit.DAY)),
        e("Ham", location = "fridge", useBy = today.plus(-1, kotlinx.datetime.DateTimeUnit.DAY)), // past use-by
        e("Yoghurt", location = "fridge", useBy = today.plus(3, kotlinx.datetime.DateTimeUnit.DAY)), // last soon day
        e("Cheese", location = "fridge", useBy = today.plus(4, kotlinx.datetime.DateTimeUnit.DAY)), // not yet
        e("Bananas", location = "counter", useBy = today),
        e("Peas", location = "freezer", useBy = today.plus(2, kotlinx.datetime.DateTimeUnit.DAY)),
        e("Bread", location = "bag", useBy = today.plus(1, kotlinx.datetime.DateTimeUnit.DAY)),
        e("Rice", location = "cupboard"), // no use-by
        e("Cream", location = "fridge", qty = 0.0, useBy = today), // none left
    )

    @Test fun theDoorBadgeCountsExactlyWhatTheEatSoonTabLists() {
        val pantry = mixedPantry()
        val tab = pantry.eatSoonEntries(today)
        assertEquals(listOf("Ham", "Bananas", "Milk", "Bread", "Peas", "Yoghurt"), tab.map { it.product.name }) // soonest first
        val layout = roomLayout(pantry, today)
        assertEquals(tab.size, layout.soon) // the whole pantry, not just the fridge
        assertEquals(tab.size, pantry.eatSoonCount(today)) // the mascot's count too
        assertEquals(0, roomLayout(emptyList(), today).soon)
    }

    @Test fun theRedDotIsOnExactlyTheTilesInTheEatSoonList() {
        val pantry = mixedPantry()
        val layout = roomLayout(pantry, today)
        assertEquals(pantry.size, layout.tiles.size) // all shown, none behind "+N"
        assertEquals(
            pantry.eatSoonEntries(today).map { it.stock.id }.toSet(),
            layout.tiles.filter { it.soon }.map { it.entry.stock.id }.toSet(),
        )
    }

    @Test fun theFridgePeekShowsTheFridgesActualItemsWithTheirTilePictures() {
        val ranch = e("Heinz Ranch sauce", location = "fridge", order = 0).let {
            it.copy(product = it.product.copy(officialImageUrl = "https://images.openfoodfacts.org/ranch.jpg"))
        }
        val mayo = e("Truffle Mayo", location = "fridge", order = 1).let {
            it.copy(stock = it.stock.copy(userPhotoPath = "/photos/mayo.jpg", showOwnPhoto = true))
        }
        val beans = e("Baked beans", location = "cupboard")
        val layout = roomLayout(listOf(ranch, mayo, beans), today)
        assertEquals(listOf(ranch, mayo), layout.fridgePeek())
        val tilePictures = layout.inZone(Zone.Fridge).map { app.mypantry.fridge.ui.room.roomPicture(it.entry) }
        val peekPictures = layout.fridgePeek().map { app.mypantry.fridge.ui.room.roomPicture(it) }
        assertEquals(tilePictures, peekPictures)
        assertEquals(
            listOf(
                app.mypantry.fridge.ui.room.RoomPicture.Image("https://images.openfoodfacts.org/ranch.jpg"),
                app.mypantry.fridge.ui.room.RoomPicture.Image("/photos/mayo.jpg"),
            ),
            peekPictures,
        )
        // At most 6, in the order the fridge shows them.
        val full = List(9) { e("Thing $it", location = "fridge", order = it.toLong()) }
        assertEquals(full.take(6), roomLayout(full, today).fridgePeek())
    }

    @Test fun anEmptyFridgePeeksAtNothing() {
        assertEquals(emptyList(), roomLayout(listOf(e("Rice", location = "cupboard")), today).fridgePeek())
        assertEquals(emptyList(), roomLayout(emptyList(), today).fridgePeek())
    }

    @Test fun aPictureFallsBackFromPhotoToDrawingToEmoji() {
        val milk = e("Milk", location = "fridge").let { it.copy(product = it.product.copy(officialImageUrl = "https://x/milk.jpg")) }
        assertEquals(app.mypantry.fridge.ui.room.RoomPicture.Image("https://x/milk.jpg"), app.mypantry.fridge.ui.room.roomPicture(milk))
        // The image failed to load: the drawn icon, as on the tile.
        assertTrue(app.mypantry.fridge.ui.room.roomPicture(milk, setOf("https://x/milk.jpg")) is app.mypantry.fridge.ui.room.RoomPicture.Icon)
        assertEquals(app.mypantry.fridge.ui.room.RoomPicture.Emoji("📦"), app.mypantry.fridge.ui.room.roomPicture(e("Zzyzx")))
    }

    @Test fun roomPictureOrderIsPhotoThenDrawingThenFoodEmojiThenCategoryEmoji() {
        fun pic(entry: PantryEntry, failed: Set<String>? = emptySet()) = app.mypantry.fridge.ui.room.roomPicture(entry, failed)
        fun withPhoto(entry: PantryEntry) = entry.copy(stock = entry.stock.copy(userPhotoPath = "/photos/x.jpg"))
        // 1. A real photo wins, even over a drawing.
        assertEquals(app.mypantry.fridge.ui.room.RoomPicture.Image("/photos/x.jpg"), pic(withPhoto(e("Bananas"))))
        assertEquals(app.mypantry.fridge.ui.room.RoomPicture.Image("/photos/x.jpg"), pic(withPhoto(e("Steak"))))
        // 2. One of the 17 drawn room foods wins over the emoji (bananas have both).
        assertEquals(app.mypantry.fridge.ui.room.RoomPicture.Icon(FoodIcon.Bananas), pic(e("Bananas")))
        assertEquals(app.mypantry.fridge.ui.room.RoomPicture.Icon(FoodIcon.Chicken), pic(e("Chicken breasts")))
        // 3. A recognised food without a drawing: its own colour emoji.
        assertEquals(app.mypantry.fridge.ui.room.RoomPicture.FoodEmoji("🥩"), pic(e("Steak")))
        assertEquals(app.mypantry.fridge.ui.room.RoomPicture.FoodEmoji("🍄"), pic(e("Chestnut mushrooms")))
        assertEquals(app.mypantry.fridge.ui.room.RoomPicture.FoodEmoji("🥒"), pic(e("Cucumber")))
        assertEquals(app.mypantry.fridge.ui.room.RoomPicture.FoodEmoji("🍅"), pic(e("Cherry tomatoes")))
        assertEquals(app.mypantry.fridge.ui.room.RoomPicture.FoodEmoji("🐟"), pic(e("Salmon fillets")))
        // A photo that failed to load falls through the same way; pictures off (null) too.
        assertEquals(app.mypantry.fridge.ui.room.RoomPicture.FoodEmoji("🥩"), pic(withPhoto(e("Steak")), setOf("/photos/x.jpg")))
        assertEquals(app.mypantry.fridge.ui.room.RoomPicture.FoodEmoji("🥩"), pic(withPhoto(e("Steak")), null))
        // 4. Nothing recognised: the category's emoji, as before.
        assertEquals(app.mypantry.fridge.ui.room.RoomPicture.Emoji("📦"), pic(e("Kimchi")))
        assertEquals(app.mypantry.fridge.ui.room.RoomPicture.Emoji("📦"), pic(e("Hummus pot")))
        assertEquals(app.mypantry.fridge.ui.room.RoomPicture.Emoji("📦"), pic(e("")))
    }
}
