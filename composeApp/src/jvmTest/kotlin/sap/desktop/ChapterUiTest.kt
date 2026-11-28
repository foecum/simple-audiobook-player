package sap.desktop

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.test.waitUntilExactlyOneExists
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import sap.desktop.database.AppDatabase
import sap.desktop.database.Clock
import sap.desktop.database.DatabaseFactory
import sap.desktop.model.Chapter
import sap.desktop.playback.FakePlayer
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ChapterUiTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val db: AppDatabase = DatabaseFactory.inMemory(Clock.System, Dispatchers.Unconfined)

    @AfterTest
    fun close() {
        scope.cancel()
        db.close()
    }

    private val threeChapters = { id: String ->
        listOf(Chapter(id, "Opening", 0), Chapter(id, null, 20_000), Chapter(id, "Finale", 40_000))
    }

    private fun models(
        chapters: (sap.desktop.model.Book) -> List<Chapter> = { threeChapters(it.id) },
        config: FakeConfigStore = FakeConfigStore("/lib"),
    ) = AppModels(db, scope, "/lib", FakePlayer(scope, chaptersOf = chapters), config)

    private fun androidx.compose.ui.test.ComposeUiTest.open(app: AppModels) {
        runBlocking { db.books.upsert(testBook("a", title = "Alpha", durationMs = 60_000)) }
        setContent { app.Content() }
        waitUntilExactlyOneExists(hasTestTag("book-a"), timeoutMillis = WAIT_MS)
        onNodeWithTag("book-a").performClick()
        waitUntilExactlyOneExists(hasTestTag("title"), timeoutMillis = WAIT_MS)
    }

    @Test
    fun showsTheChapterLineAndListWithTheCurrentOneFirst() =
        runComposeUiTest {
            open(models())
            waitUntilExactlyOneExists(hasTestTag("chapterLine"), timeoutMillis = WAIT_MS)
            onNodeWithTag("chapterLine").assertTextEquals("Chapter 1 of 3 · Opening")
            waitUntilExactlyOneExists(hasTestTag("chapter-2"), timeoutMillis = WAIT_MS)
            onNodeWithTag("chapter-1").assertTextEquals("Chapter 2", "0:20")
        }

    @Test
    fun clickingAChapterJumpsThereAndUpdatesTheLine() =
        runComposeUiTest {
            val app = models()
            open(app)
            waitUntilExactlyOneExists(hasTestTag("chapter-2"), timeoutMillis = WAIT_MS)
            onNodeWithTag("chapter-2").performClick()
            waitUntil(timeoutMillis = WAIT_MS) { app.player.state.value.positionMs == 40_000L }
            waitUntil(timeoutMillis = WAIT_MS) {
                runCatching {
                    onNodeWithTag(
                        "chapterLine",
                    ).assertTextEquals("Chapter 3 of 3 · Finale")
                }.isSuccess
            }
        }

    @Test
    fun nextAndPreviousMoveBetweenChapters() =
        runComposeUiTest {
            val app = models()
            open(app)
            waitUntilExactlyOneExists(hasTestTag("nextChapter"), timeoutMillis = WAIT_MS)
            onNodeWithTag("nextChapter").performClick()
            waitUntil(timeoutMillis = WAIT_MS) { app.player.state.value.positionMs == 20_000L }
            app.player.seekTo(30_000)
            onNodeWithTag("previousChapter").performClick()
            waitUntil(timeoutMillis = WAIT_MS) { app.player.state.value.positionMs == 20_000L }
            onNodeWithTag("previousChapter").performClick()
            waitUntil(timeoutMillis = WAIT_MS) { app.player.state.value.positionMs == 0L }
        }

    @Test
    fun nextIsDisabledInTheLastChapter() =
        runComposeUiTest {
            val app = models()
            open(app)
            waitUntilExactlyOneExists(hasTestTag("nextChapter"), timeoutMillis = WAIT_MS)
            app.player.seekTo(50_000)
            waitUntil(timeoutMillis = WAIT_MS) {
                runCatching { onNodeWithTag("nextChapter").assertIsNotEnabled() }.isSuccess
            }
        }

    @Test
    fun aBookWithOneChapterHasNoChapterControls() =
        runComposeUiTest {
            open(models(chapters = { listOf(Chapter(it.id, "Whole", 0)) }))
            waitUntilDoesNotExist(hasTestTag("chapterLine"), timeoutMillis = WAIT_MS)
            waitUntilDoesNotExist(hasTestTag("nextChapter"), timeoutMillis = WAIT_MS)
            waitUntilDoesNotExist(hasTestTag("previousChapter"), timeoutMillis = WAIT_MS)
            waitUntilDoesNotExist(hasTestTag("chaptersTab"), timeoutMillis = WAIT_MS)
            waitUntilDoesNotExist(hasTestTag("stopAtChapterEnd"), timeoutMillis = WAIT_MS)
            waitUntilDoesNotExist(hasTestTag("sleepOption-chapter"), timeoutMillis = WAIT_MS)
        }

    @Test
    fun sleepTimerOffersEndOfChapterAndShowsTheTimeLeft() =
        runComposeUiTest {
            open(models())
            waitUntilExactlyOneExists(hasTestTag("sleepTimer"), timeoutMillis = WAIT_MS)
            onNodeWithTag("sleepTimer").performClick()
            onNodeWithTag("sleepOption-chapter").performClick()
            waitUntilExactlyOneExists(hasTestTag("sleepStatus"), timeoutMillis = WAIT_MS)
            onNodeWithTag("sleepStatus").assertTextEquals("Sleep at end of chapter (0:20)")
        }

    @Test
    fun theStopAtChapterEndSwitchIsSavedToTheSettings() =
        runComposeUiTest {
            val config = FakeConfigStore("/lib")
            open(models(config = config))
            waitUntilExactlyOneExists(hasTestTag("stopAtChapterEnd"), timeoutMillis = WAIT_MS)
            onNodeWithTag("stopAtChapterEnd").performClick()
            waitUntil(timeoutMillis = WAIT_MS) { config.settings.stopAtChapterEnd }
            assertEquals(true, config.settings.stopAtChapterEnd)
            onNodeWithTag("stopAtChapterEnd").performClick()
            waitUntil(timeoutMillis = WAIT_MS) { !config.settings.stopAtChapterEnd }
        }

    @Test
    fun theTabsSwitchBetweenChaptersAndBookmarks() =
        runComposeUiTest {
            open(models())
            waitUntilExactlyOneExists(hasTestTag("bookmarksTab"), timeoutMillis = WAIT_MS)
            onNodeWithTag("bookmarksTab").performClick()
            waitUntilExactlyOneExists(hasTestTag("addBookmark"), timeoutMillis = WAIT_MS)
            waitUntilDoesNotExist(hasTestTag("chapterList"), timeoutMillis = WAIT_MS)
            onNodeWithTag("chaptersTab").performClick()
            waitUntilExactlyOneExists(hasTestTag("chapterList"), timeoutMillis = WAIT_MS)
        }

    private companion object {
        const val WAIT_MS = 5_000L
    }
}
