package sap.desktop.library

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import java.nio.file.Path
import java.nio.file.Paths
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryWatcherTest {
    private val root: Path = Paths.get("/library")
    private val empty = SyncReport(0, 0, 0, emptyList())
    private val signals = MutableSharedFlow<Unit>(extraBufferCapacity = 64)

    private class FakeSync(
        private val scope: TestScope,
        var duration: Long = 0,
    ) : LibrarySync {
        var calls = 0
        var running = 0
        var maxRunning = 0
        val failFirst = mutableListOf<Boolean>()
        val callTimes = mutableListOf<Long>()

        override suspend fun sync(root: Path): SyncReport {
            calls++
            callTimes += scope.currentTime
            if (failFirst.isNotEmpty() && failFirst.removeAt(0)) {
                throw LibraryRootUnavailableException(root.toString())
            }
            running++
            maxRunning = maxOf(maxRunning, running)
            delay(duration)
            running--
            return SyncReport(0, 0, 0, emptyList())
        }
    }

    private fun TestScope.watcher(
        sync: LibrarySync,
        source: ChangeSource = ChangeSource { signals },
    ) = LibraryWatcher(
        sync,
        source,
        quietPeriod = 2.seconds,
        initialBackoff = 5.seconds,
        maxBackoff = 60.seconds,
    )

    private fun TestScope.collect(watcher: LibraryWatcher): MutableList<WatchUpdate> {
        val updates = mutableListOf<WatchUpdate>()
        backgroundScope.launch { watcher.watch(root).collect { updates += it } }
        return updates
    }

    @Test
    fun syncsOnceImmediatelyOnStart() =
        runTest {
            val sync = FakeSync(this)
            val updates = collect(watcher(sync))
            testScheduler.runCurrent()
            assertEquals(listOf<WatchUpdate>(WatchUpdate.Synced(empty)), updates)
            assertEquals(0, currentTime)
        }

    @Test
    fun burstOfChangesCausesOneSyncAfterTheQuietPeriod() =
        runTest {
            val sync = FakeSync(this)
            collect(watcher(sync))
            testScheduler.runCurrent()
            repeat(10) {
                signals.emit(Unit)
                advanceTimeBy(100.milliseconds)
            }
            assertEquals(1, sync.calls)
            advanceTimeBy(2.seconds)
            testScheduler.runCurrent()
            assertEquals(2, sync.calls)
        }

    @Test
    fun changeDuringSyncGivesExactlyOneFollowUpAndNeverOverlaps() =
        runTest {
            val sync = FakeSync(this)
            collect(watcher(sync))
            testScheduler.runCurrent()
            sync.duration = 5_000

            signals.emit(Unit)
            advanceTimeBy(2.seconds + 100.milliseconds) // second sync starts
            assertEquals(2, sync.calls)
            repeat(3) { signals.emit(Unit) } // arrive while it runs
            advanceTimeBy(10.seconds)
            testScheduler.runCurrent()

            assertEquals(3, sync.calls)
            assertEquals(1, sync.maxRunning)
        }

    @Test
    fun unavailableRootBacksOffExponentiallyThenRecovers() =
        runTest {
            val sync = FakeSync(this)
            sync.failFirst += listOf(true, true)
            val updates = collect(watcher(sync))

            advanceTimeBy(20.seconds)
            testScheduler.runCurrent()

            assertIs<WatchUpdate.RootUnavailable>(updates[0])
            assertIs<WatchUpdate.RootUnavailable>(updates[1])
            assertIs<WatchUpdate.Synced>(updates[2])
            assertEquals(listOf(0L, 5_000L, 15_000L), sync.callTimes)
        }

    @Test
    fun rootLostDuringWatchingBacksOffAndResyncsWhenBack() =
        runTest {
            val sync = FakeSync(this)
            val updates = collect(watcher(sync))
            testScheduler.runCurrent()

            sync.failFirst += true
            signals.emit(Unit)
            advanceTimeBy(2.seconds + 100.milliseconds)
            assertIs<WatchUpdate.RootUnavailable>(updates.last())

            advanceTimeBy(6.seconds)
            testScheduler.runCurrent()
            assertIs<WatchUpdate.Synced>(updates.last())
            assertEquals(3, sync.calls)
        }

    @Test
    fun sourceEndingTriggersResync() =
        runTest {
            val sync = FakeSync(this)
            collect(watcher(sync, ChangeSource { flow { } }))
            advanceTimeBy(6.seconds)
            testScheduler.runCurrent()
            assertEquals(2, sync.calls)
        }

    @Test
    fun registrationFailureIsReportedAndEndsTheFlow() =
        runTest {
            val sync = FakeSync(this)
            val failing =
                ChangeSource {
                    flow<Unit> {
                        throw WatchRegistrationException(
                            "limit reached",
                            java.io.IOException(),
                        )
                    }
                }
            val updates = mutableListOf<WatchUpdate>()
            watcher(sync, failing).watch(root).collect { updates += it }

            assertEquals(2, updates.size)
            assertIs<WatchUpdate.Synced>(updates[0])
            assertEquals(WatchUpdate.WatchFailed("limit reached"), updates[1])
        }
}
