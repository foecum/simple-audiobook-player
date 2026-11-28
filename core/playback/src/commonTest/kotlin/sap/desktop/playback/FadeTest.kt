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
class FadeTest {
    private val engine = FakeEngine()
    private val files = listOf(AudioFile("/b/1.mp3", 600_000))

    private fun book() = Book("b1", "b1", "Book", null, null, 600_000, 0, false, 0)

    private fun run(block: suspend TestScope.(TimelinePlayer) -> Unit) =
        runTest(UnconfinedTestDispatcher()) {
            block(TimelinePlayer(engine, { files }, backgroundScope))
        }

    @Test
    fun fadesLinearlyToSilenceThenPausesAndRestoresVolume() =
        run { player ->
            player.load(book())
            player.play()
            player.fadeOutAndPause(5_000)
            assertEquals(PlaybackState.FADING, player.state.value.state)
            advanceTimeBy(5_050)
            assertEquals(PlaybackState.PAUSED, player.state.value.state)
            val ramp = engine.volumes.dropLast(1)
            assertEquals(50, ramp.size)
            assertEquals(98, ramp.first())
            assertEquals(0, ramp.last())
            assertEquals((1..50).map { 100 - 2 * it }, ramp)
            assertEquals(100, engine.volumes.last())
            assertEquals("pause", engine.calls.last { it == "pause" })
        }

    @Test
    fun positionKeepsMovingDuringTheFadeAndIsNotAltered() =
        run { player ->
            player.load(book(), startMs = 10_000)
            player.play()
            player.fadeOutAndPause(5_000)
            engine.time(11_000)
            assertEquals(11_000, player.state.value.positionMs)
            engine.time(12_000)
            advanceTimeBy(5_050)
            assertEquals(12_000, player.state.value.positionMs)
        }

    @Test
    fun pausingDuringTheFadeStopsItAtOnceAndRestoresVolume() =
        run { player ->
            player.load(book())
            player.play()
            player.fadeOutAndPause(5_000)
            advanceTimeBy(2_000)
            player.pause()
            assertEquals(PlaybackState.PAUSED, player.state.value.state)
            assertEquals(100, engine.volumes.last())
            val count = engine.volumes.size
            advanceTimeBy(10_000)
            assertEquals(count, engine.volumes.size)
        }

    @Test
    fun playingDuringTheFadeCancelsItAndKeepsPlaying() =
        run { player ->
            player.load(book())
            player.play()
            player.fadeOutAndPause(5_000)
            advanceTimeBy(2_000)
            player.play()
            assertEquals(PlaybackState.PLAYING, player.state.value.state)
            assertEquals(100, engine.volumes.last())
            advanceTimeBy(10_000)
            assertEquals(PlaybackState.PLAYING, player.state.value.state)
            assertEquals(100, engine.volumes.last())
        }

    @Test
    fun theBookEndingDuringTheFadeCompletesIt() =
        run { player ->
            player.load(book(), startMs = 599_000)
            player.play()
            player.fadeOutAndPause(5_000)
            engine.ended()
            assertEquals(PlaybackState.COMPLETED, player.state.value.state)
            assertEquals(100, engine.volumes.last())
            advanceTimeBy(10_000)
            assertEquals(PlaybackState.COMPLETED, player.state.value.state)
        }

    @Test
    fun loadingAnotherBookDuringTheFadeRestoresVolume() =
        run { player ->
            player.load(book())
            player.play()
            player.fadeOutAndPause(5_000)
            advanceTimeBy(1_000)
            player.load(book().copy(id = "b2"))
            assertEquals(100, engine.volumes.last())
            assertEquals(PlaybackState.IDLE, player.state.value.state)
            advanceTimeBy(10_000)
            assertEquals(PlaybackState.IDLE, player.state.value.state)
        }

    @Test
    fun fadeDoesNothingUnlessPlaying() =
        run { player ->
            player.load(book())
            player.fadeOutAndPause(5_000)
            assertEquals(PlaybackState.IDLE, player.state.value.state)
            assertTrue(engine.volumes.isEmpty())
        }

    @Test
    fun normalPausesNeverTouchTheVolume() =
        run { player ->
            player.load(book())
            player.play()
            player.pause()
            assertTrue(engine.volumes.isEmpty())
        }
}
