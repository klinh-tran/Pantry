package app.mypantry.fridge.domain

import kotlin.test.Test
import kotlin.test.assertEquals

/** Sauces in the room: their own colour emoji on tiles, and the cupboard as home (fridge when fresh). */
class RoomSaucesTest {
    @Test fun sauceTilesGetAColourEmoji() {
        val seen = listOf("Tomato ketchup", "Pasta sauce", "Sriracha", "Sweet chilli sauce", "Mayonnaise", "Brown sauce", "Salad cream")
            .map { itemEmojiFor(it) }
        assertEquals(listOf("🍅", "🍅", "🌶️", "🌶️", "🫙", "🫙", "🫙"), seen)
        assertEquals("🫒", itemEmojiFor("Olive oil")) // oils keep theirs
    }

    @Test fun saucesLiveInTheCupboardUnlessFresh() {
        assertEquals(Zone.Cupboard, suggestedHome(CategoryNames.SAUCES, "Tomato ketchup"))
        assertEquals(Zone.Cupboard, suggestedHome(CategoryNames.SAUCES, "Green pesto"))
        assertEquals(Zone.Fridge, suggestedHome(CategoryNames.SAUCES, "Fresh pesto"))
        assertEquals(Zone.Fridge, suggestedHome(CategoryNames.SAUCES, "Chilled garlic aioli"))
        assertEquals(Zone.Cupboard, suggestedHome(null, "Brown sauce")) // no category: the name's suggestion
        assertEquals(Zone.Freezer, suggestedHome(CategoryNames.SAUCES, "Frozen pesto cubes"))
    }
}
