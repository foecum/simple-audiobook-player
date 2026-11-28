package sap.desktop.playback

import sap.desktop.model.Chapter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ChapterNavigationTest {
    private val chapters =
        listOf(
            Chapter("b", "One", 0),
            Chapter("b", "Two", 10_000),
            Chapter("b", "Three", 25_000),
        )

    @Test
    fun indexAtFindsTheChapterHoldingThePosition() {
        assertEquals(0, ChapterNavigation.indexAt(chapters, 0))
        assertEquals(0, ChapterNavigation.indexAt(chapters, 9_999))
        assertEquals(1, ChapterNavigation.indexAt(chapters, 10_000))
        assertEquals(2, ChapterNavigation.indexAt(chapters, 99_000))
        assertEquals(-1, ChapterNavigation.indexAt(emptyList(), 5))
    }

    @Test
    fun endOfIsTheNextStartOrTheEndOfTheBook() {
        assertEquals(10_000, ChapterNavigation.endOf(chapters, 40_000, 3_000))
        assertEquals(25_000, ChapterNavigation.endOf(chapters, 40_000, 10_000))
        assertEquals(40_000, ChapterNavigation.endOf(chapters, 40_000, 30_000))
        assertEquals(40_000, ChapterNavigation.endOf(emptyList(), 40_000, 30_000))
    }

    @Test
    fun nextGoesToTheFollowingChapterAndNullInTheLast() {
        assertEquals("Two", ChapterNavigation.next(chapters, 0)?.title)
        assertEquals("Three", ChapterNavigation.next(chapters, 12_000)?.title)
        assertNull(ChapterNavigation.next(chapters, 26_000))
        assertNull(ChapterNavigation.next(emptyList(), 0))
    }

    @Test
    fun previousRestartsTheChapterWhenFarIntoIt() {
        assertEquals("Two", ChapterNavigation.previous(chapters, 14_000)?.title)
        assertEquals("Two", ChapterNavigation.previous(chapters, 13_001)?.title)
    }

    @Test
    fun previousLeavesTheChapterWhenNearItsStart() {
        assertEquals("One", ChapterNavigation.previous(chapters, 13_000)?.title)
        assertEquals("One", ChapterNavigation.previous(chapters, 10_000)?.title)
    }

    @Test
    fun previousInTheFirstChapterRestartsIt() {
        assertEquals("One", ChapterNavigation.previous(chapters, 1_000)?.title)
        assertNull(ChapterNavigation.previous(emptyList(), 1_000))
    }

    @Test
    fun boundaryBetweenFindsAStartPassed() {
        assertEquals(10_000, ChapterNavigation.boundaryBetween(chapters, 9_800, 10_100))
        assertEquals(10_000, ChapterNavigation.boundaryBetween(chapters, 9_800, 10_000))
        assertNull(ChapterNavigation.boundaryBetween(chapters, 10_000, 10_200))
        assertNull(ChapterNavigation.boundaryBetween(chapters, 100, 200))
    }

    @Test
    fun theFirstChaptersStartIsNeverABoundary() {
        assertNull(ChapterNavigation.boundaryBetween(chapters, -1, 100))
    }
}
