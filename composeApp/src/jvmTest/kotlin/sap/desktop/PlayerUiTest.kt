@file:OptIn(ExperimentalTestApi::class)

package sap.desktop

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import sap.desktop.model.Book
import sap.desktop.model.Chapter
import sap.desktop.playback.Player
import sap.desktop.playback.PlayerState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A player whose book cannot be loaded. */
private class BrokenPlayer : Player {
    private val mutable = MutableStateFlow(PlayerState())
    override val state: StateFlow<PlayerState> = mutable
    override val chapters: StateFlow<List<Chapter>> = MutableStateFlow(emptyList())

    override suspend fun load(
        book: Book,
        startMs: Long,
    ) {
        mutable.value = PlayerState(bookId = book.id, error = "The book is not at /gone.")
    }

    override fun play() = Unit

    override fun pause() = Unit

    override fun fadeOutAndPause(durationMs: Long) = Unit

    override fun setSpeed(speed: Float) = Unit

    override fun setVolumeBoost(db: Float) = Unit

    override fun seekTo(positionMs: Long) = Unit

    override fun renameBook(
        from: String,
        to: String,
    ) = Unit

    override fun close() = Unit
}

class PlayerUiTest {
    private fun sap.desktop.UiEnv.playingLabel() =
        runCatching {
            test
                .onNodeWithTag(
                    "playPause",
                ).assertContentDescriptionEquals("Pause")
        }.isSuccess

    @Test
    fun openingABookShowsItAndPlayPauseToggles() =
        uiTest {
            open("a")
            test.onNodeWithTag("title").assertTextEquals("Dune")
            test.onNodeWithTag("playPause").assertContentDescriptionEquals("Play")
            test.tap("playPause")
            test.waitUntil(timeoutMillis = WAIT_MS) { playingLabel() }
            test.tap("playPause")
            test.waitUntil(timeoutMillis = WAIT_MS) {
                runCatching {
                    test
                        .onNodeWithTag(
                            "playPause",
                        ).assertContentDescriptionEquals("Play")
                }.isSuccess
            }
        }

    @Test
    fun openingABookStartsAtItsSavedPosition() =
        uiTest {
            open("a")
            test.onNodeWithTag("position").assertTextEquals("0:20")
        }

    @Test
    fun skipButtonsMoveThirtySecondsAndSaveTheSpot() =
        uiTest {
            open("a")
            test.tap("skipForward")
            test.waitUntil(timeoutMillis = WAIT_MS) {
                models.player.state.value.positionMs ==
                    50_000L
            }
            test.tap("skipBack")
            test.waitUntil(timeoutMillis = WAIT_MS) {
                models.player.state.value.positionMs ==
                    20_000L
            }
            test.waitUntil(timeoutMillis = WAIT_MS) {
                runBlocking {
                    db.progress.get("a")?.positionMs
                } == 20_000L
            }
        }

    @Test
    fun anUnplayableBookShowsWhyAndCannotBePlayed() =
        uiTest(playerOf = { _, _ -> BrokenPlayer() }) {
            open("a")
            test.shows("playerError")
            test.onNodeWithTag("playerError").assertTextEquals("The book is not at /gone.")
            test.onNodeWithTag("playPause").assertIsNotEnabled()
        }

    @Test
    fun withNoBookTheStageSaysWhatToDo() =
        uiTest {
            test.shows("emptyPlayer")
            test.hides("art")
        }

    @Test
    fun theChapterLineAndListShowTheCurrentChapter() =
        uiTest {
            open("a")
            test.shows("chapterLine")
            test.onNodeWithTag("chapterLine").assertTextEquals("Chapter 2 of 3")
            test.shows("chapter-2")
            test.onNodeWithTag("chapter-1").assertTextEquals("Chapter 2", "0:20")
        }

    @Test
    fun clickingAChapterJumpsThere() =
        uiTest {
            open("a")
            test.shows("chapter-2")
            test.tap("chapter-2")
            test.waitUntil(timeoutMillis = WAIT_MS) {
                models.player.state.value.positionMs ==
                    40_000L
            }
        }

    @Test
    fun nextAndPreviousMoveBetweenChapters() =
        uiTest {
            open("a")
            test.tap("nextChapter")
            test.waitUntil(timeoutMillis = WAIT_MS) {
                models.player.state.value.positionMs ==
                    40_000L
            }
            models.player.seekTo(50_000)
            test.tap("previousChapter")
            test.waitUntil(timeoutMillis = WAIT_MS) {
                models.player.state.value.positionMs ==
                    40_000L
            }
        }

    @Test
    fun nextIsDisabledInTheLastChapter() =
        uiTest {
            open("a")
            models.player.seekTo(50_000)
            test.waitUntil(timeoutMillis = WAIT_MS) {
                runCatching { test.onNodeWithTag("nextChapter").assertIsNotEnabled() }.isSuccess
            }
        }

    @Test
    fun aBookWithOneChapterHasNoChapterControls() =
        uiTest(chapters = { listOf(Chapter(it.id, "Whole", 0)) }) {
            open("a")
            test.hides("chapterLine")
            test.hides("nextChapter")
            test.hides("previousChapter")
            test.hides("sleepOption-chapter")
            test.shows("noChapters")
        }

    @Test
    fun sleepTimerOffersEndOfChapterAndShowsTheTimeLeft() =
        uiTest {
            open("a")
            test.tap("sleepTimer")
            test.tap("sleepOption-chapter")
            test.shows("sleepStatus")
            test.onNodeWithTag("sleepStatus").assertTextEquals("Sleep at end of chapter (0:20)")
        }

    @Test
    fun sleepTimerCanBeSetAndCancelled() =
        uiTest {
            open("a")
            test.tap("sleepTimer")
            test.tap("sleepOption-15")
            test.shows("sleepStatus")
            test.onNodeWithTag("sleepStatus").assertTextEquals("Sleep in 15:00")
            test.tap("sleepCancel")
            test.hides("sleepStatus")
        }

    @Test
    fun theStopAtChapterEndSwitchIsSavedToTheSettings() =
        uiTest {
            open("a")
            test.shows("stopAtChapterEnd")
            test.tap("stopAtChapterEnd")
            test.waitUntil(timeoutMillis = WAIT_MS) { config.settings.stopAtChapterEnd }
            test.tap("stopAtChapterEnd")
            test.waitUntil(timeoutMillis = WAIT_MS) { !config.settings.stopAtChapterEnd }
        }

    @Test
    fun bookmarkCanBeCreatedAndDeleted() =
        uiTest {
            open("a")
            test.tap("addBookmark")
            test.tap("bookmarksTab")
            val created =
                runBlocking {
                    db.bookmarks
                        .observeForBook(
                            "a",
                        ).first { it.isNotEmpty() }
                }.first()
            test.shows("bookmark-${created.id}")
            assertEquals(20_000, created.positionMs)
            test.tap("deleteBookmark-${created.id}")
            test.hides("bookmark-${created.id}")
            assertTrue(runBlocking { db.bookmarks.get(created.id) }?.deleted == true)
        }

    @Test
    fun theTabsSwitchBetweenChaptersAndBookmarks() =
        uiTest {
            open("a")
            test.shows("chapterList")
            test.tap("bookmarksTab")
            test.shows("noBookmarks")
            test.hides("chapterList")
            test.tap("chaptersTab")
            test.shows("chapterList")
        }
}
