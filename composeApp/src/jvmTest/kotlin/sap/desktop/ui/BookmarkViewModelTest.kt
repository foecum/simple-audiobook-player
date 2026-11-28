package sap.desktop.ui

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import sap.desktop.database.AppDatabase
import sap.desktop.database.Clock
import sap.desktop.database.DatabaseFactory
import sap.desktop.model.Bookmark
import sap.desktop.platform.RepositoryProgressSink
import sap.desktop.playback.FakePlayer
import sap.desktop.playback.ProgressRecorder
import sap.desktop.testBook
import sap.desktop.ui.player.BookmarkViewModel
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class BookmarkViewModelTest {
    private val db: AppDatabase = DatabaseFactory.inMemory(Clock.System, Dispatchers.Unconfined)

    @AfterTest
    fun close() = db.close()

    private class Setup(
        val player: FakePlayer,
        val bookmarks: BookmarkViewModel,
        val recorder: ProgressRecorder,
    )

    private suspend fun TestScope.setup(vararg ids: String): Setup {
        ids.forEach { db.books.upsert(testBook(it)) }
        val player = FakePlayer(backgroundScope, tickMs = 100)
        val recorder =
            ProgressRecorder(player, RepositoryProgressSink(db.progress, db.books), backgroundScope)
        recorder.start()
        return Setup(
            player,
            BookmarkViewModel(
                db.bookmarks,
                player,
                recorder,
                backgroundScope,
                Clock {
                    NOW
                },
            ),
            recorder,
        )
    }

    private suspend fun BookmarkViewModel.await(condition: (List<Bookmark>) -> Boolean) =
        withTimeout(WAIT_MS) { state.first(condition) }

    @Test
    fun addsABookmarkAtTheCurrentPosition() =
        runTest(UnconfinedTestDispatcher()) {
            val s = setup("a")
            s.player.load(testBook("a"), startMs = 12_345)
            s.bookmarks.add()
            val list = s.bookmarks.await { it.isNotEmpty() }
            val bookmark = list.single()
            assertEquals(12_345, bookmark.positionMs)
            assertEquals("a", bookmark.bookId)
            assertEquals(NOW, bookmark.createdAt)
            assertEquals(null, bookmark.label)
        }

    @Test
    fun theBookmarkIsWhereTheClickHappenedEvenIfPlaybackMovesOn() =
        runTest(UnconfinedTestDispatcher()) {
            val s = setup("a")
            s.player.load(testBook("a"), startMs = 10_000)
            s.bookmarks.add()
            s.player.seekTo(50_000)
            assertEquals(
                10_000,
                s.bookmarks
                    .await { it.isNotEmpty() }
                    .single()
                    .positionMs,
            )
        }

    @Test
    fun doesNothingWithoutAnOpenBook() =
        runTest(UnconfinedTestDispatcher()) {
            val s = setup("a")
            s.bookmarks.add()
            assertTrue(
                db.bookmarks
                    .observeForBook("a")
                    .first()
                    .isEmpty(),
            )
            assertTrue(
                s.bookmarks.state.value
                    .isEmpty(),
            )
        }

    @Test
    fun listsOnlyTheOpenBooksBookmarksInPositionOrder() =
        runTest(UnconfinedTestDispatcher()) {
            val s = setup("a", "b")
            s.player.load(testBook("a"), startMs = 30_000)
            s.bookmarks.add()
            s.player.seekTo(5_000)
            s.bookmarks.add()
            s.player.load(testBook("b"))
            s.bookmarks.add()
            s.bookmarks.await { it.size == 1 && it.single().bookId == "b" }
            s.player.load(testBook("a"))
            assertEquals(
                listOf(5_000L, 30_000L),
                s.bookmarks.await { it.size == 2 }.map { it.positionMs },
            )
        }

    @Test
    fun deleteHidesTheBookmarkButKeepsATombstone() =
        runTest(UnconfinedTestDispatcher()) {
            val s = setup("a")
            s.player.load(testBook("a"), startMs = 1_000)
            s.bookmarks.add()
            val bookmark = s.bookmarks.await { it.isNotEmpty() }.single()
            s.bookmarks.delete(bookmark)
            s.bookmarks.await { it.isEmpty() }
            assertEquals(true, assertNotNull(db.bookmarks.get(bookmark.id)).deleted)
        }

    @Test
    fun jumpingSeeksAndSavesProgress() =
        runTest(UnconfinedTestDispatcher()) {
            val s = setup("a")
            s.player.load(testBook("a"), startMs = 20_000)
            s.bookmarks.add()
            val bookmark = s.bookmarks.await { it.isNotEmpty() }.single()
            s.player.seekTo(0)
            s.recorder.flush()
            assertEquals(0, db.progress.get("a")?.positionMs)
            s.bookmarks.jumpTo(bookmark)
            assertEquals(20_000, s.player.state.value.positionMs)
            assertEquals(20_000, db.progress.get("a")?.positionMs)
        }

    private companion object {
        const val WAIT_MS = 5_000L
        const val NOW = 777L
    }
}
