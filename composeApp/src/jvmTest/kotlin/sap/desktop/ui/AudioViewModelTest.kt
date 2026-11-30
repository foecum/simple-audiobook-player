package sap.desktop.ui

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import sap.desktop.FakeConfigStore
import sap.desktop.database.AppDatabase
import sap.desktop.database.Clock
import sap.desktop.database.DatabaseFactory
import sap.desktop.platform.RepositoryProgressSink
import sap.desktop.platform.SettingsHolder
import sap.desktop.playback.FakePlayer
import sap.desktop.playback.ProgressRecorder
import sap.desktop.testBook
import sap.desktop.ui.player.AudioViewModel
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class AudioViewModelTest {
    private val db: AppDatabase = DatabaseFactory.inMemory(Clock.System, Dispatchers.Unconfined)
    private val config = FakeConfigStore()

    @AfterTest
    fun close() = db.close()

    private class Setup(
        val player: FakePlayer,
        val audio: AudioViewModel,
    )

    private fun TestScope.setup(): Setup {
        val player = FakePlayer(backgroundScope, tickMs = 100)
        val recorder =
            ProgressRecorder(player, RepositoryProgressSink(db.progress, db.books), backgroundScope)
        recorder.start()
        val settings = SettingsHolder(config, backgroundScope, Clock { 777L })
        return Setup(player, AudioViewModel(player, recorder, settings, backgroundScope))
    }

    @Test
    fun startsAtNormalSpeedWithNothingOn() =
        runTest(UnconfinedTestDispatcher()) {
            val s = setup()
            assertEquals(1.0f, s.audio.state.value.speed)
            assertEquals(0f, s.audio.state.value.boostDb)
            assertFalse(s.audio.state.value.skipSilence)
        }

    @Test
    fun startsAtTheSpeedLastChosen() =
        runTest(UnconfinedTestDispatcher()) {
            config.settings = config.settings.copy(playbackSpeed = 1.5f)
            val s = setup()
            assertEquals(1.5f, s.player.state.value.speed)
            assertEquals(1.5f, s.audio.state.value.speed)
        }

    @Test
    fun settingTheSpeedChangesThePlayerAndTheDefault() =
        runTest(UnconfinedTestDispatcher()) {
            val s = setup()
            s.audio.setSpeed(1.25f)
            assertEquals(1.25f, s.player.state.value.speed)
            assertEquals(1.25f, s.audio.state.value.speed)
            assertEquals(1.25f, config.settings.playbackSpeed)
            assertEquals(777L, config.settings.updatedAt)
        }

    @Test
    fun speedsAreKeptInRangeAndInStepsOfFiveHundredths() =
        runTest(UnconfinedTestDispatcher()) {
            val s = setup()
            s.audio.setSpeed(9f)
            assertEquals(3.0f, s.audio.state.value.speed)
            s.audio.setSpeed(0.1f)
            assertEquals(0.5f, s.audio.state.value.speed)
            s.audio.setSpeed(1.2299f)
            assertEquals(1.25f, s.audio.state.value.speed)
        }

    @Test
    fun theFineAdjustmentMovesInSmallSteps() =
        runTest(UnconfinedTestDispatcher()) {
            val s = setup()
            s.audio.nudgeSpeed(0.05f)
            assertEquals(1.05f, s.audio.state.value.speed)
            s.audio.nudgeSpeed(0.05f)
            s.audio.nudgeSpeed(0.05f)
            assertEquals(1.15f, s.audio.state.value.speed)
            s.audio.nudgeSpeed(-0.05f)
            assertEquals(1.1f, s.audio.state.value.speed)
        }

    @Test
    fun theOpenBookRemembersTheNewSpeed() =
        runTest(UnconfinedTestDispatcher()) {
            db.books.upsert(testBook("a"))
            val s = setup()
            s.player.load(testBook("a"), startMs = 4_000)
            s.audio.setSpeed(1.5f)
            assertEquals(1.5f, db.progress.get("a")?.speed)
            assertEquals(4_000, db.progress.get("a")?.positionMs)
        }

    @Test
    fun theBoostIsSavedAndGivenToThePlayer() =
        runTest(UnconfinedTestDispatcher()) {
            val s = setup()
            s.audio.setBoost(3f)
            assertEquals(3f, config.settings.volumeBoostDb)
            assertEquals(3f, s.player.volumeBoostDb)
            assertEquals(3f, s.audio.state.value.boostDb)
            assertEquals(777L, config.settings.updatedAt)
        }

    @Test
    fun theBoostIsKeptWithinTheSupportedRange() =
        runTest(UnconfinedTestDispatcher()) {
            val s = setup()
            s.audio.setBoost(20f)
            assertEquals(6f, config.settings.volumeBoostDb)
            s.audio.setBoost(-3f)
            assertEquals(0f, config.settings.volumeBoostDb)
        }

    @Test
    fun aSavedBoostIsAppliedAtStartup() =
        runTest(UnconfinedTestDispatcher()) {
            config.settings = config.settings.copy(volumeBoostDb = 4f)
            val s = setup()
            assertEquals(4f, s.player.volumeBoostDb)
        }

    @Test
    fun skipSilenceIsASyncedSetting() =
        runTest(UnconfinedTestDispatcher()) {
            val s = setup()
            s.audio.setSkipSilence(true)
            assertTrue(config.settings.skipSilence)
            assertTrue(s.audio.state.value.skipSilence)
            assertEquals(777L, config.settings.updatedAt)
            s.audio.setSkipSilence(false)
            assertFalse(config.settings.skipSilence)
        }
}
