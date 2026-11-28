@file:OptIn(ExperimentalTestApi::class)

package sap.desktop

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import kotlinx.coroutines.runBlocking
import sap.desktop.model.LibraryView
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BooksPaneUiTest {
    @Test
    fun booksAreGroupedIntoShelvesWithTheCompletedOneClosed() =
        uiTest {
            test.shows("shelf-IN_PROGRESS")
            test.shows("shelf-NOT_STARTED")
            test.shows("shelf-COMPLETED")
            test.shows("book-a")
            test.shows("book-b")
            test.hides("book-c")
            test.tap("shelf-COMPLETED")
            test.shows("book-c")
            test.tap("shelf-COMPLETED")
            test.hides("book-c")
        }

    @Test
    fun theMostRecentlyListenedBookComesFirst() =
        uiTest {
            test.shows("book-d")
            Thread.sleep(5)
            runBlocking { db.progress.save("d", 10_000, 1.0f) }
            // d moves up from Not started to the front of In progress, ahead of a.
            test.waitUntil(timeoutMillis = WAIT_MS) {
                runCatching {
                    test
                        .bounds(
                            "book-d",
                        ).left < test.bounds("book-a").left
                }.getOrDefault(false)
            }
            assertTrue(test.bounds("book-d").top <= test.bounds("book-a").top)
        }

    @Test
    fun searchNarrowsTheListAndSaysWhenNothingMatches() =
        uiTest {
            test.shows("book-a")
            test.onNodeWithTag("searchField").performTextInput("emm")
            test.shows("book-b")
            test.hides("book-a")
            test.onNodeWithTag("searchField").performTextInput("zzz")
            test.shows("noResults")
            test.hides("book-b")
        }

    @Test
    fun searchFindsByAuthorToo() =
        uiTest {
            test.onNodeWithTag("searchField").performTextInput("austen")
            test.shows("book-b")
            test.hides("book-a")
        }

    @Test
    fun aTabShowsJustItsShelfWithoutHeaders() =
        uiTest {
            test.tap("tab-NOT_STARTED")
            test.shows("book-b")
            test.hides("book-a")
            test.hides("shelf-NOT_STARTED")
            test.tap("tab-ALL")
            test.shows("shelf-NOT_STARTED")
        }

    @Test
    fun theCompletedTabShowsItsBooksOpenAtOnce() =
        uiTest {
            test.tap("tab-COMPLETED")
            test.shows("book-c")
        }

    @Test
    fun theViewTogglePersistsAsALocalSetting() =
        uiTest {
            test.shows("book-a")
            test.tap("viewList")
            test.waitUntil(timeoutMillis = WAIT_MS) {
                config.settings.libraryView ==
                    LibraryView.LIST
            }
            test.shows("book-a")
            assertEquals(0L, config.settings.updatedAt)
            test.tap("viewThumbnails")
            test.waitUntil(timeoutMillis = WAIT_MS) {
                config.settings.libraryView ==
                    LibraryView.THUMBNAILS
            }
        }

    @Test
    fun thumbnailsAreSquareAndListRowsAreWide() =
        uiTest {
            test.shows("book-a")
            val tile = test.bounds("book-a")
            assertEquals(tile.width, tile.height, 1f)
            test.tap("viewList")
            test.waitUntil(timeoutMillis = WAIT_MS) {
                test.bounds("book-a").width >
                    test.bounds("book-a").height * 2
            }
        }

    @Test
    fun clickingABookLoadsItInThePlayer() =
        uiTest {
            test.tap("book-b")
            test.shows("title")
            test.onNodeWithTag("title").assertTextEquals("Emma")
        }

    @Test
    fun theLibraryFolderAndStatusAreShown() =
        uiTest {
            test.shows("libraryStatus")
            test.onNodeWithTag("libraryStatus").assertTextEquals("Up to date")
            test.shows("changeFolder")
        }

    @Test
    fun firstLaunchAsksForAFolderAndSavesTheChoice() =
        uiTest(root = null) {
            test.shows("chooseFolder")
            models.folderPicker.answer = "/books"
            test.tap("chooseFolder")
            test.waitUntil(timeoutMillis = WAIT_MS) { config.settings.libraryRootPath == "/books" }
            test.shows("searchField")
        }

    @Test
    fun anEmptyLibraryShowsAMessage() =
        uiTest {
            runBlocking { listOf("a", "b", "c", "d").forEach { db.books.softDelete(it) } }
            test.shows("emptyLibrary")
        }
}
