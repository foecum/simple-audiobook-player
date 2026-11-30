package sap.desktop.sync

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import sap.desktop.model.Theme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SyncEngineTest {
    private val backend = FakeBackend()
    private val a = Device("devA", backend, clock = 1_000)
    private val b = Device("devB", backend, clock = 2_000)

    private fun run(block: suspend CoroutineScope.() -> Unit) =
        runTest(UnconfinedTestDispatcher()) { block() }

    @Test
    fun theFirstSyncReadsASnapshotAndLaterOnesPullFromTheCursor() =
        run {
            a.sync()
            assertEquals(1, backend.snapshots)
            a.sync()
            assertEquals(1, backend.snapshots)
            assertEquals(1, backend.pulls.size)
        }

    @Test
    fun aNewBookAndItsProgressAndBookmarksReachTheOtherDevice() =
        run {
            a.store.books["x"] = book("x", at = 100)
            a.store.progressRows["x"] = progress("x", 5_000, at = 200)
            a.store.bookmarks["m"] = bookmark("m", "x", at = 300)
            assertIs<SyncResult.Success>(a.sync())
            b.sync()
            assertEquals(book("x", at = 100), b.store.books["x"])
            assertEquals(progress("x", 5_000, at = 200), b.store.progressRows["x"])
            assertEquals(bookmark("m", "x", at = 300), b.store.bookmarks["m"])
        }

    @Test
    fun resultsCountWhatWasPulledAndPushed() =
        run {
            a.store.books["x"] = book("x")
            a.sync()
            b.store.books["y"] = book("y", folder = "other")
            val result = assertIs<SyncResult.Success>(b.sync())
            assertEquals(1, result.pulled)
            assertEquals(1, result.pushed)
        }

    @Test
    fun whatCameFromAnotherDeviceIsNotSentStraightBack() =
        run {
            a.store.books["x"] = book("x", at = 100)
            a.sync()
            b.sync()
            val pushesBefore = backend.sets.size
            b.sync()
            b.sync()
            assertEquals(pushesBefore, backend.sets.size, "B has nothing of its own to send")
        }

    @Test
    fun anEchoIsNotSentLaterEitherWhenTheRemoteTimestampIsAheadOfOurClock() =
        run {
            a.clock = 50_000
            a.store.books["x"] = book("x", at = 50_000)
            a.sync()
            b.clock = 1_000
            b.sync()
            repeat(3) { b.sync() }
            assertEquals(1, backend.sets.size, "only A ever pushed")
        }

    @Test
    fun aLocalChangeMadeAfterSyncingWithAFutureTimestampIsStillPushed() =
        run {
            a.clock = 50_000
            a.store.books["x"] = book("x", at = 50_000)
            a.sync()
            b.clock = 1_000
            b.sync()
            b.store.bookmarks["m"] = bookmark("m", "x", at = 1_500)
            b.sync()
            a.sync()
            assertEquals(bookmark("m", "x", at = 1_500), a.store.bookmarks["m"])
        }

    @Test
    fun theOwnChangesOfThisDeviceAreIgnoredWhenTheyComeBack() =
        run {
            a.store.books["x"] = book("x", at = 100)
            a.sync()
            a.store.books["x"] = book("x", at = 150, title = "edited here")
            a.store.books["x"] = a.store.books["x"]!!
            val before = a.store.snapshot()
            a.sync()
            assertEquals(before, a.store.snapshot())
        }

    @Test
    fun aProgressChangeSendsItsBookAlongSoTheOtherSideCanStoreIt() =
        run {
            a.store.books["x"] = book("x", at = 100)
            a.sync()
            a.state.state = a.state.state.copy(pushedThrough = 10_000)
            a.store.progressRows["x"] = progress("x", 7, at = 20_000)
            a.sync()
            assertTrue(
                backend.sets
                    .last()
                    .books
                    .any { it.id == "x" },
            )
        }

    @Test
    fun aBookWhoseFolderIsGoneHereIsNotPushedAsADelete() =
        run {
            a.store.books["x"] = book("x", at = 100)
            a.sync()
            a.store.books["x"] = book("x", at = 500, deleted = true)
            a.sync()
            b.sync()
            assertFalse(b.store.books["x"]!!.deleted, "the other device keeps the book")
        }

    @Test
    fun aBookmarkDeleteIsPushed() =
        run {
            a.store.books["x"] = book("x")
            a.store.bookmarks["m"] = bookmark("m", "x", at = 100)
            a.sync()
            b.sync()
            a.store.bookmarks["m"] = bookmark("m", "x", at = 900, deleted = true)
            a.clock = 5_000
            a.sync()
            b.sync()
            assertTrue(b.store.bookmarks["m"]!!.deleted)
        }

    @Test
    fun anIncomingDeleteIsAppliedWhenNewer() =
        run {
            a.store.books["x"] = book("x", at = 100)
            a.sync()
            b.sync()
            backend.sets +=
                ChangeSet(
                    listOf(book("x", at = 900, deleted = true)),
                    emptyList(),
                    emptyList(),
                    null,
                    "devC",
                    9_000,
                )
            b.sync()
            assertTrue(b.store.books["x"]!!.deleted)
        }

    @Test
    fun anIncomingDeleteOlderThanOurEditIsIgnored() =
        run {
            b.store.books["x"] = book("x", at = 800, title = "edited")
            backend.sets +=
                ChangeSet(
                    listOf(book("x", at = 300, deleted = true)),
                    emptyList(),
                    emptyList(),
                    null,
                    "devC",
                    9_000,
                )
            b.sync()
            assertFalse(b.store.books["x"]!!.deleted)
            assertEquals("edited", b.store.books["x"]!!.title)
        }

    @Test
    fun syncedSettingsTravelAndLocalOnesStay() =
        run {
            a.settings.value =
                a.settings.value.copy(
                    theme = Theme.DARK,
                    updatedAt = 4_000,
                    libraryRootPath = "/a/books",
                )
            a.sync()
            b.settings.value = b.settings.value.copy(libraryRootPath = "/b/books")
            b.sync()
            assertEquals(Theme.DARK, b.settings.value.theme)
            assertEquals("/b/books", b.settings.value.libraryRootPath)
            assertEquals("devB", b.settings.value.deviceId)
        }

    @Test
    fun anOlderRemoteSettingsDoesNotOverwriteANewerLocalOne() =
        run {
            a.settings.value = a.settings.value.copy(theme = Theme.DARK, updatedAt = 1_000)
            a.sync()
            b.settings.value = b.settings.value.copy(theme = Theme.LIGHT, updatedAt = 3_000)
            b.sync()
            assertEquals(Theme.LIGHT, b.settings.value.theme)
            a.sync()
            assertEquals(Theme.LIGHT, a.settings.value.theme, "and the newer one reaches A")
        }

    @Test
    fun aFailedPullGivesAMessageAndChangesNothing() =
        run {
            a.store.books["x"] = book("x")
            a.sync()
            backend.failPull = "the folder is gone"
            val result = assertIs<SyncResult.Failed>(b.sync())
            assertTrue(result.message.contains("the folder is gone"))
            assertTrue(b.store.books.isEmpty())
            assertNull(b.state.state.pulledCursor)
        }

    @Test
    fun aFailedPushKeepsThePushPositionSoTheNextSyncRetries() =
        run {
            a.store.books["x"] = book("x", at = 100)
            backend.failPush = "disk full"
            val failed = assertIs<SyncResult.Failed>(a.sync())
            assertTrue(failed.message.contains("disk full"))
            assertEquals(0, a.state.state.pushedThrough)
            backend.failPush = null
            assertIs<SyncResult.Success>(a.sync())
            b.sync()
            assertEquals("x", b.store.books["x"]?.id)
        }

    @Test
    fun aFailedPushStillKeepsWhatWasPulled() =
        run {
            a.store.books["x"] = book("x")
            a.sync()
            b.store.bookmarks.clear()
            b.store.books["y"] = book("y", folder = "other")
            backend.failPush = "disk full"
            b.sync()
            assertTrue("x" in b.store.books, "the pull was applied")
            assertEquals(1, b.state.state.pulledCursor)
        }

    @Test
    fun syncingTwiceChangesNothing() =
        run {
            a.store.books["x"] = book("x")
            a.store.progressRows["x"] = progress("x", 5, 200)
            a.sync()
            b.sync()
            val snap = b.store.snapshot()
            val sets = backend.sets.size
            b.sync()
            a.sync()
            assertEquals(snap, b.store.snapshot())
            assertEquals(sets, backend.sets.size)
        }

    @Test
    fun applyingTheSameChangeSetTwiceIsHarmless() =
        run {
            a.store.books["x"] = book("x")
            a.store.progressRows["x"] = progress("x", 5, 200)
            a.sync()
            b.sync()
            val snap = b.store.snapshot()
            backend.sets += backend.sets.first()
            b.sync()
            assertEquals(snap, b.store.snapshot())
        }

    @Test
    fun nothingToSendMeansNothingIsPushed() =
        run {
            a.sync()
            a.sync()
            assertEquals(0, backend.pushCalls)
        }

    @Test
    fun progressForABookWeNeverHeardOfIsSkippedNotACrash() =
        run {
            backend.sets +=
                ChangeSet(
                    emptyList(),
                    listOf(progress("ghost", 5, 100)),
                    listOf(bookmark("m", "ghost")),
                    null,
                    "devC",
                    1,
                )
            assertIs<SyncResult.Success>(b.sync())
            assertTrue(b.store.progressRows.isEmpty() && b.store.bookmarks.isEmpty())
        }

    @Test
    fun theSameBookWithDifferentIdsOnTwoDevicesBecomesOneBook() =
        run {
            a.store.books["id-b"] = book("id-b", folder = "Dune", at = 100)
            a.store.progressRows["id-b"] = progress("id-b", 9_000, at = 100)
            b.store.books["id-a"] = book("id-a", folder = "Dune", at = 200)
            b.store.bookmarks["m"] = bookmark("m", "id-a", at = 300)
            a.sync()
            b.sync()
            a.sync()
            assertEquals(setOf("id-a"), b.store.books.keys, "the smaller id wins on B")
            assertEquals(setOf("id-a"), a.store.books.keys, "and A renamed its book to match")
            assertEquals(listOf("id-b" to "id-a"), a.store.rekeys)
            assertEquals(
                9_000,
                a.store.progressRows["id-a"]?.positionMs,
                "progress followed the rename",
            )
            assertEquals("id-a", a.store.bookmarks["m"]?.bookId)
            assertEquals(
                9_000,
                b.store.progressRows["id-a"]?.positionMs,
                "and reached B under the shared id",
            )
        }

    @Test
    fun aSyncInProgressMakesAnotherWait() =
        run {
            val gate = CompletableDeferred<Unit>()
            val slow =
                object : SyncBackend by backend {
                    override suspend fun snapshot(): Result<PullResult> {
                        gate.await()
                        return backend.snapshot()
                    }
                }
            val device = Device("devS", slow)
            val first = async { device.sync() }
            val second = async { device.sync() }
            gate.complete(Unit)
            assertIs<SyncResult.Success>(first.await())
            assertIs<SyncResult.Success>(second.await())
            assertEquals(
                1,
                backend.snapshots,
                "the second sync waited and then pulled from the cursor",
            )
        }

    @Test
    fun theTimeOfASuccessIsTheEnginesClock() =
        run {
            a.clock = 77_000
            assertEquals(77_000, assertIs<SyncResult.Success>(a.sync()).atMs)
        }

    @Test
    fun aBackendThatThrowsIsReportedNotPropagated() =
        run {
            val broken =
                object : SyncBackend {
                    override suspend fun push(changes: ChangeSet): Result<Unit> = error("boom")

                    override suspend fun pull(since: Long): Result<PullResult> = error("boom")

                    override suspend fun snapshot(): Result<PullResult> = error("boom")
                }
            val result = assertIs<SyncResult.Failed>(Device("devX", broken).sync())
            assertEquals("boom", result.message)
        }
}
