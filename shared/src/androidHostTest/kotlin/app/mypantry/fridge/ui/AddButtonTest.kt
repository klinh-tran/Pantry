package app.mypantry.fridge.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The round + button: a big enough target, and the lists leave room so it never hides the last card. */
class AddButtonTest {
    @Test fun touchTargetIsAtLeast48dp() = assertTrue(AddButtonSpace.SIZE_DP >= 48)

    @Test fun listsAndPagesRowLeaveRoomForTheButton() {
        val needed = AddButtonSpace.SIZE_DP + AddButtonSpace.MARGIN_DP
        assertTrue(AddButtonSpace.LIST_BOTTOM_DP >= needed, "list bottom padding")
        assertTrue(AddButtonSpace.PAGES_BOTTOM_DP >= needed, "pages arrows/dots row")
    }

    @Test fun roomBarStillFitsAtLargeFont() {
        // dp at 1x: "Put away" pill is about 96 dp wide at 100% font and about 156 dp at 200%;
        // the round + and the "⋯" button are fixed 48 dp; 12 dp gaps. A 360 dp wide phone fits one row.
        val gap = 12
        assertEquals(listOf(listOf(0, 1, 2)), app.mypantry.fridge.domain.packRows(listOf(156, 48, 48), 360, gap))
        assertEquals(listOf(listOf(0, 1, 2)), app.mypantry.fridge.domain.packRows(listOf(96, 48, 48), 360, gap))
        // Narrower than that (a Z Flip cover screen or a split window), it wraps onto a second row instead of overlapping.
        val rows = app.mypantry.fridge.domain.packRows(listOf(156, 48, 48), 200, gap)
        assertEquals(listOf(0, 1, 2), rows.flatten())
        rows.forEach { r -> assertTrue(r.sumOf { listOf(156, 48, 48)[it] } + gap * (r.size - 1) <= 200) }
    }

    @Test fun talkBackLabel() = assertEquals("Add item", AddButtonSpace.LABEL)

    @Test fun plusIsALineIcon() {
        assertEquals("Plus", LineIcons.Plus.name)
        assertEquals(24f, LineIcons.Plus.viewportWidth)
    }
}
