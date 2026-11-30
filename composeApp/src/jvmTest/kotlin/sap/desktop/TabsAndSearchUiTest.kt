@file:OptIn(ExperimentalTestApi::class)

package sap.desktop

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import kotlin.test.Test
import kotlin.test.assertTrue

class TabsAndSearchUiTest {
    @Test
    fun theTabsUseTheShortNamesAndTellScreenReadersTheFullOnes() =
        uiTest {
            test.shows("tab-ALL")
            test.onNodeWithTag("tab-ALL").assertTextEquals("All")
            test.onNodeWithTag("tab-IN_PROGRESS").assertTextEquals("In progress")
            test.onNodeWithTag("tab-NOT_STARTED").assertTextEquals("New")
            test.onNodeWithTag("tab-COMPLETED").assertTextEquals("Done")
            test.onNodeWithTag("tab-NOT_STARTED").assertContentDescriptionEquals("Not started")
            test.onNodeWithTag("tab-COMPLETED").assertContentDescriptionEquals("Completed")
        }

    @Test
    fun theChosenTabIsMarkedSelected() =
        uiTest {
            test.shows("tab-ALL")
            test.onNodeWithTag("tab-ALL").assertIsSelected()
            test.tap("tab-IN_PROGRESS")
            test.waitUntil(timeoutMillis = WAIT_MS) {
                runCatching { test.onNodeWithTag("tab-IN_PROGRESS").assertIsSelected() }.isSuccess
            }
        }

    @Test
    fun allFourTabsFitInTheBooksPaneAtEveryWidth() {
        listOf(360, 720, 1100, 1400).forEach { width ->
            uiTest(width, 800) {
                test.shows("tab-COMPLETED")
                val pane = test.bounds("booksPane")
                ShelfTabTags.forEach { tag ->
                    val r = test.bounds(tag)
                    assertTrue(r.width > 10f, "$tag has no width at $width dp")
                    assertTrue(
                        r.left >= pane.left - 0.5f && r.right <= pane.right + 0.5f,
                        "$tag overflows at $width dp",
                    )
                }
            }
        }
    }

    @Test
    fun searchStartsAsASmallRoundButton() =
        uiTest {
            test.shows("searchButton")
            val r = test.bounds("searchButton")
            assertTrue(
                r.width <= 40f && r.height <= 40f,
                "the search button is ${r.width} x ${r.height}",
            )
            test.hides("searchField")
        }

    @Test
    fun theOpenSearchFieldIsOneCompactLine() =
        uiTest {
            test.tap("searchButton")
            test.shows("searchField")
            val field = test.bounds("searchField")
            assertTrue(field.height <= 40f, "the field is ${field.height} dp tall")
            val tabs = test.bounds("booksPane")
            assertTrue(field.width < tabs.width, "the field fits inside the pane")
        }

    @Test
    fun openingSearchReplacesTheTabsAndClosingBringsThemBack() =
        uiTest {
            test.tap("searchButton")
            test.shows("searchField")
            test.hides("tab-ALL")
            test.onNodeWithTag("searchField").performTextInput("emm")
            test.hides("book-a")
            test.tap("searchClose")
            test.shows("tab-ALL")
            test.hides("searchField")
            test.shows("book-a")
            assertTrue(
                models.library.state.value.query
                    .isEmpty(),
                "closing clears the search",
            )
        }

    @Test
    fun theSearchStaysOpenWhileThereIsATextInIt() =
        uiTest(1400, 800) {
            test.tap("searchButton")
            test.onNodeWithTag("searchField").performTextInput("dune")
            test.waitUntil(timeoutMillis = WAIT_MS) { models.library.state.value.query == "dune" }
            test.shows("book-a")
            test.hides("book-b")
        }

    @Test
    fun theViewToggleIsASingleSmallButton() =
        uiTest {
            test.shows("viewList")
            test.hides("viewThumbnails")
            test.tap("viewList")
            test.shows("viewThumbnails")
            test.hides("viewList")
        }

    private companion object {
        val ShelfTabTags = listOf("tab-ALL", "tab-IN_PROGRESS", "tab-NOT_STARTED", "tab-COMPLETED")
    }
}
