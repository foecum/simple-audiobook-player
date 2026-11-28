package sap.desktop.playback

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import sap.desktop.model.Book
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

@OptIn(ExperimentalCoroutinesApi::class)
class StopAtChapterEndTest {
    private val engine = FakeEngine()
    private val clock = TestTimeSource()
    private var stop = true
    private val files =
        listOf(AudioFile("/b/book.m4b", 60_000, "Book"), AudioFile("/b/2.mp3", 30_000, "Two"))
    private val embedded =
        mapOf(
            "/b/book.m4b" to
                listOf(
                    EmbeddedChapter("A", 0),
                    EmbeddedChapter("B", 20_000),
                    EmbeddedChapter("C", 40_000),
                ),
        )

    private fun book() = Book("b1", "b1", "Book", null, null, 90_000, 0, false, 0)

    private fun run(block: suspend TestScope.(TimelinePlayer) -> Unit) =
        runTest(UnconfinedTestDispatcher()) {
            val probe = ChapterProbe { embedded[it].orEmpty() }
            block(
                TimelinePlayer(
                    engine,
                    { files },
                    backgroundScope,
                    PlaybackSettings(stopAtChapterEnd = { stop }),
                    clock,
                    probe,
                ),
            )
        }

    @Test
    fun pausesAtTheBoundaryInsideAFile() =
        run { player ->
            player.load(book())
            player.play()
            engine.time(19_800)
            assertEquals(PlaybackState.PLAYING, player.state.value.state)
            engine.time(20_100)
            assertEquals(PlaybackState.PAUSED, player.state.value.state)
            assertEquals(20_000, player.state.value.positionMs)
            assertEquals(listOf("seek 20000", "pause"), engine.calls.takeLast(2))
        }

    @Test
    fun resumingContinuesIntoTheNextChapterWithoutRepeatingTheStop() =
        run { player ->
            player.load(book())
            player.play()
            engine.time(20_100)
            clock += 120.seconds
            player.play()
            assertEquals(20_000, player.state.value.positionMs)
            engine.time(19_990)
            engine.time(20_300)
            engine.time(21_000)
            assertEquals(PlaybackState.PLAYING, player.state.value.state)
            assertEquals(21_000, player.state.value.positionMs)
        }

    @Test
    fun noRewindAfterAChapterStopEvenIfPausedLong() =
        run { player ->
            player.load(book())
            player.play()
            engine.time(20_100)
            clock += 600.seconds
            player.play()
            assertEquals(20_000, player.state.value.positionMs)
        }

    @Test
    fun pausesAtTheEndOfAFileAndResumesInTheNextOne() =
        run { player ->
            player.load(book(), startMs = 55_000)
            player.play()
            engine.time(59_000)
            engine.ended()
            assertEquals(PlaybackState.PAUSED, player.state.value.state)
            assertEquals(60_000, player.state.value.positionMs)
            player.play()
            assertEquals("start /b/2.mp3 @0", engine.calls.last())
        }

    @Test
    fun theLastChapterStillCompletesTheBook() =
        run { player ->
            player.load(book(), startMs = 80_000)
            player.play()
            engine.ended()
            assertEquals(PlaybackState.COMPLETED, player.state.value.state)
        }

    @Test
    fun doesNothingWhenDisabled() =
        run { player ->
            stop = false
            player.load(book())
            player.play()
            engine.time(20_100)
            assertEquals(PlaybackState.PLAYING, player.state.value.state)
            assertEquals(20_100, player.state.value.positionMs)
        }

    @Test
    fun followsTheSettingAsItChanges() =
        run { player ->
            stop = false
            player.load(book())
            player.play()
            engine.time(19_900)
            stop = true
            engine.time(20_100)
            assertEquals(PlaybackState.PAUSED, player.state.value.state)
        }

    @Test
    fun seekingBackAcrossABoundaryStopsAgain() =
        run { player ->
            player.load(book())
            player.play()
            engine.time(20_100)
            player.seekTo(19_000)
            player.play()
            engine.time(19_500)
            engine.time(20_200)
            assertEquals(PlaybackState.PAUSED, player.state.value.state)
            assertEquals(20_000, player.state.value.positionMs)
        }
}
