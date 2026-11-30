package sap.desktop.playback

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import sap.desktop.model.Book
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class FakePlayerTest {
    private fun book(durationMs: Long? = 10_000) =
        Book(
            id = "b1",
            folderPath = "b1",
            title = "Book",
            author = null,
            coverPath = null,
            durationMs = durationMs,
            addedAt = 0,
            completed = false,
            updatedAt = 0,
        )

    private fun TestScope.player() = FakePlayer(backgroundScope, tickMs = 100)

    @Test
    fun startsIdleWithNothingLoaded() =
        runTest {
            val player = player()
            assertEquals(PlayerState(), player.state.value)
        }

    @Test
    fun playWithoutBookDoesNothing() =
        runTest {
            val player = player()
            player.play()
            assertEquals(PlaybackState.IDLE, player.state.value.state)
        }

    @Test
    fun loadStaysPausedAtStartPosition() =
        runTest {
            val player = player()
            player.load(book(), startMs = 4_000)
            val state = player.state.value
            assertEquals(PlaybackState.IDLE, state.state)
            assertEquals("b1", state.bookId)
            assertEquals(4_000, state.positionMs)
            assertEquals(10_000, state.durationMs)
        }

    @Test
    fun positionAdvancesWhilePlayingAndStopsWhenPaused() =
        runTest {
            val player = player()
            player.load(book())
            player.play()
            advanceTimeBy(1_050)
            assertEquals(1_000, player.state.value.positionMs)
            player.pause()
            assertEquals(PlaybackState.PAUSED, player.state.value.state)
            advanceTimeBy(5_000)
            assertEquals(1_000, player.state.value.positionMs)
        }

    @Test
    fun resumesFromWherePaused() =
        runTest {
            val player = player()
            player.load(book())
            player.play()
            advanceTimeBy(550)
            player.pause()
            player.play()
            advanceTimeBy(550)
            assertEquals(PlaybackState.PLAYING, player.state.value.state)
            assertEquals(1_000, player.state.value.positionMs)
        }

    @Test
    fun seekKeepsStateAndClampsToBook() =
        runTest {
            val player = player()
            player.load(book())
            player.seekTo(3_000)
            assertEquals(3_000, player.state.value.positionMs)
            assertEquals(PlaybackState.IDLE, player.state.value.state)
            player.seekTo(99_000)
            assertEquals(10_000, player.state.value.positionMs)
            player.seekTo(-5)
            assertEquals(0, player.state.value.positionMs)
        }

    @Test
    fun completesAtEndOfBook() =
        runTest {
            val player = player()
            player.load(book(durationMs = 1_000))
            player.play()
            advanceTimeBy(5_000)
            assertEquals(PlaybackState.COMPLETED, player.state.value.state)
            assertEquals(1_000, player.state.value.positionMs)
        }

    @Test
    fun playAfterCompletionRestartsFromBeginning() =
        runTest {
            val player = player()
            player.load(book(durationMs = 1_000))
            player.play()
            advanceTimeBy(5_000)
            player.play()
            assertEquals(PlaybackState.PLAYING, player.state.value.state)
            assertEquals(0, player.state.value.positionMs)
        }

    @Test
    fun pauseWhenNotPlayingDoesNothing() =
        runTest {
            val player = player()
            player.load(book())
            player.pause()
            assertEquals(PlaybackState.IDLE, player.state.value.state)
        }

    @Test
    fun unknownDurationNeverCompletes() =
        runTest {
            val player = player()
            player.load(book(durationMs = null))
            assertNull(player.state.value.durationMs)
            player.play()
            advanceTimeBy(60_000)
            assertEquals(PlaybackState.PLAYING, player.state.value.state)
        }

    @Test
    fun loadingAnotherBookStopsPlayback() =
        runTest {
            val player = player()
            player.load(book())
            player.play()
            advanceTimeBy(500)
            player.load(book().copy(id = "b2"))
            advanceTimeBy(5_000)
            assertEquals(PlaybackState.IDLE, player.state.value.state)
            assertEquals("b2", player.state.value.bookId)
            assertEquals(0, player.state.value.positionMs)
        }

    @Test
    fun fadeLeadsToPause() =
        runTest {
            val player = player()
            player.load(book())
            player.play()
            player.fadeOutAndPause(1_000)
            assertEquals(PlaybackState.FADING, player.state.value.state)
            advanceTimeBy(1_050)
            assertEquals(PlaybackState.PAUSED, player.state.value.state)
        }

    @Test
    fun playingDuringAFadeCancelsIt() =
        runTest {
            val player = player()
            player.load(book())
            player.play()
            player.fadeOutAndPause(1_000)
            player.play()
            advanceTimeBy(5_000)
            assertEquals(PlaybackState.PLAYING, player.state.value.state)
        }

    @Test
    fun speedMakesThePositionAdvanceFaster() =
        runTest {
            val player = player()
            player.load(book())
            player.setSpeed(2f)
            player.play()
            advanceTimeBy(1_050)
            assertEquals(2_000, player.state.value.positionMs)
            assertEquals(2f, player.state.value.speed)
        }

    @Test
    fun theSpeedSurvivesLoadingABook() =
        runTest {
            val player = player()
            player.setSpeed(1.5f)
            player.load(book())
            assertEquals(1.5f, player.state.value.speed)
        }
}
