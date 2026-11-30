package sap.desktop.playback

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import sap.desktop.model.Book
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ProgressRecorderTest {
    private class Sink : ProgressSink {
        val saved = mutableListOf<Pair<String, Long>>()
        val completed = mutableListOf<String>()

        override suspend fun save(
            bookId: String,
            positionMs: Long,
            speed: Float,
        ) {
            saved += bookId to positionMs
        }

        override suspend fun markCompleted(bookId: String) {
            completed += bookId
        }
    }

    private val sink = Sink()
    private val engine = FakeEngine()
    private val files = listOf(AudioFile("/b/1.mp3", 60_000))

    private fun book(id: String = "b1") = Book(id, id, "Book", null, null, 60_000, 0, false, 0)

    private fun run(block: suspend TestScope.(TimelinePlayer, ProgressRecorder) -> Unit) =
        runTest(UnconfinedTestDispatcher()) {
            val player = TimelinePlayer(engine, { files }, backgroundScope)
            val recorder = ProgressRecorder(player, sink, backgroundScope)
            recorder.start()
            block(player, recorder)
        }

    @Test
    fun openingABookWritesNothing() =
        run { player, recorder ->
            player.load(book(), startMs = 5_000)
            recorder.flush()
            assertTrue(sink.saved.isEmpty())
        }

    @Test
    fun writesAtMostOnceEveryFiveSecondsWhilePlaying() =
        run { player, _ ->
            player.load(book())
            player.play()
            repeat(45) {
                engine.time((it + 1) * 250L)
                advanceTimeBy(250)
            }
            // 45 position updates in 11 s, but only the 5 s and 10 s ticks write.
            assertEquals(listOf(5_250L, 10_250L), sink.saved.map { it.second })
        }

    @Test
    fun pauseWritesImmediately() =
        run { player, _ ->
            player.load(book())
            player.play()
            engine.time(1_700)
            player.pause()
            assertEquals(listOf("b1" to 1_700L), sink.saved)
        }

    @Test
    fun flushWritesTheCurrentPositionAfterASeek() =
        run { player, recorder ->
            player.load(book())
            player.seekTo(30_000)
            recorder.flush()
            assertEquals(listOf("b1" to 30_000L), sink.saved)
        }

    @Test
    fun flushingTwiceWritesOnce() =
        run { player, recorder ->
            player.load(book())
            player.seekTo(30_000)
            recorder.flush()
            recorder.flush()
            assertEquals(1, sink.saved.size)
        }

    @Test
    fun completionStoresTheEndAndMarksTheBookFinished() =
        run { player, _ ->
            player.load(book(), startMs = 59_000)
            player.play()
            engine.ended()
            assertEquals(listOf("b1" to 60_000L), sink.saved)
            assertEquals(listOf("b1"), sink.completed)
        }

    @Test
    fun nothingIsWrittenWhilePaused() =
        run { player, _ ->
            player.load(book())
            player.play()
            engine.time(1_000)
            player.pause()
            advanceTimeBy(60_000)
            assertEquals(1, sink.saved.size)
        }

    @Test
    fun switchingBooksDoesNotWriteTheOldPositionToTheNewBook() =
        run { player, recorder ->
            player.load(book())
            player.seekTo(10_000)
            player.load(book("b2"), startMs = 20_000)
            recorder.flush()
            assertTrue(sink.saved.isEmpty())
        }

    @Test
    fun aFailedWriteIsLoggedAndLaterWritesStillHappen() =
        runTest(UnconfinedTestDispatcher()) {
            var failNext = true
            val saved = mutableListOf<Long>()
            val flaky =
                object : ProgressSink {
                    override suspend fun save(
                        bookId: String,
                        positionMs: Long,
                        speed: Float,
                    ) {
                        if (failNext) {
                            failNext = false
                            error("FOREIGN KEY constraint failed")
                        }
                        saved += positionMs
                    }

                    override suspend fun markCompleted(bookId: String) = Unit
                }
            val player = TimelinePlayer(engine, { files }, backgroundScope)
            ProgressRecorder(player, flaky, backgroundScope).start()
            player.load(book())
            player.play()
            engine.time(1_000)
            player.pause()
            player.play()
            engine.time(2_000)
            player.pause()
            assertEquals(listOf(2_000L), saved, "the recorder survived the failed write")
        }

    @Test
    fun aRenamedBookIsSavedUnderItsNewId() =
        run { player, recorder ->
            player.load(book("old"))
            player.play()
            engine.time(1_000)
            player.renameBook("old", "new")
            engine.time(3_000)
            player.pause()
            recorder.flush()
            assertEquals("new", sink.saved.last().first)
            assertTrue(sink.saved.none { it.first == "old" })
        }
}
