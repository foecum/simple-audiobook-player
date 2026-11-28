@file:OptIn(ExperimentalTestApi::class)

package sap.desktop

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.test.waitUntilExactlyOneExists
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import sap.desktop.database.AppDatabase
import sap.desktop.database.Clock
import sap.desktop.database.DatabaseFactory
import sap.desktop.model.Book
import sap.desktop.model.Chapter
import sap.desktop.playback.FakePlayer
import sap.desktop.playback.Player
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

internal const val WAIT_MS = 5_000L

/** Three chapters of 20 s each, whatever the book. */
internal fun threeChapters(book: Book): List<Chapter> =
    listOf(
        Chapter(book.id, "Opening", 0),
        Chapter(book.id, null, 20_000),
        Chapter(book.id, "Finale", 40_000),
    )

/** A running app in a test window, with a seeded library. */
internal class UiEnv(
    val test: DesktopComposeUiTest,
    root: String?,
    chapters: (Book) -> List<Chapter>,
    playerOf: (CoroutineScope, (Book) -> List<Chapter>) -> Player,
) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // One thread for every database call: the in-memory SQLite connection is not for sharing.
    private val dbThread = Executors.newSingleThreadExecutor()
    val db: AppDatabase = DatabaseFactory.inMemory(Clock.System, dbThread.asCoroutineDispatcher())
    val config = FakeConfigStore(root)
    val models = AppModels(db, scope, root, playerOf(scope, chapters), config)

    init {
        runBlocking { seed() }
    }

    private suspend fun seed() {
        db.books.upsert(testBook("a", "Dune", "Frank Herbert", 100_000).copy(addedAt = 5))
        db.books.upsert(testBook("b", "Emma", "Jane Austen", 60_000).copy(addedAt = 4))
        db.books.upsert(
            testBook(
                "c",
                "The Hobbit",
                "J.R.R. Tolkien",
                60_000,
            ).copy(addedAt = 3, completed = true),
        )
        db.books.upsert(testBook("d", "Neuromancer", "William Gibson", 60_000).copy(addedAt = 2))
        db.progress.save("a", 20_000, 1.0f)
    }

    fun close() {
        scope.cancel()
        dbThread.shutdown()
        dbThread.awaitTermination(2, TimeUnit.SECONDS)
        db.close()
    }
}

/** Runs [block] against the app in a window of [width] by [height] dp. */
@Suppress("LongParameterList")
internal fun uiTest(
    width: Int = 1400,
    height: Int = 900,
    root: String? = "/lib",
    chapters: (Book) -> List<Chapter> = ::threeChapters,
    playerOf: (CoroutineScope, (Book) -> List<Chapter>) -> Player = { scope, of ->
        FakePlayer(scope, chaptersOf = of)
    },
    block: suspend UiEnv.() -> Unit,
) = runDesktopComposeUiTest(width, height) {
    val env = UiEnv(this, root, chapters, playerOf)
    try {
        setContent { env.models.Content() }
        env.block()
    } finally {
        // Stop the screens collecting from the database before the database goes away.
        setContent {}
        env.close()
    }
}

internal fun ComposeUiTest.shows(tag: String) =
    waitUntilExactlyOneExists(hasTestTag(tag), timeoutMillis = WAIT_MS)

internal fun ComposeUiTest.hides(tag: String) =
    waitUntilDoesNotExist(hasTestTag(tag), timeoutMillis = WAIT_MS)

internal fun ComposeUiTest.tap(tag: String) {
    onNodeWithTag(tag).performClick()
}

/** Opens a book from the books list and waits for the player to show it. */
internal fun UiEnv.open(
    id: String,
    titleTag: String = "title",
) {
    test.shows("book-$id")
    test.tap("book-$id")
    test.shows(titleTag)
}

internal fun ComposeUiTest.bounds(tag: String): Rect =
    onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

internal fun SemanticsNodeInteraction.rect(): Rect = fetchSemanticsNode().boundsInRoot
