package sap.desktop

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.waitUntilExactlyOneExists
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import sap.desktop.database.AppDatabase
import sap.desktop.database.Clock
import sap.desktop.database.DatabaseFactory
import sap.desktop.platform.RepositoryProgressSink
import sap.desktop.playback.FakePlayer
import sap.desktop.playback.Player
import sap.desktop.playback.PlayerState
import sap.desktop.playback.ProgressRecorder
import sap.desktop.playback.SleepTimer
import sap.desktop.ui.library.LibraryViewModel
import sap.desktop.ui.player.BookmarkViewModel
import sap.desktop.ui.player.PlayerViewModel
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class AppUiTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val db: AppDatabase = DatabaseFactory.inMemory(Clock.System, Dispatchers.Unconfined)
    private val picker = FakeFolderPicker()

    @AfterTest
    fun close() {
        scope.cancel()
        db.close()
    }

    private fun viewModels(
        root: String?,
        player: Player = FakePlayer(scope),
    ): Triple<LibraryViewModel, PlayerViewModel, BookmarkViewModel> {
        val library =
            LibraryViewModel(db.books, FakeConfigStore(root), picker, FakeStatusSource(), scope)
        val recorder =
            ProgressRecorder(player, RepositoryProgressSink(db.progress, db.books), scope)
        recorder.start()
        val timer = SleepTimer(player, scope)
        return Triple(
            library,
            PlayerViewModel(player, db.books, db.progress, recorder, timer, scope),
            BookmarkViewModel(db.bookmarks, player, recorder, scope),
        )
    }

    /** A player whose book cannot be loaded. */
    private class BrokenPlayer : Player {
        private val mutable = MutableStateFlow(PlayerState())
        override val state: StateFlow<PlayerState> = mutable

        override suspend fun load(
            book: sap.desktop.model.Book,
            startMs: Long,
        ) {
            mutable.value = PlayerState(bookId = book.id, error = "The book is not at /gone.")
        }

        override fun play() = Unit

        override fun pause() = Unit

        override fun fadeOutAndPause(durationMs: Long) = Unit

        override fun seekTo(positionMs: Long) = Unit

        override fun close() = Unit
    }

    @Test
    fun firstLaunchAsksForALibraryFolder() =
        runComposeUiTest {
            val (library, player, bookmarks) = viewModels(root = null)
            setContent { App(library, player, bookmarks) }
            waitUntilExactlyOneExists(
                androidx.compose.ui.test
                    .hasTestTag("chooseFolder"),
            )
        }

    @Test
    fun libraryListsBooks() =
        runComposeUiTest {
            runBlocking {
                db.books.upsert(testBook("a", title = "Alpha"))
                db.books.upsert(testBook("b", title = "Beta"))
            }
            val (library, player, bookmarks) = viewModels(root = "/lib")
            setContent { App(library, player, bookmarks) }
            waitUntilExactlyOneExists(
                androidx.compose.ui.test
                    .hasTestTag("book-a"),
            )
            onNodeWithText("Alpha").assertExists()
            onNodeWithText("Beta").assertExists()
            onNodeWithTag("libraryStatus").assertTextEquals("Up to date")
        }

    @Test
    fun emptyLibraryShowsAMessage() =
        runComposeUiTest {
            val (library, player, bookmarks) = viewModels(root = "/lib")
            setContent { App(library, player, bookmarks) }
            waitUntilExactlyOneExists(
                androidx.compose.ui.test
                    .hasTestTag("emptyLibrary"),
            )
        }

    @Test
    fun openingABookAndTogglingPlayPause() =
        runComposeUiTest {
            runBlocking { db.books.upsert(testBook("a", title = "Alpha", author = "Ann")) }
            val (library, player, bookmarks) = viewModels(root = "/lib")
            setContent { App(library, player, bookmarks) }
            waitUntilExactlyOneExists(
                androidx.compose.ui.test
                    .hasTestTag("book-a"),
            )
            onNodeWithTag("book-a").performClick()
            waitUntilExactlyOneExists(
                androidx.compose.ui.test
                    .hasTestTag("title"),
            )
            onNodeWithTag("title").assertTextEquals("Alpha")
            onNodeWithTag("playPause").assertTextEquals("Play")
            onNodeWithTag("playPause").performClick()
            waitUntil {
                runCatching {
                    onNodeWithTag(
                        "playPause",
                    ).assertTextEquals("Pause")
                }.isSuccess
            }
            onNodeWithTag("playPause").performClick()
            waitUntil {
                runCatching {
                    onNodeWithTag(
                        "playPause",
                    ).assertTextEquals("Play")
                }.isSuccess
            }
        }

    @Test
    fun backReturnsToTheLibrary() =
        runComposeUiTest {
            runBlocking { db.books.upsert(testBook("a", title = "Alpha")) }
            val (library, player, bookmarks) = viewModels(root = "/lib")
            setContent { App(library, player, bookmarks) }
            waitUntilExactlyOneExists(
                androidx.compose.ui.test
                    .hasTestTag("book-a"),
            )
            onNodeWithTag("book-a").performClick()
            waitUntilExactlyOneExists(
                androidx.compose.ui.test
                    .hasTestTag("back"),
            )
            onNodeWithTag("back").performClick()
            waitUntilExactlyOneExists(
                androidx.compose.ui.test
                    .hasTestTag("book-a"),
            )
        }

    @Test
    fun anUnplayableBookShowsWhyAndCannotBePlayed() =
        runComposeUiTest {
            runBlocking { db.books.upsert(testBook("a", title = "Alpha")) }
            val (library, player, bookmarks) = viewModels(root = "/lib", player = BrokenPlayer())
            setContent { App(library, player, bookmarks) }
            waitUntilExactlyOneExists(hasTestTag("book-a"))
            onNodeWithTag("book-a").performClick()
            waitUntilExactlyOneExists(hasTestTag("playerError"))
            onNodeWithTag("playerError").assertTextEquals("The book is not at /gone.")
            onNodeWithTag("playPause").assertIsNotEnabled()
        }

    private fun androidx.compose.ui.test.ComposeUiTest.openBook() {
        waitUntilExactlyOneExists(hasTestTag("book-a"))
        onNodeWithTag("book-a").performClick()
        waitUntilExactlyOneExists(hasTestTag("title"))
    }

    @Test
    fun bookmarkCanBeCreatedJumpedToAndDeleted() =
        runComposeUiTest {
            runBlocking { db.books.upsert(testBook("a", title = "Alpha")) }
            val (library, player, bookmarks) = viewModels(root = "/lib")
            setContent { App(library, player, bookmarks) }
            openBook()
            onNodeWithTag("addBookmark").performClick()
            val created = runBlocking { awaitBookmark() }
            waitUntilExactlyOneExists(hasTestTag("bookmark-${created.id}"))
            onNodeWithTag("deleteBookmark-${created.id}").performClick()
            waitUntil {
                onAllNodes(
                    hasTestTag("bookmark-${created.id}"),
                ).fetchSemanticsNodes().isEmpty()
            }
            assertTrue(runBlocking { db.bookmarks.get(created.id) }?.deleted == true)
        }

    private suspend fun awaitBookmark() =
        kotlinx.coroutines.withTimeout(WAIT_MS) {
            db.bookmarks
                .observeForBook("a")
                .first { it.isNotEmpty() }
                .first()
        }

    @Test
    fun sleepTimerCanBeSetAndCancelled() =
        runComposeUiTest {
            runBlocking { db.books.upsert(testBook("a", title = "Alpha")) }
            val (library, player, bookmarks) = viewModels(root = "/lib")
            setContent { App(library, player, bookmarks) }
            openBook()
            onNodeWithTag("sleepTimer").performClick()
            onNodeWithTag("sleepOption-15").performClick()
            waitUntilExactlyOneExists(hasTestTag("sleepStatus"))
            onNodeWithTag("sleepStatus").assertTextEquals("Sleep in 15:00")
            onNodeWithTag("sleepCancel").performClick()
            waitUntil { onAllNodes(hasTestTag("sleepStatus")).fetchSemanticsNodes().isEmpty() }
        }

    private companion object {
        const val WAIT_MS = 5_000L
    }
}
