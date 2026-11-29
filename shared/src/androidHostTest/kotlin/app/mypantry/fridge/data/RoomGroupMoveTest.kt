package app.mypantry.fridge.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.mypantry.fridge.data.db.createDatabase
import app.mypantry.fridge.data.repo.CategoryRepo
import app.mypantry.fridge.data.repo.MoveResult
import app.mypantry.fridge.data.repo.ProductRepo
import app.mypantry.fridge.data.repo.StockRepo
import app.mypantry.fridge.db.PantryDatabase
import app.mypantry.fridge.domain.CategoryNames
import app.mypantry.fridge.domain.Zone
import app.mypantry.fridge.domain.roomLayout
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Moving a Room tile that groups several batches, against a real database. */
class RoomGroupMoveTest {
    private val db: PantryDatabase = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).let { PantryDatabase.Schema.create(it); createDatabase(it) }
    private val categories = CategoryRepo(db).apply { seedIfEmpty() }
    private val products = ProductRepo(db)
    private val stock = StockRepo(db)
    private val today = LocalDate(2026, 11, 29)
    private fun cat(name: String) = categories.all().first { it.name == name }.id

    private fun batch(name: String, zone: Zone, order: Long? = null, brand: String = "", useByDays: Long? = null): Long =
        stock.add(products.findOrCreate(name, cat(CategoryNames.FRUIT_VEG), brand), today, location = zone, shelfOrder = order, useByDays = useByDays)

    private fun place(id: Long) = stock.byId(id)!!.let { it.location to it.shelfOrder }
    private fun room() = roomLayout(runBlocking { stock.observeEntries().first() }, today)

    @Test fun aDraggedGroupMovesEveryBatchInOneUndo() {
        val a = batch("Cucumber", Zone.Bag, 0)
        val b = batch("Cucumber", Zone.Bag, 1, brand = "Tesco")
        val c = batch("Cucumber", Zone.Bag, 2)
        val apple = batch("Apples", Zone.Bag, 3)
        val r = assertIs<MoveResult.Moved>(stock.moveBatchesToSpot(listOf(a, b, c), Zone.Fridge, products))
        listOf(a, b, c).forEach { assertEquals("fridge", place(it).first) }
        assertEquals(1, listOf(a, b, c).map { place(it).second }.toSet().size)
        assertEquals("bag", place(apple).first)
        val tile = room().inZone(Zone.Fridge).single()
        assertEquals(3, tile.batches.size)
        // One snapshot puts all three back.
        assertTrue(stock.restorePlaces(r.snapshot, products))
        assertEquals(listOf("bag" to 0L, "bag" to 1L, "bag" to 2L), listOf(a, b, c).map(::place))
    }

    @Test fun aDropIntoTheSameFoodJoinsItsTile() {
        val cheese = batch("Cheddar", Zone.Fridge, 0)
        val fridgeCucumber = batch("Cucumber", Zone.Fridge, 1)
        val bagCucumber = batch("Cucumber", Zone.Bag, 0)
        stock.moveToSpot(bagCucumber, Zone.Fridge, products)
        assertEquals("fridge" to 1L, place(bagCucumber)) // took the cucumber tile's order
        assertEquals("fridge" to 0L, place(cheese)) // nothing else moved
        assertEquals("fridge" to 1L, place(fridgeCucumber))
        val tiles = room().inZone(Zone.Fridge)
        assertEquals(2, tiles.size)
        assertEquals(setOf(fridgeCucumber, bagCucumber), tiles.single { it.grouped }.batches.map { it.stock.id }.toSet())
    }

    @Test fun moveOneBatchOutOfAGroup() {
        val a = batch("Peas", Zone.Fridge, 0)
        val b = batch("Peas", Zone.Fridge, 0)
        stock.moveToSpot(b, Zone.Freezer, products)
        val layout = room()
        assertFalse(layout.inZone(Zone.Fridge).single().grouped)
        assertEquals(a, layout.inZone(Zone.Fridge).single().entry.stock.id)
        assertEquals(b, layout.inZone(Zone.Freezer).single().entry.stock.id)
    }

    @Test fun usingUpTheEatFirstBatchLeavesANormalTile() {
        val soon = batch("Cucumber", Zone.Fridge, 0, useByDays = 1)
        val later = batch("Cucumber", Zone.Fridge, 0, useByDays = 6)
        val group = room().inZone(Zone.Fridge).single()
        assertEquals(soon, group.entry.stock.id) // the tile's Use up acts on this one
        stock.useUp(group.entry.stock.id)
        val t = room().inZone(Zone.Fridge).single()
        assertFalse(t.grouped)
        assertEquals(later, t.entry.stock.id)
    }

    @Test fun undoingADeleteOfAGroupsFirstBatchPutsTheTileBack() {
        batch("Cheddar", Zone.Fridge, 1)
        val early = batch("Cucumber", Zone.Fridge, 0, useByDays = 1) // the tile sits here (top left) and eats first
        val late = batch("Cucumber", Zone.Fridge, 2000, useByDays = 5)
        val before = room().inZone(Zone.Fridge).map { it.key to it.slot }
        val group = room().inZone(Zone.Fridge).single { it.grouped }
        assertEquals(early, group.entry.stock.id) // Delete on the tile acts on this batch
        stock.moveToBin(early, 1L)
        assertFalse(room().inZone(Zone.Fridge).any { it.grouped }) // one cucumber left: a normal tile
        // Undo (the view model's undoBinned calls restoreReporting): every order and slot as before.
        val r = stock.restoreReporting(early)!!
        assertEquals("fridge" to 0L, place(early))
        assertEquals("fridge" to 2000L, place(late))
        assertEquals(before, room().inZone(Zone.Fridge).map { it.key to it.slot })
        assertEquals(null, app.mypantry.fridge.domain.restoredText(r.name, r.zone!!, r.spot!!))
    }
}
