package sap.desktop.playback

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import sap.desktop.model.Book
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class TimelinePlayerTest {
    private val engine = FakeEngine()
    private var files =
        listOf(
            AudioFile("/b/1.mp3", 10_000),
            AudioFile("/b/2.mp3", 20_000),
            AudioFile("/b/3.mp3", 5_000),
        )

    private fun book(id: String = "b1") = Book(id, id, "Book", null, null, 35_000, 0, false, 0)

    private fun TestScope.player() = TimelinePlayer(engine, { files }, backgroundScope)

    private fun runPlayer(block: suspend TestScope.(TimelinePlayer) -> Unit) =
        runTest(UnconfinedTestDispatcher()) { block(player()) }

    @Test
    fun loadPublishesDurationFromTheFilesAndStaysIdle() =
        runPlayer { player ->
            player.load(book(), startMs = 12_000)
            val state = player.state.value
            assertEquals(PlaybackState.IDLE, state.state)
            assertEquals(35_000, state.durationMs)
            assertEquals(12_000, state.positionMs)
            assertNull(state.error)
            assertTrue(engine.calls.none { it.startsWith("start") })
        }

    @Test
    fun playStartsTheFileHoldingTheSavedPosition() =
        runPlayer { player ->
            player.load(book(), startMs = 12_000)
            player.play()
            assertEquals(PlaybackState.PLAYING, player.state.value.state)
            assertEquals("start /b/2.mp3 @2000", engine.calls.last())
        }

    @Test
    fun timeEventsBecomeBookWidePositions() =
        runPlayer { player ->
            player.load(book(), startMs = 10_000)
            player.play()
            engine.time(1_500)
            assertEquals(11_500, player.state.value.positionMs)
        }

    @Test
    fun pauseAndResumeUseTheSameEngineFile() =
        runPlayer { player ->
            player.load(book())
            player.play()
            engine.time(3_000)
            player.pause()
            assertEquals(PlaybackState.PAUSED, player.state.value.state)
            engine.time(4_000)
            assertEquals(3_000, player.state.value.positionMs)
            player.play()
            assertEquals(
                listOf("start /b/1.mp3 @0", "pause", "resume"),
                engine.calls.filterNot {
                    it ==
                        "stop"
                },
            )
            assertEquals(3_000, player.state.value.positionMs)
        }

    @Test
    fun endOfAFileStartsTheNextOne() =
        runPlayer { player ->
            player.load(book())
            player.play()
            engine.ended()
            assertEquals("start /b/2.mp3 @0", engine.calls.last())
            assertEquals(10_000, player.state.value.positionMs)
            assertEquals(PlaybackState.PLAYING, player.state.value.state)
        }

    @Test
    fun endOfTheLastFileCompletesTheBook() =
        runPlayer { player ->
            player.load(book(), startMs = 31_000)
            player.play()
            engine.ended()
            assertEquals(PlaybackState.COMPLETED, player.state.value.state)
            assertEquals(35_000, player.state.value.positionMs)
        }

    @Test
    fun playAfterCompletionStartsOver() =
        runPlayer { player ->
            player.load(book(), startMs = 31_000)
            player.play()
            engine.ended()
            player.play()
            assertEquals(PlaybackState.PLAYING, player.state.value.state)
            assertEquals(0, player.state.value.positionMs)
            assertEquals("start /b/1.mp3 @0", engine.calls.last())
        }

    @Test
    fun seekWithinTheCurrentFileSeeksTheEngine() =
        runPlayer { player ->
            player.load(book(), startMs = 12_000)
            player.play()
            player.seekTo(25_000)
            assertEquals("seek 15000", engine.calls.last())
            assertEquals(25_000, player.state.value.positionMs)
        }

    @Test
    fun seekIntoAnotherFileWhilePlayingStartsThatFile() =
        runPlayer { player ->
            player.load(book())
            player.play()
            player.seekTo(31_000)
            assertEquals("start /b/3.mp3 @1000", engine.calls.last())
            assertEquals(31_000, player.state.value.positionMs)
            assertEquals(PlaybackState.PLAYING, player.state.value.state)
        }

    @Test
    fun seekIntoAnotherFileWhilePausedWaitsForPlay() =
        runPlayer { player ->
            player.load(book())
            player.play()
            player.pause()
            player.seekTo(12_000)
            assertEquals("stop", engine.calls.last())
            assertEquals(PlaybackState.PAUSED, player.state.value.state)
            player.play()
            assertEquals("start /b/2.mp3 @2000", engine.calls.last())
        }

    @Test
    fun seekIsClampedToTheBook() =
        runPlayer { player ->
            player.load(book())
            player.seekTo(999_000)
            assertEquals(35_000, player.state.value.positionMs)
            player.seekTo(-1)
            assertEquals(0, player.state.value.positionMs)
        }

    @Test
    fun staleEventsAreIgnored() =
        runPlayer { player ->
            player.load(book())
            player.play()
            val old = engine.lastId
            player.seekTo(31_000)
            engine.ended(old)
            engine.time(9_999, old)
            assertEquals(31_000, player.state.value.positionMs)
            assertEquals("start /b/3.mp3 @1000", engine.calls.last())
        }

    @Test
    fun anEngineFailurePausesWithAMessage() =
        runPlayer { player ->
            player.load(book())
            player.play()
            engine.failed("bad codec")
            val state = player.state.value
            assertEquals(PlaybackState.PAUSED, state.state)
            assertEquals("Cannot play 1.mp3: bad codec", state.error)
        }

    @Test
    fun anUnavailableBookReportsWhyAndCannotPlay() =
        runTest(UnconfinedTestDispatcher()) {
            val player =
                TimelinePlayer(
                    engine,
                    { throw BookUnavailableException("Folder is missing") },
                    backgroundScope,
                )
            player.load(book())
            assertEquals("Folder is missing", player.state.value.error)
            player.play()
            assertEquals(PlaybackState.IDLE, player.state.value.state)
        }

    @Test
    fun aBookWithoutFilesCannotPlay() =
        runPlayer { player ->
            files = emptyList()
            player.load(book())
            assertNotNull(player.state.value.error)
            player.play()
            assertEquals(PlaybackState.IDLE, player.state.value.state)
        }

    @Test
    fun loadingAnotherBookStopsTheEngine() =
        runPlayer { player ->
            player.load(book())
            player.play()
            player.load(book("b2"))
            assertEquals("stop", engine.calls.last())
            assertEquals("b2", player.state.value.bookId)
            assertEquals(PlaybackState.IDLE, player.state.value.state)
            assertEquals(0, player.state.value.positionMs)
        }

    @Test
    fun closeClosesTheEngine() =
        runPlayer { player ->
            player.close()
            assertEquals("close", engine.calls.last())
        }
}
