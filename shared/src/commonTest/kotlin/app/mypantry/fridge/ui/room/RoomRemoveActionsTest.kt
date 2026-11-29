package app.mypantry.fridge.ui.room

import app.mypantry.fridge.db.Category
import app.mypantry.fridge.db.Product
import app.mypantry.fridge.db.StockItem
import app.mypantry.fridge.domain.CategoryNames
import app.mypantry.fridge.domain.PantryEntry
import app.mypantry.fridge.domain.RoomGeometry
import app.mypantry.fridge.domain.RoomTile
import app.mypantry.fridge.domain.Zone
import app.mypantry.fridge.ui.ItemForm
import app.mypantry.fridge.ui.useWithinSuggestion
import app.mypantry.fridge.ui.withSuggestedUseBy
import app.mypantry.fridge.ui.withUseThis
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** v1.1 in the kitchen room: Use up / Delete for TalkBack, and no "best within" for freezer food. */
class RoomRemoveActionsTest {
    private val today = LocalDate(2026, 11, 29)
    private fun tile(zone: Zone) = RoomTile(
        PantryEntry(
            StockItem(1, 1, 1.0, null, today, null, null, null, "", false, null, zone.stored, 0),
            Product(1, "Milk", "", "", null, 3, null, null), CategoryNames.DAIRY, "🥛", 2,
        ),
        zone, RoomGeometry.slot(zone, 0), soon = false,
    )

    @Test fun everyTileCanBeUsedUpOrDeletedFromTalkBack() {
        val labels = tileActionLabels(tile(Zone.Fridge)).map { it.first }
        assertEquals(Zone.entries.size - 1 + 2, labels.size)
        assertEquals(listOf("Use up Milk", "Delete Milk"), labels.takeLast(2))
        assertEquals(TileAction.Delete, tileActionLabels(tile(Zone.Bag)).last().second)
        assertEquals(Zone.entries.size - 1, tileActionLabels(tile(Zone.Fridge), removable = false).size)
    }

    private val cats = listOf(Category(1, CategoryNames.FRUIT_VEG, "🥦", 0), Category(2, CategoryNames.MEAT_FISH, "🥩", 1))

    @Test fun nothingIsSuggestedForWhatTheRoomPutsOrKeepsInTheFreezer() {
        // Auto-placed in the freezer (its suggested home): no suggestion, like the Frozen category.
        assertNull(ItemForm(name = "Ice lolly", categoryId = 1).withSuggestedUseBy(cats).useByDays)
        // Fresh food auto-placed in the fridge still gets one.
        assertEquals(2L, ItemForm(name = "Chicken breasts", categoryId = 2).withSuggestedUseBy(cats).useByDays)
        // An item you keep in the freezer: no hint and "Use this" does nothing.
        val frozenChicken = ItemForm(stockId = 4, name = "Chicken breasts", categoryId = 2, addedOn = today)
        assertNull(frozenChicken.useWithinSuggestion(cats, Zone.Freezer))
        assertEquals(frozenChicken, frozenChicken.withUseThis(cats, Zone.Freezer))
        assertEquals(2L, frozenChicken.withUseThis(cats, Zone.Fridge).useByDays)
    }
}
