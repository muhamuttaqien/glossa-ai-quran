package com.muttaqien.glossaquran

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Test

class AyahQuickActionsTest {
    private val menu = IntSize(156, 52)
    private val window = IntSize(400, 800)
    private val page = IntRect(20, 80, 380, 720)

    @Test fun pressCoordinatesStayPhysicalInBothLayoutDirections() {
        for (direction in LayoutDirection.entries) {
            val position = AyahMenuPosition(Offset(120f, 200f), gap = 32, inset = 8)
            assertEquals(IntOffset(62, 196), position.calculatePosition(page, window, direction, menu))
        }
    }

    @Test fun firstLineOpensBelowAndSideEdgesStayInsideReader() {
        val first = AyahMenuPosition(Offset(2f, 10f), gap = 32, inset = 8)
        val last = AyahMenuPosition(Offset(359f, 630f), gap = 32, inset = 8)
        assertEquals(IntOffset(28, 122), first.calculatePosition(page, window, LayoutDirection.Ltr, menu))
        assertEquals(IntOffset(216, 626), last.calculatePosition(page, window, LayoutDirection.Rtl, menu))
    }

    @Test fun shortLandscapeWindowClipsTheAnchorBeforePositioning() {
        val position = AyahMenuPosition(Offset(750f, 65f), gap = 32, inset = 8)
        assertEquals(IntOffset(636, 60), position.calculatePosition(
            IntRect(0, 0, 900, 280), IntSize(800, 120), LayoutDirection.Ltr, menu
        ))
    }
}
