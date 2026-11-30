package app.mypantry.fridge.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The round + in the top bar: a big enough target, a clear label, and no space kept for it below the lists. */
class AddButtonTest {
    @Test fun touchTargetIsAtLeast48dp() = assertTrue(AddButtonSpace.SIZE_DP >= 48)

    @Test fun fitsTheTopBar() = assertTrue(AddButtonSpace.SIZE_DP <= 48, "a 64 dp top bar holds a 48 dp button")

    @Test fun listsKeepNoRoomForAFloatingButton() {
        assertTrue(AddButtonSpace.LIST_BOTTOM_DP <= 16, "list bottom padding")
        assertTrue(AddButtonSpace.PAGES_BOTTOM_DP <= 8, "pages arrows/dots row sits just above the tabs")
    }

    @Test fun roomBarStillFitsAtLargeFont() {
        // dp at 1x: "Put away" pill is about 96 dp wide at 100% font and about 156 dp at 200%;
        // the round + (full screen only) and the "⋯" button are fixed 48 dp; 12 dp gaps. A 360 dp wide phone fits one row.
        val gap = 12
        assertEquals(listOf(listOf(0, 1, 2)), app.mypantry.fridge.domain.packRows(listOf(156, 48, 48), 360, gap))
        assertEquals(listOf(listOf(0, 1, 2)), app.mypantry.fridge.domain.packRows(listOf(96, 48, 48), 360, gap))
        // Narrower than that (a Z Flip cover screen or a split window), it wraps onto a second row instead of overlapping.
        val rows = app.mypantry.fridge.domain.packRows(listOf(156, 48, 48), 200, gap)
        assertEquals(listOf(0, 1, 2), rows.flatten())
        rows.forEach { r -> assertTrue(r.sumOf { listOf(156, 48, 48)[it] } + gap * (r.size - 1) <= 200) }
    }

    @Test fun talkBackLabel() = assertEquals("Add items", AddButtonSpace.LABEL)

    @Test fun plusIsALineIcon() {
        assertEquals("Plus", LineIcons.Plus.name)
        assertEquals(24f, LineIcons.Plus.viewportWidth)
    }
}
