package app.mypantry.fridge.ui

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Where an item row's −/+ goes: beside the text when there is room, under it at large font or on narrow screens. */
class ItemRowLayoutTest {
    // A row's inner width: Scroll = screen − 16×2 list − 12×2 card; Pages = screen − 12×2 page − 12×2 list − 12×2 card.
    private fun scroll(screen: Float) = screen - 56f
    private fun pages(screen: Float) = screen - 72f
    private val phones = listOf(360f, 384f, 412f) // small phone, Samsung default zoom, wide phone

    @Test fun besideTheTextOnPhonesAtNormalFont() {
        for (w in phones) {
            assertFalse(stepperBelow(scroll(w), 1f), "scroll $w")
            assertFalse(stepperBelow(pages(w), 1f), "pages $w")
            assertFalse(stepperBelow(pages(w), 1.3f), "pages $w at 130%")
        }
    }

    @Test fun underTheTextAtLargeFont() {
        for (w in phones) {
            assertTrue(stepperBelow(scroll(w), LARGE_FONT_SCALE), "scroll $w")
            assertTrue(stepperBelow(pages(w), 2f), "pages $w at 200%")
        }
    }

    @Test fun underTheTextOnANarrowScreen() {
        assertTrue(stepperBelow(scroll(280f), 1f))
        assertTrue(stepperBelow(pages(300f), 1f))
    }

    @Test fun boundary() {
        val edge = ItemRow.IMAGE_DP + ItemRow.GAP_DP + ItemRow.STEPPER_DP + ItemRow.MIN_TEXT_DP
        assertFalse(stepperBelow(edge, 1f), "exactly enough room: beside")
        assertTrue(stepperBelow(edge - 1f, 1f), "one dp short: under")
    }

    @Test fun stepperNeverShrinks() = assertTrue(ItemRow.STEPPER_DP >= 48f * 2 + 44f, "two 48 dp buttons and the count")
}
