package sap.desktop

import androidx.compose.ui.test.ExperimentalTestApi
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
import kotlinx.coroutines.runBlocking
import sap.desktop.database.AppDatabase
import sap.desktop.database.Clock
import sap.desktop.database.DatabaseFactory
import sap.desktop.playback.FakePlayer
import sap.desktop.ui.library.LibraryViewModel
import sap.desktop.ui.player.PlayerViewModel
import kotlin.test.AfterTest
import kotlin.test.Test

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

    private fun viewModels(root: String?): Pair<LibraryViewModel, PlayerViewModel> {
        val library =
            LibraryViewModel(db.books, FakeConfigStore(root), picker, FakeStatusSource(), scope)
        val player = PlayerViewModel(FakePlayer(scope), db.books, db.progress, scope)
        return library to player
    }

    @Test
    fun firstLaunchAsksForALibraryFolder() =
        runComposeUiTest {
            val (library, player) = viewModels(root = null)
            setContent { App(library, player) }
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
            val (library, player) = viewModels(root = "/lib")
            setContent { App(library, player) }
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
            val (library, player) = viewModels(root = "/lib")
            setContent { App(library, player) }
            waitUntilExactlyOneExists(
                androidx.compose.ui.test
                    .hasTestTag("emptyLibrary"),
            )
        }

    @Test
    fun openingABookAndTogglingPlayPause() =
        runComposeUiTest {
            runBlocking { db.books.upsert(testBook("a", title = "Alpha", author = "Ann")) }
            val (library, player) = viewModels(root = "/lib")
            setContent { App(library, player) }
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
            val (library, player) = viewModels(root = "/lib")
            setContent { App(library, player) }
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
}
