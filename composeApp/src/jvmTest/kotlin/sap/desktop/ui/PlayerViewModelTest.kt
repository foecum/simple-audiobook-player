package sap.desktop.ui

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import sap.desktop.database.AppDatabase
import sap.desktop.database.Clock
import sap.desktop.database.DatabaseFactory
import sap.desktop.platform.RepositoryProgressSink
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
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class PlayerViewModelTest {
    private val db: AppDatabase = DatabaseFactory.inMemory(Clock.System, Dispatchers.Unconfined)

    @AfterTest
    fun close() = db.close()

    private fun kotlinx.coroutines.test.TestScope.viewModel(): PlayerViewModel {
        val player = FakePlayer(backgroundScope, tickMs = 100)
        val sink = RepositoryProgressSink(db.progress, db.books)
        val recorder = ProgressRecorder(player, sink, backgroundScope)
        recorder.start()
        return PlayerViewModel(
            player,
            db.books,
            db.progress,
            recorder,
            SleepTimer(player, backgroundScope),
            backgroundScope,
        )
    }

    private suspend fun PlayerViewModel.await(condition: (PlayerUiState) -> Boolean) =
        withTimeout(WAIT_MS) { state.first(condition) }

    @Test
    fun opensABookPausedAtTheStart() =
        runTest(UnconfinedTestDispatcher()) {
            db.books.upsert(testBook("a", title = "Alpha"))
            val vm = viewModel()
            vm.open("a")
            val state = vm.await { it.book != null }
            assertEquals("Alpha", state.book?.title)
            assertEquals(0, state.playback.positionMs)
            assertFalse(state.isPlaying)
        }

    @Test
    fun opensAtTheSavedPosition() =
        runTest(UnconfinedTestDispatcher()) {
            db.books.upsert(testBook("a"))
            db.progress.save("a", 12_000, 1.0f)
            val vm = viewModel()
            vm.open("a")
            assertEquals(12_000, vm.await { it.book != null }.playback.positionMs)
        }

    @Test
    fun openingAnUnknownBookLeavesTheStateEmpty() =
        runTest(UnconfinedTestDispatcher()) {
            val vm = viewModel()
            vm.open("missing")
            assertEquals(null, vm.state.value.book)
        }

    @Test
    fun toggleStartsAndPausesPlayback() =
        runTest(UnconfinedTestDispatcher()) {
            db.books.upsert(testBook("a"))
            val vm = viewModel()
            vm.open("a")
            vm.await { it.book != null }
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
            vm.open("a")
            vm.await { it.book != null }
            vm.seekTo(30_000)
            assertEquals(30_000, vm.await { it.playback.positionMs == 30_000L }.playback.positionMs)
        }

    @Test
    fun closingStopsPlayback() =
        runTest(UnconfinedTestDispatcher()) {
            db.books.upsert(testBook("a"))
            val vm = viewModel()
            vm.open("a")
            vm.await { it.book != null }
            vm.togglePlay()
            vm.close()
            assertEquals(PlaybackState.PAUSED, vm.state.value.playback.state)
        }

    @Test
    fun finishedSeekSavesThePosition() =
        runTest(UnconfinedTestDispatcher()) {
            db.books.upsert(testBook("a"))
            val vm = viewModel()
            vm.open("a")
            vm.await { it.book != null }
            vm.seekTo(30_000)
            vm.seekFinished()
            assertEquals(30_000, db.progress.get("a")?.positionMs)
        }

    @Test
    fun leavingTheScreenSavesThePosition() =
        runTest(UnconfinedTestDispatcher()) {
            db.books.upsert(testBook("a"))
            val vm = viewModel()
            vm.open("a")
            vm.await { it.book != null }
            vm.seekTo(12_000)
            vm.close()
            assertEquals(12_000, db.progress.get("a")?.positionMs)
        }

    @Test
    fun openingWithoutListeningWritesNoProgress() =
        runTest(UnconfinedTestDispatcher()) {
            db.books.upsert(testBook("a"))
            val vm = viewModel()
            vm.open("a")
            vm.await { it.book != null }
            vm.close()
            assertEquals(null, db.progress.get("a"))
        }

    @Test
    fun aFinishedBookStartsOverAndIsNoLongerFinished() =
        runTest(UnconfinedTestDispatcher()) {
            db.books.upsert(testBook("a"))
            db.books.setCompleted("a", true)
            db.progress.save("a", 60_000, 1.0f)
            val vm = viewModel()
            vm.open("a")
            assertEquals(0, vm.await { it.book != null }.playback.positionMs)
            assertEquals(false, db.books.get("a")?.completed)
        }

    @Test
    fun startingTheSleepTimerShowsTheCountdown() =
        runTest(UnconfinedTestDispatcher()) {
            db.books.upsert(testBook("a"))
            val vm = viewModel()
            vm.open("a")
            vm.await { it.book != null }
            vm.startSleepTimer(15)
            assertEquals(SleepTimerState.Running(15 * 60_000L), vm.state.value.sleepTimer)
            vm.cancelSleepTimer()
            assertEquals(SleepTimerState.Off, vm.state.value.sleepTimer)
        }

    @Test
    fun leavingTheScreenCancelsTheSleepTimer() =
        runTest(UnconfinedTestDispatcher()) {
            db.books.upsert(testBook("a"))
            val vm = viewModel()
            vm.open("a")
            vm.await { it.book != null }
            vm.startSleepTimer(30)
            vm.close()
            assertEquals(SleepTimerState.Off, vm.state.value.sleepTimer)
        }

    private companion object {
        const val WAIT_MS = 5_000L
    }
}
