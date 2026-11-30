@file:OptIn(ExperimentalTestApi::class)

package sap.desktop

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import sap.desktop.model.Chapter
import kotlin.test.Test
import kotlin.test.assertTrue

class ChapterListUiTest {
    private val many = { book: sap.desktop.model.Book ->
        List(34) { Chapter(book.id, "Part ${it + 1}", it * 3_000L) }
    }

    @Test
    fun theListScrollsToKeepThePlayingChapterInView() =
        uiTest(1400, 420, chapters = many) {
            open("a")
            test.shows("chapter-6")
            models.player.seekTo(95_000)
            test.waitUntil(timeoutMillis = WAIT_MS) {
                runCatching { test.onNodeWithTag("chapter-31").assertIsDisplayed() }.isSuccess
            }
        }

    @Test
    fun theChapterRowsAreRoundedInsetRowsWithTheNameAndStartTime() =
        uiTest {
            open("a")
            test.shows("chapter-0")
            test.onNodeWithTag("chapter-0").assertTextEquals("Opening", "0:00")
            val pane = test.bounds("chaptersPane")
            val row = test.bounds("chapter-1")
            assertTrue(
                row.left >= pane.left + 4f && row.right <= pane.right - 4f,
                "rows are inset from the pane edge",
            )
        }

    @Test
    fun aThinLineShowsProgressThroughTheCurrentChapterOnly() =
        uiTest {
            open("a")
            test.shows("chapter-1")
            val current = test.bounds("chapter-1")
            val other = test.bounds("chapter-0")
            assertTrue(
                current.height > other.height,
                "the playing chapter carries the progress line",
            )
        }

    @Test
    fun theStopSwitchIsASingleCompactLineAtTheFootOfTheList() =
        uiTest(1400, 800) {
            open("a")
            test.shows("stopAtChapterEnd")
            val list = test.bounds("chapterList")
            val switch = test.bounds("stopAtChapterEnd")
            assertTrue(switch.top >= list.bottom - 1f, "the switch is below the list")
            assertTrue(switch.height <= 48f, "and compact: ${switch.height}")
        }

    @Test
    fun anEmptyBookmarkListExplainsHowToAddOne() =
        uiTest {
            open("a")
            test.tap("bookmarksTab")
            test.shows("noBookmarks")
        }
}
