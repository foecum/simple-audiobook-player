@file:OptIn(ExperimentalTestApi::class)

package sap.desktop

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import kotlinx.coroutines.runBlocking
import sap.desktop.playback.PlaybackState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StartupAndStripUiTest {
    private fun UiEnv.restore() {
        models.playerModel.restoreLastListened()
    }

    @Test
    fun theBookListenedToMostRecentlyIsOpenPausedAtItsSavedPosition() =
        uiTest {
            Thread.sleep(5)
            runBlocking { db.progress.save("d", 7_000, 1.0f) }
            restore()
            test.shows("title")
            test.onNodeWithTag("title").assertTextEquals("Neuromancer")
            assertEquals("d", models.player.state.value.bookId)
            assertEquals(7_000, models.player.state.value.positionMs)
            assertEquals(
                PlaybackState.IDLE,
                models.player.state.value.state,
                "nothing starts playing",
            )
        }

    @Test
    fun theOpenedBookIsHighlightedInTheList() =
        uiTest {
            restore()
            test.shows("title")
            test.onNodeWithTag("title").assertTextEquals("Dune")
            test.shows("book-a")
        }

    @Test
    fun aFinishedBookIsSkippedEvenIfItWasTheLastOne() =
        uiTest {
            Thread.sleep(5)
            runBlocking {
                db.progress.save("c", 60_000, 1.0f)
                db.books.setCompleted("c", true)
            }
            restore()
            test.shows("title")
            assertEquals("a", models.player.state.value.bookId)
            assertTrue(
                runBlocking { db.books.get("c") }?.completed == true,
                "the finished book was left alone",
            )
        }

    @Test
    fun withNothingListenedToNothingIsOpened() =
        uiTest {
            runBlocking { db.books.setCompleted("a", true) }
            restore()
            test.waitForIdle()
            test.shows("emptyPlayer")
            assertEquals(null, models.player.state.value.bookId)
        }

    @Test
    fun aBookAlreadyOpenIsNotReplaced() =
        uiTest {
            open("b")
            restore()
            test.waitForIdle()
            assertEquals("b", models.player.state.value.bookId)
        }

    @Test
    fun theRestoredBookCanBePlayedAtOnce() =
        uiTest {
            restore()
            test.shows("playPause")
            test.tap("playPause")
            test.waitUntil(timeoutMillis = WAIT_MS) { models.playerModel.state.value.isPlaying }
        }

    @Test
    fun inTheWideLayoutsTheWaveformAndButtonsSitInAStripBelowThePanes() {
        listOf(1100 to 800, 1400 to 800, 900 to 900, 720 to 900).forEach { (width, height) ->
            uiTest(width, height) {
                open("a")
                val panes = test.bounds("playerPane")
                listOf(
                    "waveform",
                    "speed",
                    "sleepTimer",
                    "addBookmark",
                    "artMenu",
                    "audioMenu",
                    "settingsButton",
                ).forEach { tag ->
                    val r = test.bounds(tag)
                    assertTrue(
                        r.top >= panes.bottom - 1f,
                        "$tag is not below the panes at $width dp",
                    )
                    assertTrue(
                        r.left >= -0.5f && r.right <= width + 0.5f,
                        "$tag is off-screen at $width dp",
                    )
                }
            }
        }
    }

    @Test
    fun theStripKeepsTheWaveformBesideTheButtonsWhenThereIsRoom() =
        uiTest(1400, 800) {
            open("a")
            val wave = test.bounds("waveform")
            val speed = test.bounds("speed")
            assertTrue(wave.right <= speed.left + 1f, "the waveform is left of the buttons")
            assertTrue(wave.width > 300f, "the waveform has room: ${wave.width}")
        }

    @Test
    fun theStripStacksTheWaveformAboveTheButtonsWhenNarrower() =
        uiTest(800, 900) {
            open("a")
            val wave = test.bounds("waveform")
            val speed = test.bounds("speed")
            assertTrue(wave.bottom <= speed.top + 1f, "the waveform is above the buttons")
            assertTrue(wave.width > 300f, "and spans the strip: ${wave.width}")
        }

    @Test
    fun noPlayerButtonsAreLeftInsideThePlayerPaneInTheWideLayout() =
        uiTest(1400, 800) {
            open("a")
            val pane = test.bounds("playerPane")
            assertTrue(test.bounds("speed").top >= pane.bottom - 1f)
            test.shows("playPause")
            assertTrue(test.bounds("playPause").bottom <= pane.bottom)
        }

    @Test
    fun theNarrowLayoutKeepsTheButtonsAndWaveformOnThePlayerPage() =
        uiTest(400, 800) {
            open("a")
            test.shows("speed")
            test.shows("waveform")
            test.hides("settingsPage")
        }

    @Test
    fun theNarrowLayoutHasItsSettingsButtonInTheLibraryHeader() =
        uiTest(400, 800) {
            test.shows("booksPane")
            test.shows("settingsButton")
            test.tap("settingsButton")
            test.shows("settingsPage")
        }

    @Test
    fun theChaptersPaneTabsKeepWorkingWithTheNewStyle() =
        uiTest(1400, 800) {
            open("a")
            test.shows("chaptersTab")
            test.shows("bookmarksTab")
            test.tap("bookmarksTab")
            test.shows("noBookmarks")
            test.tap("chaptersTab")
            test.shows("chapterList")
        }
}
