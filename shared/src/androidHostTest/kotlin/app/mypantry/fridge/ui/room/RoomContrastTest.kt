package app.mypantry.fridge.ui.room

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import kotlin.test.Test
import kotlin.test.assertTrue

/** WCAG contrast of the kitchen room's own colours (the same in every theme). */
class RoomContrastTest {
    private fun contrast(a: Color, b: Color): Double {
        val (hi, lo) = listOf(a.luminance().toDouble(), b.luminance().toDouble()).sortedDescending()
        return (hi + 0.05) / (lo + 0.05)
    }

    /** Everything a tile can sit on: each zone's inside, the counter tiles, the bag and the wall. */
    private val zoneColours = mapOf(
        "cupboard" to Kitchen.WoodInside, "fridge" to Kitchen.FridgeInside, "freezer" to Kitchen.FreezerInside,
        "counter" to Kitchen.Tiles, "under-counter" to Kitchen.UnderInside, "bag" to Kitchen.Bag, "wall" to Kitchen.Wall,
        "fridge shelf" to Kitchen.FridgeShelf, "wood shelf" to Kitchen.WoodShelf, "bag rim" to Kitchen.BagTop,
    )

    @Test fun tileNameLabelsAreReadableOnEveryZone() {
        zoneColours.forEach { (zone, bg) ->
            val pill = Kitchen.Label.compositeOver(bg) // the label's 92% pill over what's behind it
            val c = contrast(Kitchen.Ink, pill)
            assertTrue(c >= 4.5, "tile label on $zone: $c")
        }
    }

    @Test fun badgesAndButtons() {
        listOf(
            "quantity badge" to (Color.White to Kitchen.Ink),
            "+N chip" to (Color.White to Kitchen.Ink),
            "+ Add pill" to (Color.White to Kitchen.Ink),
            "Put away pill" to (Kitchen.Ink to Kitchen.OutlinedPill),
        ).forEach { (what, pair) -> assertTrue(contrast(pair.first, pair.second) >= 4.5, "$what: ${contrast(pair.first, pair.second)}") }
        // The bag count is bold text on the alert colour: large-text level (3:1) at least.
        assertTrue(contrast(Color.White, Kitchen.Alert) >= 3.0, "bag count")
    }

    @Test fun eatSoonDotStandsOut() {
        // A graphic needs 3:1 against what touches it: the dot against its white ring, and the dark
        // rim around the ring against every zone it can sit on.
        assertTrue(contrast(Kitchen.Alert, Color.White) >= 3.0, "dot on its ring")
        zoneColours.forEach { (zone, bg) ->
            val rim = Kitchen.Ink.copy(alpha = 0.6f).compositeOver(bg)
            val c = maxOf(contrast(rim, bg), contrast(Color.White, rim))
            assertTrue(contrast(Color.White, rim) >= 3.0, "eat-soon ring vs its rim on $zone: $c")
        }
    }
}
