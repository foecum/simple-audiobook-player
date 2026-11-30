package sap.desktop.platform

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import sap.desktop.FakeConfigStore
import sap.desktop.FakeFolderPicker
import sap.desktop.FakeSyncer
import sap.desktop.model.SyncBackendType
import sap.desktop.sync.SyncResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

@OptIn(ExperimentalCoroutinesApi::class)
class SyncServiceTest {
    private class Setup(
        scope: TestScope,
        folder: String? = null,
        val syncer: FakeSyncer = FakeSyncer(),
    ) {
        val config =
            FakeConfigStore().also { store ->
                if (folder != null) {
                    store.settings =
                        store.settings.copy(syncBackend = SyncBackendType.FILE, syncPath = folder)
                }
            }
        val picker = FakeFolderPicker()
        val settings = SettingsHolder(config, scope.backgroundScope)
        var seeded = 0
        val service =
            SyncService(
                syncer,
                settings,
                picker,
                scope.backgroundScope,
                SyncHooks({ seeded++ }, { syncer.boundTo += it }),
                intervalMs = 60_000,
            )
    }

    @Test
    fun doesNothingWhileSyncIsOff() =
        runTest(UnconfinedTestDispatcher()) {
            val s = Setup(this)
            s.service.start()
            s.service.syncNow()
            runCurrent()
            assertEquals(0, s.syncer.runs)
            assertEquals(SyncStatus.Off, s.service.status.value)
            assertEquals(1, s.seeded, "the clock is seeded even when off")
        }

    @Test
    fun syncsAtStartWhenAFolderIsChosenAndBindsTheSyncPositionToIt() =
        runTest(UnconfinedTestDispatcher()) {
            val s = Setup(this, folder = "/shared")
            s.service.start()
            runCurrent()
            assertEquals(1, s.syncer.runs)
            assertEquals(listOf("/shared"), s.syncer.boundTo.distinct())
            assertEquals(SyncStatus.Idle(1), s.service.status.value)
        }

    @Test
    fun syncsAgainEveryIntervalWhileOn() =
        runTest(UnconfinedTestDispatcher()) {
            val s = Setup(this, folder = "/shared")
            s.service.start()
            runCurrent()
            advanceTimeBy(60_001)
            assertEquals(2, s.syncer.runs)
            advanceTimeBy(60_000)
            assertEquals(3, s.syncer.runs)
        }

    @Test
    fun aFailureIsShownAndTheNextRoundTriesAgain() =
        runTest(UnconfinedTestDispatcher()) {
            val s = Setup(this, folder = "/shared")
            s.syncer.result = SyncResult.Failed("The sync folder is not available: /shared")
            s.service.start()
            runCurrent()
            val failed = assertIs<SyncStatus.Failed>(s.service.status.value)
            assertEquals("The sync folder is not available: /shared", failed.message)
            s.syncer.result = SyncResult.Success(1, 1, 42)
            advanceTimeBy(60_001)
            assertEquals(SyncStatus.Idle(42), s.service.status.value)
        }

    @Test
    fun syncNowRunsAtOnceWhenOn() =
        runTest(UnconfinedTestDispatcher()) {
            val s = Setup(this, folder = "/shared")
            s.service.start()
            runCurrent()
            s.service.syncNow()
            runCurrent()
            assertEquals(2, s.syncer.runs)
        }

    @Test
    fun turningItOnWithoutAFolderAsksForOneAndThenSyncs() =
        runTest(UnconfinedTestDispatcher()) {
            val s = Setup(this)
            s.service.start()
            s.picker.answer = "/picked"
            s.service.setEnabled(true)
            runCurrent()
            assertEquals(SyncBackendType.FILE, s.config.settings.syncBackend)
            assertEquals("/picked", s.config.settings.syncPath)
            assertEquals(1, s.syncer.runs)
        }

    @Test
    fun cancellingTheFolderChooserLeavesSyncOff() =
        runTest(UnconfinedTestDispatcher()) {
            val s = Setup(this)
            s.service.start()
            s.picker.answer = null
            s.service.setEnabled(true)
            runCurrent()
            assertEquals(SyncBackendType.NONE, s.config.settings.syncBackend)
            assertEquals(0, s.syncer.runs)
        }

    @Test
    fun turningItOffStopsSyncingButKeepsTheFolder() =
        runTest(UnconfinedTestDispatcher()) {
            val s = Setup(this, folder = "/shared")
            s.service.start()
            runCurrent()
            s.service.setEnabled(false)
            runCurrent()
            advanceTimeBy(300_000)
            assertEquals(1, s.syncer.runs)
            assertEquals(SyncStatus.Off, s.service.status.value)
            assertEquals("/shared", s.config.settings.syncPath)
            s.service.setEnabled(true)
            runCurrent()
            assertEquals(2, s.syncer.runs, "back on with the remembered folder, no chooser needed")
        }

    @Test
    fun choosingAnotherFolderRebindsAndSyncsToIt() =
        runTest(UnconfinedTestDispatcher()) {
            val s = Setup(this, folder = "/one")
            s.service.start()
            runCurrent()
            s.picker.answer = "/two"
            s.service.chooseFolder()
            runCurrent()
            assertEquals(listOf("/one", "/two"), s.syncer.boundTo.distinct())
            assertEquals(2, s.syncer.runs)
        }

    @Test
    fun syncingOnQuitRunsOnceWhenOnAndNotWhenOff() =
        runTest(UnconfinedTestDispatcher()) {
            val off = Setup(this)
            off.service.syncOnQuit()
            assertEquals(0, off.syncer.runs)
            val on = Setup(this, folder = "/shared")
            runCurrent()
            on.service.syncOnQuit()
            assertEquals(1, on.syncer.runs)
        }

    @Test
    fun aQuitSyncThatNeverFinishesDoesNotHoldUpQuitting() =
        runTest(UnconfinedTestDispatcher()) {
            val never = CompletableDeferred<SyncResult>()
            val syncer =
                object : sap.desktop.platform.Syncer {
                    override suspend fun sync() = never.await()
                }
            val config = FakeConfigStore()
            config.settings =
                config.settings.copy(syncBackend = SyncBackendType.FILE, syncPath = "/s")
            val settings = SettingsHolder(config, backgroundScope)
            runCurrent()
            val service =
                SyncService(
                    syncer,
                    settings,
                    FakeFolderPicker(),
                    backgroundScope,
                    SyncHooks({}, {}),
                )
            service.syncOnQuit(timeoutMs = 3_000)
            assertEquals(3_000, testScheduler.currentTime)
        }

    @Test
    fun syncNowBindsTheCurrentFolderFirst() =
        runTest(UnconfinedTestDispatcher()) {
            val s = Setup(this, folder = "/shared")
            runCurrent()
            s.service.syncNow()
            runCurrent()
            assertEquals(listOf("/shared"), s.syncer.boundTo.distinct())
            assertEquals(1, s.syncer.runs)
        }
}
