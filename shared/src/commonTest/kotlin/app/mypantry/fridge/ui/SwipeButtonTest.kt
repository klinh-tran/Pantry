package app.mypantry.fridge.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SwipeButtonTest {
    @Test fun labelsGrowWithTheFontSettingButStopBeforeTheyWouldWrap() {
        assertEquals(14f, swipeLabelSize(1f))
        assertEquals(14f, swipeLabelSize(0.85f)) // never smaller than normal
        assertEquals(14f * 1.15f, swipeLabelSize(1.15f), 0.001f)
        assertEquals(14f * SWIPE_LABEL_MAX_SCALE, swipeLabelSize(2f), 0.001f) // 200%: capped
    }

    @Test fun theWidestLabelFitsOnOneLineBesideItsIconAtTheLargestSize() {
        // "Use up"/"Delete" is under 0.72 em per letter even in wide fonts; each half has its icon, a gap and padding each side.
        val widest = maxOf("Use up".length, "Delete".length) * 0.72f * swipeLabelSize(3f)
        val room = SWIPE_BUTTON_WIDTH.value - 2 * SWIPE_HALF_PADDING.value - SWIPE_ICON_SIZE.value - SWIPE_ICON_GAP.value
        assertTrue(widest <= room, "$widest dp in $room dp")
    }
}
