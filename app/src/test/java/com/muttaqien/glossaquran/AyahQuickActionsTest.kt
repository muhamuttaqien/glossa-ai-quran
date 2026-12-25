package com.muttaqien.glossaquran

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Test

class AyahQuickActionsTest {
    private val menu = IntSize(148, 48)
    private val window = IntSize(400, 800)
    private val page = IntRect(20, 80, 380, 720)

    @Test fun longPressHighlightsBeforeBookmarkAndSavingSurvivesDismissal() {
        val ref = VerseReference(2, 255)
        val verses = listOf(ref)
        assertEquals(setOf(ref), pageHighlightRefs(verses, emptySet(), ref))
        assertEquals(emptySet<VerseReference>(), pageHighlightRefs(verses, emptySet(), null))
        assertEquals(setOf(ref), pageHighlightRefs(verses, setOf("2:255"), ref))
        assertEquals(setOf(ref), pageHighlightRefs(verses, setOf("2:255"), null))
    }

    @Test fun sharedPageKeepsDistinctBookmarksAndOnlyShowsVisibleVerses() {
        val a = VerseReference(112, 1)
        val b = VerseReference(113, 1)
        val c = VerseReference(114, 1)
        val verses = listOf(a, b, c)
        val saved = setOf("111:1", "112:1", "114:1")
        assertEquals(setOf(a, b, c), pageHighlightRefs(verses, saved, b))
        assertEquals(setOf(a, c), pageHighlightRefs(verses, saved, VerseReference(111, 1)))
        assertEquals(setOf(c), pageHighlightRefs(verses, saved - "112:1", null))
    }

    @Test fun pressCoordinatesStayPhysicalInBothLayoutDirections() {
        for (direction in LayoutDirection.entries) {
            val position = AyahMenuPosition(Offset(120f, 200f), gap = 32, inset = 8)
            assertEquals(IntOffset(66, 200), position.calculatePosition(page, window, direction, menu))
        }
    }

    @Test fun firstLineOpensBelowAndSideEdgesStayInsideReader() {
        val first = AyahMenuPosition(Offset(2f, 10f), gap = 32, inset = 8)
        val last = AyahMenuPosition(Offset(359f, 630f), gap = 32, inset = 8)
        assertEquals(IntOffset(28, 122), first.calculatePosition(page, window, LayoutDirection.Ltr, menu))
        assertEquals(IntOffset(224, 630), last.calculatePosition(page, window, LayoutDirection.Rtl, menu))
    }

    @Test fun shortLandscapeWindowClipsTheAnchorBeforePositioning() {
        val position = AyahMenuPosition(Offset(750f, 65f), gap = 32, inset = 8)
        assertEquals(IntOffset(644, 64), position.calculatePosition(
            IntRect(0, 0, 900, 280), IntSize(800, 120), LayoutDirection.Ltr, menu
        ))
    }
}
