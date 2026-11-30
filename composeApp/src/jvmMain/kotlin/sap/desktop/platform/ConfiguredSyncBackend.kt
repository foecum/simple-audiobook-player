package sap.desktop.platform

import sap.desktop.model.Settings
import sap.desktop.model.SyncBackendType
import sap.desktop.sync.ChangeSet
import sap.desktop.sync.PullResult
import sap.desktop.sync.SyncBackend
import sap.desktop.syncfile.FileSyncBackend
import java.nio.file.Paths

/** The backend the settings currently ask for, looked up on every call so a change applies. */
internal class ConfiguredSyncBackend(
    private val settings: SettingsHolder,
) : SyncBackend {
    private var cached: Pair<Pair<String, String>, FileSyncBackend>? = null

    override suspend fun push(changes: ChangeSet): Result<Unit> =
        backend().mapCatching {
            it.push(changes).getOrThrow()
        }

    override suspend fun pull(since: Long): Result<PullResult> =
        backend().mapCatching {
            it.pull(since).getOrThrow()
        }

    override suspend fun snapshot(): Result<PullResult> =
        backend().mapCatching {
            it.snapshot().getOrThrow()
        }

    private fun backend(): Result<FileSyncBackend> {
        val current: Settings? = settings.settings.value
        val path = current?.syncPath
        if (current == null || current.syncBackend != SyncBackendType.FILE || path == null) {
            return Result.failure(IllegalStateException("Sync is off"))
        }
        val key = path to current.deviceId
        val existing = cached?.takeIf { it.first == key }?.second
        return Result.success(
            existing
                ?: FileSyncBackend(Paths.get(path), current.deviceId).also { cached = key to it },
        )
    }
}
