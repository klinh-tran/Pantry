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

    @Test fun talkBackLabel() = assertEquals("Add item", AddButtonSpace.LABEL)

    @Test fun plusIsALineIcon() {
        assertEquals("Plus", LineIcons.Plus.name)
        assertEquals(24f, LineIcons.Plus.viewportWidth)
    }
}
