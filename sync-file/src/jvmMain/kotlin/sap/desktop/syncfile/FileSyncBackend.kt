package sap.desktop.syncfile

import io.github.aakira.napier.Napier
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import sap.desktop.sync.ChangeSet
import sap.desktop.sync.CompactedState
import sap.desktop.sync.MalformedSyncDataException
import sap.desktop.sync.PullResult
import sap.desktop.sync.SyncBackend
import sap.desktop.sync.UnsupportedSyncFormatException
import sap.desktop.sync.WireFormat
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.name

/**
 * Syncs through a folder that any file-sync tool can carry (SYNC.md): one JSON file per push,
 * named `<time>-<deviceId>.json`, plus a compacted `state.json`. Pushes only ever create files,
 * so two devices writing at once cannot damage each other.
 */
public class FileSyncBackend(
    private val folder: Path,
    private val deviceId: String,
    private val nowMs: () -> Long = System::currentTimeMillis,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val lock: Lock = Lock(),
) : SyncBackend {
    /** How hard to try for the compaction lock. */
    public class Lock(
        public val attempts: Int = 4,
        public val backoffMs: Long = 250,
    )

    private val stateLock = StateLock(folder, nowMs, lock.attempts, lock.backoffMs)
    private val statePath: Path get() = folder.resolve(FolderFiles.STATE_FILE)

    override suspend fun push(changes: ChangeSet): Result<Unit> =
        attempt {
            requireFolder()
            var time = nowMs()
            while (Files.exists(folder.resolve(FolderFiles.pushName(time, deviceId)))) time++
            FolderFiles.writeAtomically(
                folder.resolve(FolderFiles.pushName(time, deviceId)),
                WireFormat.encode(changes),
            )
            compactIfDue()
        }

    override suspend fun pull(since: Long): Result<PullResult> = attempt { read(since) }

    override suspend fun snapshot(): Result<PullResult> = attempt { read(null) }

    /** Everything newer than [since] (with an overlap for clock skew), or everything if null. */
    private fun read(since: Long?): PullResult {
        requireFolder()
        val state = readState()
        val files = FolderFiles.pushFiles(folder).filter { it.deviceId != deviceId }
        val wanted = files.filter { since == null || it.timeMs >= since - OVERLAP_MS }
        val stateSets =
            state
                ?.takeIf { since == null || it.writtenAt > since }
                ?.changeSets
                .orEmpty()
        val sets = stateSets + wanted.mapNotNull { readSet(it) }
        val newest = listOfNotNull(since, state?.writtenAt, files.maxOfOrNull { it.timeMs })
        return PullResult(sets, newest.maxOrNull() ?: 0L)
    }

    private fun readSet(file: PushFile): ChangeSet? {
        val text = FolderFiles.read(file.path) ?: return null
        return try {
            WireFormat.decode(text)
        } catch (e: MalformedSyncDataException) {
            Napier.w("Ignoring damaged sync file ${file.path.name}: ${e.message}", e)
            null
        } catch (e: UnsupportedSyncFormatException) {
            Napier.w("Ignoring ${file.path.name}: ${e.message}", e)
            null
        }
    }

    /** The compacted state, or null if there is none or it cannot be used. */
    private fun readState(): CompactedState? {
        if (!Files.exists(statePath)) return null
        val text = FolderFiles.read(statePath) ?: return null
        return try {
            WireFormat.decodeState(text)
        } catch (e: MalformedSyncDataException) {
            Napier.w("Ignoring a damaged ${FolderFiles.STATE_FILE}: ${e.message}", e)
            null
        } catch (e: UnsupportedSyncFormatException) {
            Napier.w("Ignoring ${FolderFiles.STATE_FILE}: ${e.message}", e)
            null
        }
    }

    private suspend fun compactIfDue() {
        val files = FolderFiles.pushFiles(folder)
        val writtenAt = readState()?.writtenAt
        val staleState = writtenAt != null && nowMs() - writtenAt > OVERLAP_MS
        val due = files.size >= COMPACT_AFTER_FILES || (staleState && files.isNotEmpty())
        if (!due) return
        val done =
            try {
                stateLock.withLock { compact() }
            } catch (e: IOException) {
                // The push itself succeeded; compaction is only housekeeping.
                Napier.w("Compaction failed, will retry later: ${e.message}", e)
                null
            }
        if (done == null) Napier.i("Compaction skipped this time")
    }

    private fun compact() {
        val existing = Files.exists(statePath)
        val state = readState()
        if (existing && state == null) {
            Napier.w("Not compacting over an unreadable ${FolderFiles.STATE_FILE}")
            return
        }
        val files = FolderFiles.pushFiles(folder)
        val sets = state?.changeSets.orEmpty() + files.mapNotNull { readSet(it) }
        val now = nowMs()
        FolderFiles.writeAtomically(statePath, WireFormat.encodeState(Compactor.compact(sets, now)))
        files.filter { it.timeMs < now - OVERLAP_MS }.forEach { Files.deleteIfExists(it.path) }
    }

    private fun requireFolder() {
        if (!Files.isDirectory(
                folder,
            )
        ) {
            throw IOException("The sync folder is not available: $folder")
        }
    }

    private suspend fun <T> attempt(block: suspend () -> T): Result<T> =
        withContext(io) {
            try {
                Result.success(block())
            } catch (e: IOException) {
                Napier.w("Sync folder problem: ${e.message}", e)
                Result.failure(e)
            }
        }

    private companion object {
        const val OVERLAP_MS = 24L * 60 * 60 * 1000
        const val COMPACT_AFTER_FILES = 20
    }
}
