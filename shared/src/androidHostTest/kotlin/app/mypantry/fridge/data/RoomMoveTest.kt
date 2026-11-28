package app.mypantry.fridge.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.mypantry.fridge.data.db.createDatabase
import app.mypantry.fridge.data.repo.CategoryRepo
import app.mypantry.fridge.data.repo.MoveResult
import app.mypantry.fridge.data.repo.ProductRepo
import app.mypantry.fridge.data.repo.StockRepo
import app.mypantry.fridge.db.PantryDatabase
import app.mypantry.fridge.domain.CategoryNames
import app.mypantry.fridge.domain.RoomGeometry
import app.mypantry.fridge.domain.Zone
import app.mypantry.fridge.domain.roomLayout
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Moving items in the kitchen room, "Put away", and undoing both, against a real database. */
class RoomMoveTest {
    private val db: PantryDatabase = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).let { PantryDatabase.Schema.create(it); createDatabase(it) }
    private val categories = CategoryRepo(db).apply { seedIfEmpty() }
    private val products = ProductRepo(db)
    private val stock = StockRepo(db)
    private val today = LocalDate(2026, 11, 28)
    private fun cat(name: String) = categories.all().first { it.name == name }.id

    private fun item(name: String, category: String, zone: Zone?, order: Long? = null): Long =
        stock.add(products.insert(name, cat(category)), today, location = zone, shelfOrder = order)

    private fun place(id: Long) = stock.byId(id)!!.let { it.location to it.shelfOrder }
    private fun home(stockId: Long) = products.byId(stock.byId(stockId)!!.productId)!!.home
    private fun center(zone: Zone, index: Int) = RoomGeometry.slot(zone, index).let { it.x + it.w / 2 to it.y + it.h / 2 }

    @Test fun dropRemembersTheHomeAndUndoPutsEverythingBack() {
        val milk = item("Milk", CategoryNames.DAIRY, Zone.Bag)
        val cheese = item("Cheddar", CategoryNames.DAIRY, Zone.Fridge, 0)
        val (x, y) = center(Zone.Freezer, 0)
        val r = assertIs<MoveResult.Moved>(stock.moveToSpot(milk, Zone.Freezer, products, x, y))
        assertEquals("freezer" to 0L, place(milk))
        assertEquals("freezer", home(milk))
        assertEquals(0, r.hiddenWithItem)
        stock.restorePlaces(r.snapshot, products)
        assertEquals("bag" to 0L, place(milk))
        assertNull(home(milk)) // the remembered home is put back too (none)
        assertEquals("fridge" to 0L, place(cheese))
    }

    @Test fun theBagIsNeverAHome() {
        val milk = item("Milk", CategoryNames.DAIRY, Zone.Fridge, 0)
        stock.moveToSpot(milk, Zone.Counter, products)
        assertEquals("counter", home(milk))
        stock.moveToSpot(milk, Zone.Bag, products)
        assertEquals("bag", place(milk).first)
        assertEquals("counter", home(milk))
    }

    @Test fun dropWithinAZoneRenumbersAndUndoRestoresTheOrder() {
        val a = item("Apples", CategoryNames.FRUIT_VEG, Zone.Counter, 0)
        val b = item("Bananas", CategoryNames.FRUIT_VEG, Zone.Counter, 1)
        val c = item("Bread", CategoryNames.BAKERY, Zone.Counter, 2)
        // Bread to the front of the top shelf (left of the apples).
        val r = assertIs<MoveResult.Moved>(stock.moveToSpot(c, Zone.Counter, products, 215f, 320f))
        assertEquals(listOf(0L, 1L, 2L), listOf(place(c), place(a), place(b)).map { it.second })
        stock.restorePlaces(r.snapshot, products)
        assertEquals(listOf(0L, 1L, 2L), listOf(place(a), place(b), place(c)).map { it.second })
    }

    @Test fun droppingWhereItAlreadyIsChangesNothing() {
        val a = item("Apples", CategoryNames.FRUIT_VEG, Zone.Counter, 0)
        val (x, y) = center(Zone.Counter, 0)
        assertEquals(MoveResult.Unchanged, stock.moveToSpot(a, Zone.Counter, products, x, y))
        assertEquals(MoveResult.Gone, stock.moveToSpot(9_999, Zone.Counter, products, x, y))
    }

    @Test fun aFullZoneTakesTheItemBehindPlusN() {
        val bag = List(3) { item("Thing $it", CategoryNames.OTHER, Zone.Bag) }
        val milk = item("Milk", CategoryNames.DAIRY, Zone.Fridge, 0)
        // Exactly full, then one more: the chip takes the last slot, so two are behind "+N".
        val (x, y) = center(Zone.Bag, 1)
        val r = assertIs<MoveResult.Moved>(stock.moveToSpot(milk, Zone.Bag, products, x, y))
        assertEquals(2, r.hiddenWithItem)
        val layout = roomLayout(runBlocking { stock.observeEntries().first() }, today)
        assertEquals(2, layout.overflow(Zone.Bag)!!.hidden)
        assertTrue(layout.tiles.none { it.entry.stock.id == milk })
        assertEquals(bag.take(2), layout.inZone(Zone.Bag).map { it.entry.stock.id })
        // "Move to…" (no point) also goes to the end.
        val eggs = item("Eggs", CategoryNames.DAIRY, Zone.Fridge, 1)
        val r2 = assertIs<MoveResult.Moved>(stock.moveToSpot(eggs, Zone.Bag, products))
        assertEquals(3, r2.hiddenWithItem)
    }

    @Test fun putAwaySendsEverythingHomeWithOneUndo() {
        val milk = item("Milk", CategoryNames.DAIRY, Zone.Bag)
        val peas = item("Frozen peas", CategoryNames.FROZEN, Zone.Bag)
        val cheese = item("Cheddar", CategoryNames.DAIRY, Zone.Fridge, 0)
        val butter = item("Butter", CategoryNames.DAIRY, Zone.Fridge, 1)
        stock.moveToSpot(butter, Zone.Counter, products) // remembered: counter
        val beforeHomes = listOf(milk, peas, cheese, butter).map(::home)
        stock.moveToSpot(butter, Zone.Bag, products)
        val before = listOf(milk, peas, cheese, butter).map(::place)

        val r = stock.putAway()!!
        assertEquals(3, r.moved)
        assertEquals("fridge", place(milk).first)
        assertEquals("freezer", place(peas).first)
        assertEquals("counter", place(butter).first) // the remembered home, not the suggestion
        assertEquals("fridge" to 0L, place(cheese)) // already home: keeps its place, newcomers after it
        assertEquals(1L, place(milk).second)
        assertEquals(beforeHomes, listOf(milk, peas, cheese, butter).map(::home)) // suggestions aren't remembered

        assertNull(stock.putAway()) // everything is already in its place
        stock.restorePlaces(r.snapshot, products)
        assertEquals(before, listOf(milk, peas, cheese, butter).map(::place))
    }

    @Test fun putAwayPlacesItemsWithNoPlaceYet() {
        val milk = item("Milk", CategoryNames.DAIRY, null)
        assertEquals(1, stock.putAway()!!.moved)
        assertEquals("fridge", place(milk).first)
    }

    @Test fun undoSkipsLinesUsedUpMeanwhile() {
        val milk = item("Milk", CategoryNames.DAIRY, Zone.Bag)
        val r = assertIs<MoveResult.Moved>(stock.moveToSpot(milk, Zone.Fridge, products))
        db.stockItemQueries.delete(milk)
        stock.restorePlaces(r.snapshot, products) // no crash, nothing comes back
        assertNull(stock.byId(milk))
    }

    // ---------- Reset room ----------

    @Test fun resetSendsEverythingToItsSuggestedPlaceAndForgetsHomes() {
        val milk = item("Milk", CategoryNames.DAIRY, Zone.Fridge, 0)
        val butter = item("Butter", CategoryNames.DAIRY, Zone.Fridge, 1)
        val bananas = item("Bananas", CategoryNames.FRUIT_VEG, Zone.Bag)
        stock.moveToSpot(butter, Zone.Counter, products) // remembered: counter
        stock.moveToSpot(milk, Zone.Freezer, products) // remembered: freezer
        val before = listOf(milk, butter, bananas).map(::place)
        val homesBefore = listOf(milk, butter, bananas).map(::home)

        val r = stock.resetRoom()!!
        assertEquals(3, r.moved)
        assertEquals("fridge", place(milk).first)
        assertEquals("fridge", place(butter).first) // suggested, not the remembered counter
        assertEquals("counter", place(bananas).first) // out of the bag
        assertEquals(listOf(null, null, null), listOf(milk, butter, bananas).map(::home))
        assertTrue(listOf(milk, butter, bananas).none { place(it).first == "bag" })

        stock.restorePlaces(r.snapshot, products)
        assertEquals(before, listOf(milk, butter, bananas).map(::place))
        assertEquals(homesBefore, listOf(milk, butter, bananas).map(::home))
    }

    @Test fun resetWithNothingToChange() {
        item("Milk", CategoryNames.DAIRY, Zone.Fridge, 0)
        item("Bananas", CategoryNames.FRUIT_VEG, Zone.Counter, 0)
        assertNull(stock.resetRoom())
    }

    @Test fun resetOnlyForgettingHomesStillCounts() {
        val milk = item("Milk", CategoryNames.DAIRY, Zone.Fridge, 0)
        products.setHome(stock.byId(milk)!!.productId, Zone.Fridge) // already in place, but remembered
        val r = stock.resetRoom()!!
        assertEquals(0, r.moved)
        assertNull(home(milk))
        stock.restorePlaces(r.snapshot, products)
        assertEquals("fridge", home(milk))
        stock.resetRoom()
        assertNull(stock.resetRoom()) // already reset: nothing left to change
    }

    @Test fun twoQuickMovesThenUndoOfTheFirstNeverPutsBackStalePlaces() {
        val a = item("Apples", CategoryNames.FRUIT_VEG, Zone.Counter, 0)
        val b = item("Bananas", CategoryNames.FRUIT_VEG, Zone.Counter, 1)
        val milk = item("Milk", CategoryNames.DAIRY, Zone.Bag, 0)
        // First move: milk to the front of the counter (apples and bananas shift along).
        val first = assertIs<MoveResult.Moved>(stock.moveToSpot(milk, Zone.Counter, products, 215f, 320f))
        // Second move, saved before the first one's Undo runs: bananas to the front.
        val second = assertIs<MoveResult.Moved>(stock.moveToSpot(b, Zone.Counter, products, 215f, 320f))
        val afterSecond = listOf(a, b, milk).map(::place) to listOf(a, b, milk).map(::home)
        // Undo of the first is refused and changes nothing.
        assertEquals(false, stock.restorePlaces(first.snapshot, products))
        assertEquals(afterSecond, listOf(a, b, milk).map(::place) to listOf(a, b, milk).map(::home))
        // The second move's own Undo still works and puts the counter back as the first move left it.
        assertTrue(stock.restorePlaces(second.snapshot, products))
        assertEquals(listOf(0L, 1L, 2L), listOf(place(milk), place(a), place(b)).map { it.second })
    }

    @Test fun undoStillWorksWhenALaterChangeTouchedSomethingElse() {
        val milk = item("Milk", CategoryNames.DAIRY, Zone.Bag, 0)
        val peas = item("Peas", CategoryNames.FROZEN, Zone.Bag, 1)
        val first = assertIs<MoveResult.Moved>(stock.moveToSpot(milk, Zone.Fridge, products))
        stock.moveToSpot(peas, Zone.Freezer, products) // a different zone, different lines
        assertTrue(stock.restorePlaces(first.snapshot, products))
        assertEquals("bag" to 0L, place(milk))
        assertEquals("freezer", place(peas).first)
    }

    @Test fun undoOfAMoveIsRefusedIfTheHomeWasChangedSince() {
        val milk = item("Milk", CategoryNames.DAIRY, Zone.Bag, 0)
        val first = assertIs<MoveResult.Moved>(stock.moveToSpot(milk, Zone.Fridge, products))
        products.setHome(stock.byId(milk)!!.productId, Zone.Counter) // e.g. a later move of another line of milk
        assertEquals(false, stock.restorePlaces(first.snapshot, products))
        assertEquals("counter", home(milk))
    }

    @Test fun undoOfPutAwayAndResetIsRefusedAfterALaterMove() {
        val milk = item("Milk", CategoryNames.DAIRY, Zone.Bag, 0)
        val put = assertNotNull(stock.putAway())
        stock.moveToSpot(milk, Zone.Cupboard, products)
        assertEquals(false, stock.restorePlaces(put.snapshot, products))
        assertEquals("cupboard", place(milk).first)
        val reset = assertNotNull(stock.resetRoom())
        stock.moveToSpot(milk, Zone.Counter, products)
        assertEquals(false, stock.restorePlaces(reset.snapshot, products))
        assertEquals("counter", place(milk).first)
    }
}
