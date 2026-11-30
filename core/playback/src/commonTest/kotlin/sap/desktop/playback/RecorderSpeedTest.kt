package sap.desktop.playback

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import sap.desktop.model.Book
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class RecorderSpeedTest {
    private class Sink : ProgressSink {
        val saved = mutableListOf<Triple<String, Long, Float>>()

        override suspend fun save(
            bookId: String,
            positionMs: Long,
            speed: Float,
        ) {
            saved += Triple(bookId, positionMs, speed)
        }

        override suspend fun markCompleted(bookId: String) = Unit
    }

    private val engine = FakeEngine()
    private val sink = Sink()
    private val files = listOf(AudioFile("/b/1.mp3", 60_000))

    private fun book() = Book("b1", "b1", "Book", null, null, 60_000, 0, false, 0)

    private fun run(block: suspend TestScope.(TimelinePlayer, ProgressRecorder) -> Unit) =
        runTest(UnconfinedTestDispatcher()) {
            val player = TimelinePlayer(engine, { files }, backgroundScope)
            val recorder = ProgressRecorder(player, sink, backgroundScope)
            recorder.start()
            block(player, recorder)
        }

    @Test
    fun theSpeedIsSavedWithThePosition() =
        run { player, _ ->
            player.load(book())
            player.setSpeed(1.5f)
            player.play()
            engine.time(2_000)
            player.pause()
            assertEquals(listOf(Triple("b1", 2_000L, 1.5f)), sink.saved)
        }

    @Test
    fun changingTheSpeedAloneIsSavedOnFlush() =
        run { player, recorder ->
            player.load(book(), startMs = 5_000)
            player.setSpeed(2f)
            recorder.flush()
            assertEquals(listOf(Triple("b1", 5_000L, 2f)), sink.saved)
        }

    @Test
    fun aSpeedChosenBeforeOpeningWritesNothingBySelf() =
        run { player, recorder ->
            player.setSpeed(1.5f)
            player.load(book(), startMs = 5_000)
            recorder.flush()
            assertTrue(sink.saved.isEmpty())
        }

    @Test
    fun anUnchangedSpeedAndPositionIsNotWrittenAgain() =
        run { player, recorder ->
            player.load(book())
            player.setSpeed(2f)
            recorder.flush()
            recorder.flush()
            assertEquals(1, sink.saved.size)
        }
}
