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

    @Test fun talkBackLabel() = assertEquals("Add items", AddButtonSpace.LABEL)

    @Test fun plusIsALineIcon() {
        assertEquals("Plus", LineIcons.Plus.name)
        assertEquals(24f, LineIcons.Plus.viewportWidth)
    }
}
