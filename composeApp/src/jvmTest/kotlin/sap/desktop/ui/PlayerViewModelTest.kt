package sap.desktop.ui

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import sap.desktop.FakeConfigStore
import sap.desktop.database.AppDatabase
import sap.desktop.database.Clock
import sap.desktop.database.DatabaseFactory
import sap.desktop.platform.RepositoryProgressSink
import sap.desktop.platform.SettingsHolder
import sap.desktop.playback.FakePlayer
import sap.desktop.playback.PlaybackState
import sap.desktop.playback.ProgressRecorder
import sap.desktop.playback.SleepTimer
import sap.desktop.playback.SleepTimerState
import sap.desktop.testBook
import sap.desktop.ui.player.PlayerUiState
import sap.desktop.ui.player.PlayerViewModel
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class PlayerViewModelTest {
    private val db: AppDatabase = DatabaseFactory.inMemory(Clock.System, Dispatchers.Unconfined)

    @AfterTest
    fun close() = db.close()

    private val config = FakeConfigStore()
    private lateinit var settings: SettingsHolder

    private fun TestScope.viewModel(): PlayerViewModel {
        settings = SettingsHolder(config, backgroundScope)
        val player = FakePlayer(backgroundScope, tickMs = 100)
        val sink = RepositoryProgressSink(db.progress, db.books)
        val recorder = ProgressRecorder(player, sink, backgroundScope)
        recorder.start()
        val timer = SleepTimer(player, backgroundScope)
        return PlayerViewModel(
            player,
            db.books,
            db.progress,
            recorder,
            timer,
            settings,
            backgroundScope,
        )
    }

    private suspend fun PlayerViewModel.await(condition: (PlayerUiState) -> Boolean) =
        withTimeout(WAIT_MS) { state.first(condition) }

    private suspend fun PlayerViewModel.openAndWait(id: String): PlayerUiState {
        open(id)
        return await { it.book?.id == id }
    }

    @Test
    fun opensABookPausedAtTheStart() =
        runTest(UnconfinedTestDispatcher()) {
            db.books.upsert(testBook("a", title = "Alpha"))
            val state = viewModel().openAndWait("a")
            assertEquals("Alpha", state.book?.title)
            assertEquals(0, state.playback.positionMs)
            assertFalse(state.isPlaying)
        }

    @Test
    fun opensAtTheSavedPosition() =
        runTest(UnconfinedTestDispatcher()) {
            db.books.upsert(testBook("a"))
            db.progress.save("a", 12_000, 1.0f)
            assertEquals(12_000, viewModel().openAndWait("a").playback.positionMs)
        }

    @Test
    fun openingAnUnknownBookLeavesTheStateEmpty() =
        runTest(UnconfinedTestDispatcher()) {
            val vm = viewModel()
            vm.open("missing")
            assertNull(vm.state.value.book)
        }

    @Test
    fun toggleStartsAndPausesPlayback() =
        runTest(UnconfinedTestDispatcher()) {
            db.books.upsert(testBook("a"))
            val vm = viewModel()
            vm.openAndWait("a")
            vm.togglePlay()
            assertTrue(vm.await { it.isPlaying }.isPlaying)
            vm.togglePlay()
            assertEquals(
                PlaybackState.PAUSED,
                vm
                    .await {
                        it.playback.state == PlaybackState.PAUSED
                    }.playback.state,
            )
        }

    @Test
    fun seekMovesThePosition() =
        runTest(UnconfinedTestDispatcher()) {
            db.books.upsert(testBook("a"))
            val vm = viewModel()
            vm.openAndWait("a")
            vm.seekTo(30_000)
            assertEquals(30_000, vm.await { it.playback.positionMs == 30_000L }.playback.positionMs)
        }

    @Test
    fun finishedSeekSavesThePosition() =
        runTest(UnconfinedTestDispatcher()) {
            db.books.upsert(testBook("a"))
            val vm = viewModel()
            vm.openAndWait("a")
            vm.seekTo(30_000)
            vm.seekFinished()
            assertEquals(30_000, db.progress.get("a")?.positionMs)
        }

    @Test
    fun skipMovesBySecondsAndSavesWhereThatLands() =
        runTest(UnconfinedTestDispatcher()) {
            db.books.upsert(testBook("a"))
            val vm = viewModel()
            vm.openAndWait("a")
            vm.skip(30_000)
            assertEquals(30_000, vm.state.value.playback.positionMs)
            vm.skip(-10_000)
            assertEquals(20_000, db.progress.get("a")?.positionMs)
        }

    @Test
    fun skippingBackNeverGoesBeforeTheStart() =
        runTest(UnconfinedTestDispatcher()) {
            db.books.upsert(testBook("a"))
            val vm = viewModel()
            vm.openAndWait("a")
            vm.skip(-30_000)
            assertEquals(0, vm.state.value.playback.positionMs)
        }

    @Test
    fun switchingBooksSavesWhereTheOldOneWasLeft() =
        runTest(UnconfinedTestDispatcher()) {
            db.books.upsert(testBook("a"))
            db.books.upsert(testBook("b"))
            val vm = viewModel()
            vm.openAndWait("a")
            vm.seekTo(12_000)
            vm.openAndWait("b")
            assertEquals(12_000, db.progress.get("a")?.positionMs)
            assertNull(db.progress.get("b"))
        }

    @Test
    fun switchingBooksPausesAndCancelsTheSleepTimer() =
        runTest(UnconfinedTestDispatcher()) {
            db.books.upsert(testBook("a"))
            db.books.upsert(testBook("b"))
            val vm = viewModel()
            vm.openAndWait("a")
            vm.togglePlay()
            vm.startSleepTimer(30)
            vm.openAndWait("b")
            assertFalse(vm.state.value.isPlaying)
            assertEquals(SleepTimerState.Off, vm.state.value.sleepTimer)
        }

    @Test
    fun openingTheOpenBookAgainChangesNothing() =
        runTest(UnconfinedTestDispatcher()) {
            db.books.upsert(testBook("a"))
            val vm = viewModel()
            vm.openAndWait("a")
            vm.seekTo(5_000)
            vm.open("a")
            assertEquals(5_000, vm.state.value.playback.positionMs)
        }

    @Test
    fun aFinishedBookStartsOverAndIsNoLongerFinished() =
        runTest(UnconfinedTestDispatcher()) {
            db.books.upsert(testBook("a"))
            db.books.setCompleted("a", true)
            db.progress.save("a", 60_000, 1.0f)
            val vm = viewModel()
            assertEquals(0, vm.openAndWait("a").playback.positionMs)
            assertEquals(false, db.books.get("a")?.completed)
            assertEquals(0, db.progress.get("a")?.positionMs)
        }

    @Test
    fun startingAndCancellingTheSleepTimerShowsTheCountdown() =
        runTest(UnconfinedTestDispatcher()) {
            db.books.upsert(testBook("a"))
            val vm = viewModel()
            vm.openAndWait("a")
            vm.startSleepTimer(15)
            assertEquals(SleepTimerState.Running(15 * 60_000L), vm.state.value.sleepTimer)
            vm.cancelSleepTimer()
            assertEquals(SleepTimerState.Off, vm.state.value.sleepTimer)
        }

    @Test
    fun aBookOpensAtItsOwnSavedSpeed() =
        runTest(UnconfinedTestDispatcher()) {
            db.books.upsert(testBook("a"))
            db.progress.save("a", 5_000, 1.75f)
            assertEquals(1.75f, viewModel().openAndWait("a").playback.speed)
        }

    @Test
    fun aBookNeverPlayedOpensAtTheSpeedLastChosen() =
        runTest(UnconfinedTestDispatcher()) {
            config.settings = config.settings.copy(playbackSpeed = 1.5f)
            db.books.upsert(testBook("a"))
            assertEquals(1.5f, viewModel().openAndWait("a").playback.speed)
        }

    @Test
    fun switchingBooksSwitchesToTheNewBooksSpeed() =
        runTest(UnconfinedTestDispatcher()) {
            db.books.upsert(testBook("a"))
            db.books.upsert(testBook("b"))
            db.progress.save("a", 1_000, 2.0f)
            db.progress.save("b", 1_000, 1.25f)
            val vm = viewModel()
            assertEquals(2.0f, vm.openAndWait("a").playback.speed)
            assertEquals(1.25f, vm.openAndWait("b").playback.speed)
        }

    @Test
    fun openingABookAtAnotherSpeedWritesNothing() =
        runTest(UnconfinedTestDispatcher()) {
            config.settings = config.settings.copy(playbackSpeed = 1.5f)
            db.books.upsert(testBook("a"))
            db.books.upsert(testBook("b"))
            val vm = viewModel()
            vm.openAndWait("a")
            vm.openAndWait("b")
            assertNull(db.progress.get("a"))
            assertNull(db.progress.get("b"))
        }

    private companion object {
        const val WAIT_MS = 5_000L
    }

    @Test
    fun whenSyncRenamesTheOpenBookItKeepsPlayingUnderTheNewId() =
        runTest(UnconfinedTestDispatcher()) {
            db.books.upsert(testBook("old", title = "Dune"))
            db.books.upsert(testBook("new", title = "Dune"))
            val vm = viewModel()
            vm.openAndWait("old")
            vm.togglePlay()
            vm.onBookRekeyed("old", "new")
            val state = vm.await { it.book?.id == "new" }
            assertEquals("new", state.playback.bookId)
            assertTrue(state.isPlaying, "playback was not interrupted")
        }

    @Test
    fun aRenameOfAnotherBookChangesNothing() =
        runTest(UnconfinedTestDispatcher()) {
            db.books.upsert(testBook("a"))
            db.books.upsert(testBook("b"))
            val vm = viewModel()
            vm.openAndWait("a")
            vm.onBookRekeyed("x", "b")
            assertEquals(
                "a",
                vm.state.value.book
                    ?.id,
            )
            assertEquals("a", vm.state.value.playback.bookId)
        }
}
