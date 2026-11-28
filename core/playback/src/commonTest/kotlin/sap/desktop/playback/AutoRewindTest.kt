package sap.desktop.playback

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import sap.desktop.model.Book
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

@OptIn(ExperimentalCoroutinesApi::class)
class AutoRewindTest {
    private val engine = FakeEngine()
    private val clock = TestTimeSource()
    private var rule = AutoRewind(thresholdMs = 30_000, rewindMs = 15_000)
    private val files = listOf(AudioFile("/b/1.mp3", 60_000), AudioFile("/b/2.mp3", 60_000))

    private fun book() = Book("b1", "b1", "Book", null, null, 120_000, 0, false, 0)

    private fun run(block: suspend TestScope.(TimelinePlayer) -> Unit) =
        runTest(UnconfinedTestDispatcher()) {
            block(
                TimelinePlayer(engine, {
                    files
                }, backgroundScope, PlaybackSettings(autoRewind = { rule }), clock),
            )
        }

    private fun TimelinePlayer.playPausedFor(
        position: Long,
        pause: kotlin.time.Duration,
    ) {
        play()
        engine.time(position)
        pause()
        clock += pause
    }

    @Test
    fun aLongPauseRewindsOnResume() =
        run { player ->
            player.load(book())
            player.playPausedFor(40_000, 31.seconds)
            player.play()
            assertEquals(25_000, player.state.value.positionMs)
            assertEquals("seek 25000", engine.calls.last { it.startsWith("seek") })
        }

    @Test
    fun aShortPauseDoesNotRewind() =
        run { player ->
            player.load(book())
            player.playPausedFor(40_000, 30.seconds)
            player.play()
            assertEquals(40_000, player.state.value.positionMs)
        }

    @Test
    fun aPauseExactlyAtTheThresholdDoesNotRewind() =
        run { player ->
            player.load(book())
            player.playPausedFor(40_000, 30_000.milliseconds)
            player.play()
            assertEquals(40_000, player.state.value.positionMs)
        }

    @Test
    fun rewindStopsAtTheStartOfTheBook() =
        run { player ->
            player.load(book())
            player.playPausedFor(5_000, 5.seconds + 60.seconds)
            player.play()
            assertEquals(0, player.state.value.positionMs)
        }

    @Test
    fun rewindCanCrossIntoThePreviousFile() =
        run { player ->
            player.load(book(), startMs = 70_000)
            player.playPausedFor(10_000, 60.seconds)
            player.play()
            assertEquals(55_000, player.state.value.positionMs)
            assertEquals("start /b/1.mp3 @55000", engine.calls.last())
        }

    @Test
    fun theFirstPlayAfterLoadNeverRewinds() =
        run { player ->
            clock += 10.seconds
            player.load(book(), startMs = 40_000)
            clock += 5.seconds
            player.play()
            assertEquals(40_000, player.state.value.positionMs)
        }

    @Test
    fun aSeekWhilePausedCancelsTheRewind() =
        run { player ->
            player.load(book())
            player.playPausedFor(40_000, 60.seconds)
            player.seekTo(20_000)
            player.play()
            assertEquals(20_000, player.state.value.positionMs)
        }

    @Test
    fun theRewindIsUsedOnlyOnce() =
        run { player ->
            player.load(book())
            player.playPausedFor(40_000, 60.seconds)
            player.play()
            player.pause()
            player.play()
            assertEquals(25_000, player.state.value.positionMs)
        }

    @Test
    fun usesTheCurrentSettings() =
        run { player ->
            player.load(book())
            player.playPausedFor(40_000, 11.seconds)
            rule = AutoRewind(thresholdMs = 10_000, rewindMs = 3_000)
            player.play()
            assertEquals(37_000, player.state.value.positionMs)
        }

    @Test
    fun aFinishedBookRestartsFromTheStartWithoutRewindMath() =
        run { player ->
            player.load(book(), startMs = 119_000)
            player.play()
            engine.ended()
            engine.ended()
            clock += 10.seconds
            player.play()
            assertEquals(0, player.state.value.positionMs)
        }
}
