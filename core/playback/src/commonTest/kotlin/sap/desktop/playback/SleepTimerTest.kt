package sap.desktop.playback

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import sap.desktop.model.Book
import sap.desktop.model.Chapter
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class SleepTimerTest {
    private fun book() = Book("b1", "b1", "Book", null, null, 10_000_000, 0, false, 0)

    private fun run(block: suspend TestScope.(FakePlayer, SleepTimer) -> Unit) =
        runTest(UnconfinedTestDispatcher()) {
            val player =
                FakePlayer(
                    backgroundScope,
                    tickMs = 100,
                    chaptersOf = {
                        listOf(
                            Chapter(it.id, "One", 0),
                            Chapter(it.id, "Two", 30_000),
                        )
                    },
                )
            player.load(book())
            block(player, SleepTimer(player, backgroundScope))
        }

    @Test
    fun startsRunningWithTheFullTime() =
        run { _, timer ->
            timer.start(60_000)
            assertEquals(SleepTimerState.Running(60_000), timer.state.value)
        }

    @Test
    fun countsDownOnlyWhilePlaying() =
        run { player, timer ->
            timer.start(60_000)
            advanceTimeBy(10_500)
            assertEquals(SleepTimerState.Running(60_000), timer.state.value)
            player.play()
            advanceTimeBy(10_500)
            assertEquals(SleepTimerState.Running(50_000), timer.state.value)
            player.pause()
            advanceTimeBy(30_000)
            assertEquals(SleepTimerState.Running(50_000), timer.state.value)
        }

    @Test
    fun fadesWhenFiveSecondsRemainAndPausesAtTheEndOfTheTime() =
        run { player, timer ->
            timer.start(60_000)
            player.play()
            advanceTimeBy(54_500)
            assertEquals(PlaybackState.PLAYING, player.state.value.state)
            advanceTimeBy(1_000)
            assertEquals(PlaybackState.FADING, player.state.value.state)
            assertEquals(SleepTimerState.Fading, timer.state.value)
            advanceTimeBy(5_000)
            assertEquals(PlaybackState.PAUSED, player.state.value.state)
            assertEquals(SleepTimerState.Off, timer.state.value)
        }

    @Test
    fun theSoundIsGoneWhenTheChosenTimeIsUp() =
        run { player, timer ->
            timer.start(60_000)
            player.play()
            advanceTimeBy(60_050)
            assertEquals(PlaybackState.PAUSED, player.state.value.state)
        }

    @Test
    fun aTimerOfFiveSecondsOrLessFadesImmediately() =
        run { player, timer ->
            player.play()
            timer.start(3_000)
            assertEquals(PlaybackState.FADING, player.state.value.state)
        }

    @Test
    fun cancelBeforeTheFadeKeepsPlaying() =
        run { player, timer ->
            timer.start(60_000)
            player.play()
            advanceTimeBy(5_000)
            timer.cancel()
            assertEquals(SleepTimerState.Off, timer.state.value)
            advanceTimeBy(120_000)
            assertEquals(PlaybackState.PLAYING, player.state.value.state)
        }

    @Test
    fun cancelDuringTheFadeKeepsPlaying() =
        run { player, timer ->
            timer.start(10_000)
            player.play()
            advanceTimeBy(6_000)
            assertEquals(PlaybackState.FADING, player.state.value.state)
            timer.cancel()
            assertEquals(PlaybackState.PLAYING, player.state.value.state)
            assertEquals(SleepTimerState.Off, timer.state.value)
            advanceTimeBy(30_000)
            assertEquals(PlaybackState.PLAYING, player.state.value.state)
        }

    @Test
    fun startingAgainReplacesTheTimer() =
        run { player, timer ->
            player.play()
            timer.start(30_000)
            advanceTimeBy(10_500)
            timer.start(60_000)
            assertEquals(SleepTimerState.Running(60_000), timer.state.value)
            advanceTimeBy(40_000)
            assertEquals(PlaybackState.PLAYING, player.state.value.state)
        }

    @Test
    fun aManualPauseDuringTheFadeEndsTheTimer() =
        run { player, timer ->
            timer.start(10_000)
            player.play()
            advanceTimeBy(6_000)
            player.pause()
            assertEquals(SleepTimerState.Off, timer.state.value)
        }

    @Test
    fun endOfChapterShowsTheTimeLeftInTheChapter() =
        run { player, timer ->
            player.play()
            timer.startAtChapterEnd()
            assertEquals(SleepTimerState.Running(30_000, atChapterEnd = true), timer.state.value)
        }

    @Test
    fun endOfChapterFadesSoTheSoundIsGoneAtTheBoundary() =
        run { player, timer ->
            player.play()
            timer.startAtChapterEnd()
            advanceTimeBy(24_500)
            assertEquals(PlaybackState.PLAYING, player.state.value.state)
            advanceTimeBy(1_000)
            assertEquals(PlaybackState.FADING, player.state.value.state)
            advanceTimeBy(5_000)
            assertEquals(PlaybackState.PAUSED, player.state.value.state)
            assertEquals(
                true,
                player.state.value.positionMs in 29_900..30_300,
                "was ${player.state.value.positionMs}",
            )
        }

    @Test
    fun endOfChapterFollowsASeek() =
        run { player, timer ->
            player.play()
            timer.startAtChapterEnd()
            advanceTimeBy(3_500)
            player.seekTo(20_000)
            advanceTimeBy(1_500)
            assertEquals(SleepTimerState.Running(9_500, atChapterEnd = true), timer.state.value)
        }

    @Test
    fun endOfChapterInTheLastChapterEndsAtTheEndOfTheBook() =
        run { player, timer ->
            player.seekTo(9_990_000)
            player.play()
            timer.startAtChapterEnd()
            assertEquals(SleepTimerState.Running(10_000, atChapterEnd = true), timer.state.value)
        }

    @Test
    fun endOfChapterCountsRealTimeAtHigherSpeeds() =
        run { player, timer ->
            player.setSpeed(2f)
            player.play()
            timer.startAtChapterEnd()
            assertEquals(SleepTimerState.Running(15_000, atChapterEnd = true), timer.state.value)
        }
}
