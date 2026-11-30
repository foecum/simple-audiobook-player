package sap.desktop.syncfile

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import sap.desktop.model.Book
import sap.desktop.model.Bookmark
import sap.desktop.sync.ChangeSet
import sap.desktop.sync.PullResult
import sap.desktop.sync.WireFormat
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.name
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private const val HOUR = 3_600_000L

class FileSyncBackendTest {
    private val folder: Path = Files.createTempDirectory("sync")
    private var now = 1_000_000_000_000L

    private fun backend(
        device: String,
        lock: FileSyncBackend.Lock = FileSyncBackend.Lock(attempts = 1),
    ) = FileSyncBackend(folder, device, { now }, Dispatchers.Unconfined, lock)

    private val a = backend("devA")
    private val b = backend("devB")

    private fun book(
        id: String,
        at: Long = 1,
    ) = Book(id, "f-$id", "T$id", null, null, null, 1, false, at)

    private fun set(
        device: String,
        vararg books: Book,
        bookmarks: List<Bookmark> = emptyList(),
    ) = ChangeSet(books.toList(), emptyList(), bookmarks, null, device, now)

    private fun ids(result: PullResult) =
        result.changeSets
            .flatMap { it.books }
            .map { it.id }
            .sorted()

    private fun files() = Files.list(folder).use { s -> s.map { it.name }.toList().sorted() }

    @Test
    fun pushWritesOneFilePerPushAndLeavesNoTemporaryFiles() =
        runTest {
            a.push(set("devA", book("x"))).getOrThrow()
            now += 5
            a.push(set("devA", book("y"))).getOrThrow()
            assertEquals(2, files().size)
            assertTrue(files().all { it.endsWith("-devA.json") })
        }

    @Test
    fun anotherDeviceReadsWhatWasPushedButNeverItsOwnFiles() =
        runTest {
            a.push(set("devA", book("x"))).getOrThrow()
            assertEquals(listOf("x"), ids(b.snapshot().getOrThrow()))
            assertEquals(emptyList(), ids(a.snapshot().getOrThrow()))
        }

    @Test
    fun pullReturnsANewerCursorAndLaterPushesAreFound() =
        runTest {
            a.push(set("devA", book("x"))).getOrThrow()
            val first = b.snapshot().getOrThrow()
            now += 1_000
            a.push(set("devA", book("y"))).getOrThrow()
            val next = b.pull(first.cursor).getOrThrow()
            assertTrue("y" in ids(next))
            assertTrue(next.cursor >= first.cursor)
        }

    @Test
    fun twoPushesInTheSameMillisecondDoNotOverwriteEachOther() =
        runTest {
            a.push(set("devA", book("x"))).getOrThrow()
            a.push(set("devA", book("y"))).getOrThrow()
            assertEquals(listOf("x", "y"), ids(b.snapshot().getOrThrow()))
        }

    @Test
    fun filesOlderThanTheOverlapAreSkippedByAPullButNotBySnapshot() =
        runTest {
            a.push(set("devA", book("old"))).getOrThrow()
            now += 48 * HOUR
            a.push(set("devA", book("new"))).getOrThrow()
            assertEquals(listOf("new"), ids(b.pull(now).getOrThrow()))
            assertEquals(listOf("new", "old"), ids(b.snapshot().getOrThrow()))
        }

    @Test
    fun aPullWithinTheOverlapRereadsRecentFilesForClockSkew() =
        runTest {
            a.push(set("devA", book("x"))).getOrThrow()
            now += HOUR
            assertEquals(listOf("x"), ids(b.pull(now).getOrThrow()))
        }

    @Test
    fun damagedAndUnrelatedFilesAreIgnored() =
        runTest {
            a.push(set("devA", book("x"))).getOrThrow()
            Files.writeString(folder.resolve("0000000000001-devC.json"), "{ not json")
            Files.writeString(folder.resolve("notes.txt"), "hello")
            Files.writeString(folder.resolve(".half.tmp"), "{")
            assertEquals(listOf("x"), ids(b.snapshot().getOrThrow()))
        }

    @Test
    fun aFileFromANewerFormatIsIgnoredNotFatal() =
        runTest {
            a.push(set("devA", book("x"))).getOrThrow()
            Files.writeString(
                folder.resolve("0000000000002-devC.json"),
                """{"version":99,"deviceId":"devC","cursor":1}""",
            )
            assertEquals(listOf("x"), ids(b.snapshot().getOrThrow()))
        }

    @Test
    fun aMissingFolderIsAFailureWithAMessage() =
        runTest {
            val gone =
                FileSyncBackend(folder.resolve("nope"), "devA", { now }, Dispatchers.Unconfined)
            val failure = gone.snapshot().exceptionOrNull()
            assertNotNull(failure)
            assertTrue(failure.message.orEmpty().contains("not available"))
            assertTrue(gone.push(set("devA", book("x"))).isFailure)
            assertTrue(gone.pull(0).isFailure)
        }

    // ---- compaction ----

    private suspend fun pushMany(count: Int) {
        repeat(count) { i ->
            a.push(set("devA", book("b$i", at = now))).getOrThrow()
            now += 2 * HOUR
        }
    }

    @Test
    fun manyPushesAreCompactedAndOldFilesRemoved() =
        runTest {
            pushMany(25)
            assertTrue(FolderFiles.STATE_FILE in files())
            assertTrue(files().size < 25, "old push files were deleted")
            assertFalse(LockfilePolicy.FILE_NAME in files(), "the lock is released")
        }

    @Test
    fun aDeviceThatWasOfflineAcrossCompactionStillGetsEverything() =
        runTest {
            pushMany(25)
            val everything = (0 until 25).map { "b$it" }.sorted()
            assertEquals(everything, ids(b.snapshot().getOrThrow()).distinct().sorted())
            // It last synced long ago: its cursor is older than the state, so the state is read.
            val late = b.pull(1_000_000_000_000L).getOrThrow()
            assertEquals(everything, ids(late).distinct().sorted())
        }

    @Test
    fun compactionKeepsTheNewestVersionOfEachEntityPerDevice() =
        runTest {
            a.push(set("devA", book("x", at = 5))).getOrThrow()
            now += HOUR
            a.push(set("devA", book("x", at = 9))).getOrThrow()
            val compacted =
                Compactor.compact(
                    listOf(
                        set("devA", book("x", at = 5)),
                        set("devA", book("x", at = 9)),
                        set("devB", book("x", at = 7)),
                    ),
                    now,
                )
            assertEquals(listOf("devA", "devB"), compacted.changeSets.map { it.deviceId })
            assertEquals(
                9,
                compacted.changeSets
                    .first()
                    .books
                    .single()
                    .updatedAt,
            )
            assertEquals(
                7,
                compacted.changeSets
                    .last()
                    .books
                    .single()
                    .updatedAt,
            )
        }

    @Test
    fun aFreshLockHeldByAnotherDeviceSkipsCompactionButNotThePush() =
        runTest {
            // Created far in the future, so it stays fresh however far the test clock runs.
            Files.writeString(
                folder.resolve(LockfilePolicy.FILE_NAME),
                (now + 1_000 * HOUR).toString(),
            )
            pushMany(22)
            assertFalse(FolderFiles.STATE_FILE in files())
            assertTrue(LockfilePolicy.FILE_NAME in files(), "someone else's lock is left alone")
            assertEquals(22, ids(b.snapshot().getOrThrow()).distinct().size)
        }

    @Test
    fun aStaleLockIsBroken() =
        runTest {
            Files.writeString(folder.resolve(LockfilePolicy.FILE_NAME), (now - 120_000).toString())
            pushMany(22)
            assertTrue(FolderFiles.STATE_FILE in files())
            assertFalse(LockfilePolicy.FILE_NAME in files())
        }

    @Test
    fun anUnreadableStateIsNeverOverwrittenByCompaction() =
        runTest {
            Files.writeString(folder.resolve(FolderFiles.STATE_FILE), "garbage")
            pushMany(22)
            assertEquals("garbage", Files.readString(folder.resolve(FolderFiles.STATE_FILE)))
            assertEquals(
                22,
                ids(b.snapshot().getOrThrow()).distinct().size,
                "push files still read",
            )
        }

    @Test
    fun theStateFileIsValidWireFormat() =
        runTest {
            pushMany(22)
            val state =
                WireFormat.decodeState(
                    Files.readString(folder.resolve(FolderFiles.STATE_FILE)),
                )
            assertEquals(listOf("devA"), state.changeSets.map { it.deviceId })
        }

    @Test
    fun aLockTakenOverByAnotherDeviceIsNotRemoved() =
        runTest {
            val lock = StateLock(folder, { now }, attempts = 1, backoffMs = 0)
            val lockFile = folder.resolve(LockfilePolicy.FILE_NAME)
            lock.withLock {
                // Meanwhile another device broke this lock as stale and took it.
                Files.writeString(lockFile, "${now + 1} someone-else")
            }
            assertEquals("${now + 1} someone-else", Files.readString(lockFile))
        }

    @Test
    fun aLockStillOursIsRemoved() =
        runTest {
            StateLock(folder, { now }, attempts = 1, backoffMs = 0).withLock { }
            assertFalse(LockfilePolicy.FILE_NAME in files())
        }
}
