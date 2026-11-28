package app.mypantry.fridge.domain

import app.mypantry.fridge.db.Product
import app.mypantry.fridge.db.StockItem
import kotlinx.datetime.LocalDate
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
        StockItem(id, id, qty, null, today, null, useBy, null, "", false, location, order),
        Product(id, name, "", "", null, 1, null, home), category, "📦", 0,
    )

    @Test fun storedPlaceElseHome() {
        assertEquals(Zone.Freezer, e("Milk", CategoryNames.DAIRY, location = "freezer").roomZone())
        assertEquals(Zone.Fridge, e("Milk", CategoryNames.DAIRY).roomZone()) // not placed yet: suggested home
        assertEquals(Zone.Counter, e("Milk", CategoryNames.DAIRY, home = "counter").roomZone()) // remembered home
        assertEquals(Zone.Fridge, e("Milk", CategoryNames.DAIRY, location = "attic").roomZone()) // unknown value
        assertEquals(Zone.Bag, e("Milk", CategoryNames.DAIRY, location = "bag").roomZone())
    }

    @Test fun oneTilePerBatchInShelfOrderThenId() {
        val a = e("Milk", location = "fridge", order = 2, id = 10)
        val b = e("Milk", location = "fridge", order = 0, id = 30)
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
}
