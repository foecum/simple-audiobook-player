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
class SpeedAndBoostTest {
    private val engine = FakeEngine()
    private val files = listOf(AudioFile("/b/1.mp3", 10_000), AudioFile("/b/2.mp3", 20_000))

    private fun book() = Book("b1", "b1", "Book", null, null, 30_000, 0, false, 0)

    private fun run(block: suspend TestScope.(TimelinePlayer) -> Unit) =
        runTest(
            UnconfinedTestDispatcher(),
        ) { block(TimelinePlayer(engine, { files }, backgroundScope)) }

    @Test
    fun speedStartsNormal() = run { player -> assertEquals(1.0f, player.state.value.speed) }

    @Test
    fun theSpeedIsPublishedAndGivenToTheEngine() =
        run { player ->
            player.setSpeed(1.5f)
            assertEquals(1.5f, player.state.value.speed)
            assertEquals(1.5f, engine.rates.last())
        }

    @Test
    fun speedIsKeptWithinTheSupportedRange() =
        run { player ->
            player.setSpeed(0.1f)
            assertEquals(MIN_SPEED, player.state.value.speed)
            player.setSpeed(9f)
            assertEquals(MAX_SPEED, player.state.value.speed)
        }

    @Test
    fun aSpeedChosenBeforeLoadingCarriesIntoTheBook() =
        run { player ->
            player.setSpeed(1.75f)
            player.load(book())
            assertEquals(1.75f, player.state.value.speed)
        }

    @Test
    fun loadingAnotherBookKeepsTheSpeed() =
        run { player ->
            player.load(book())
            player.setSpeed(2f)
            player.load(book().copy(id = "b2"))
            assertEquals(2f, player.state.value.speed)
        }

    @Test
    fun theSpeedIsGivenToEveryFileThatStarts() =
        run { player ->
            player.load(book())
            player.setSpeed(1.5f)
            engine.rates.clear()
            player.play()
            assertEquals(listOf(1.5f), engine.rates)
            engine.ended()
            assertEquals(listOf(1.5f, 1.5f), engine.rates)
            player.seekTo(2_000)
            assertEquals(3, engine.rates.size)
        }

    @Test
    fun seekingIntoAnotherFileWhilePlayingAppliesTheSpeedToIt() =
        run { player ->
            player.load(book())
            player.setSpeed(2.5f)
            player.play()
            engine.rates.clear()
            player.seekTo(15_000)
            assertEquals(listOf(2.5f), engine.rates)
        }

    @Test
    fun positionsStayInBookTimeAtAnySpeed() =
        run { player ->
            player.load(book(), startMs = 4_000)
            player.setSpeed(2f)
            player.play()
            assertEquals(4_000, player.state.value.positionMs)
            engine.time(5_000)
            assertEquals(5_000, player.state.value.positionMs)
        }

    @Test
    fun boostSetsTheVolume() =
        run { player ->
            player.setVolumeBoost(3f)
            assertEquals(141, engine.volumes.last())
            player.setVolumeBoost(6f)
            assertEquals(200, engine.volumes.last())
            player.setVolumeBoost(0f)
            assertEquals(100, engine.volumes.last())
        }

    @Test
    fun boostIsKeptWithinRange() =
        run { player ->
            player.setVolumeBoost(20f)
            assertEquals(200, engine.volumes.last())
            player.setVolumeBoost(-4f)
            assertEquals(100, engine.volumes.last())
        }

    @Test
    fun aBoostIsAppliedAgainWhenAFileStarts() =
        run { player ->
            player.load(book())
            player.setVolumeBoost(6f)
            engine.volumes.clear()
            player.play()
            assertEquals(listOf(200), engine.volumes)
            engine.ended()
            assertEquals(listOf(200, 200), engine.volumes)
        }

    @Test
    fun withoutABoostStartingAFileLeavesTheVolumeAlone() =
        run { player ->
            player.load(book())
            player.play()
            engine.ended()
            assertTrue(engine.volumes.isEmpty())
        }

    @Test
    fun aFadeStartsFromTheBoostedVolumeAndEndsBackAtIt() =
        run { player ->
            player.load(book())
            player.setVolumeBoost(6f)
            player.play()
            engine.volumes.clear()
            player.fadeOutAndPause(1_000)
            advanceTimeBy(1_050)
            assertEquals(180, engine.volumes.first())
            assertEquals(0, engine.volumes[engine.volumes.size - 2])
            assertEquals(200, engine.volumes.last())
            assertEquals(PlaybackState.PAUSED, player.state.value.state)
        }

    @Test
    fun aBoostChangedDuringAFadeTakesEffectWhenItEnds() =
        run { player ->
            player.load(book())
            player.setVolumeBoost(6f)
            player.play()
            player.fadeOutAndPause(1_000)
            advanceTimeBy(300)
            val before = engine.volumes.size
            player.setVolumeBoost(0f)
            assertEquals(before, engine.volumes.size, "no jump in the middle of the fade")
            advanceTimeBy(800)
            assertEquals(100, engine.volumes.last())
        }
}
