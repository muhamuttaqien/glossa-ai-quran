package com.muttaqien.glossaquran

import org.junit.Assert.*
import org.junit.Test

class GlossaNoticesTest {
    @Test fun playerClearanceTracksProgressErrorsAndLongerMessages() {
        for (density in 1..4) {
            val height = 720 * density
            val gap = 16 * density
            for (panel in listOf(100, 124, 172)) {
                for (label in listOf(40, 60, 100)) {
                    val y = requireNotNull(noticeTop(height, label * density, panel * density, 0, 104 * density, gap))
                    assertEquals(height - panel * density, y + label * density + gap)
                }
            }
        }
    }

    @Test fun startsAboveThePlayerAreaAndScalesDownForShortWindows() {
        assertEquals(560, noticeTop(720, 40, 0, 0, 104, 16))
        assertEquals(124, noticeTop(240, 40, 0, 0, 104, 16))
        assertEquals(0, noticeTop(120, 100, 0, 0, 104, 16))
    }

    @Test fun tallerSheetWinsAndNeverPlacesTextAcrossControls() {
        assertEquals(224, noticeTop(720, 60, 124, 420, 104, 16))
        assertEquals(0, noticeTop(200, 68, 124, 0, 104, 16))
        assertNull(noticeTop(320, 60, 124, 300, 104, 16))
        assertEquals(120, noticeTop(320, 60, 124, 0, 104, 16))
    }

    @Test fun oldNoticesCannotDismissNewerMessagesEvenWithIdenticalText() {
        val notices = NoticeState()
        val first = notices.show("Juz 2 • Hizb 1")
        val latest = notices.show(first.message)
        notices.dismiss(first)
        assertSame(latest, notices.current)
        assertEquals(2000L, latest.durationMillis)
        val library = notices.show("Items deleted: 3", long = true)
        notices.dismiss(latest)
        assertSame(library, notices.current)
        assertEquals(3500L, library.durationMillis)
        notices.dismiss(library)
        assertNull(notices.current)
    }
}
