package sap.desktop.platform

import io.github.aakira.napier.Napier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import sap.desktop.model.Settings
import sap.desktop.model.SyncBackendType
import sap.desktop.sync.SyncResult

/** Runs one sync; in the app this is the [sap.desktop.sync.SyncEngine]. */
internal fun interface Syncer {
    suspend fun sync(): SyncResult
}

/** Work the service needs from the platform. */
internal class SyncHooks(
    /** Makes the clock read later than anything already stored, before the first write. */
    val seedClock: suspend () -> Unit,
    /**
     * Points the sync position at [folder]; a different folder starts again from a snapshot. Called
     * before every sync, so it must be cheap when the folder is unchanged.
     */
    val bindTo: suspend (folder: String) -> Unit,
)

/** How syncing is going, as the settings page shows it. */
internal sealed interface SyncStatus {
    data object Off : SyncStatus

    data class Syncing(
        val lastAtMs: Long?,
    ) : SyncStatus

    data class Idle(
        val lastAtMs: Long?,
    ) : SyncStatus

    data class Failed(
        val message: String,
        val lastAtMs: Long?,
    ) : SyncStatus
}

/**
 * Keeps this device in sync with the chosen folder: when the app starts or the choice changes,
 * then every few minutes, on request, and once more when the app quits. A sync that cannot reach
 * the folder is reported in [status] and tried again on the next round.
 */
internal class SyncService(
    private val syncer: Syncer,
    private val settings: SettingsHolder,
    private val picker: FolderPicker,
    private val scope: CoroutineScope,
    private val hooks: SyncHooks,
    private val intervalMs: Long = DEFAULT_INTERVAL_MS,
) {
    private val mutableStatus = MutableStateFlow<SyncStatus>(SyncStatus.Off)
    private var lastAtMs: Long? = null

    val status: StateFlow<SyncStatus> = mutableStatus.asStateFlow()

    fun start() {
        scope.launch {
            hooks.seedClock()
            settings.settings
                .filterNotNull()
                .map { it.syncBackend to it.syncPath }
                .distinctUntilChanged()
                .collectLatest { (backend, path) -> follow(backend, path) }
        }
    }

    /** Syncs now, ahead of the next round. */
    fun syncNow() {
        scope.launch { if (isOn()) runOnce() }
    }

    /** One last sync as the app closes; gives up after [timeoutMs] so quitting is never held up. */
    suspend fun syncOnQuit(timeoutMs: Long = QUIT_TIMEOUT_MS) {
        if (!isOn()) return
        if (withTimeoutOrNull(timeoutMs) { runOnce() } == null) {
            Napier.w("Quit sync did not finish in $timeoutMs ms; it will catch up next time")
        }
    }

    /** Turns syncing on (asking for a folder if none is chosen yet) or off. */
    fun setEnabled(enabled: Boolean) {
        val current = settings.settings.value
        if (enabled && current?.syncPath == null) {
            chooseFolder()
        } else {
            val type = if (enabled) SyncBackendType.FILE else SyncBackendType.NONE
            settings.updateLocal { it.copy(syncBackend = type) }
        }
    }

    fun chooseFolder() {
        scope.launch {
            val picked = picker.pick(settings.settings.value?.syncPath) ?: return@launch
            settings.updateLocal { it.copy(syncBackend = SyncBackendType.FILE, syncPath = picked) }
        }
    }

    private suspend fun follow(
        backend: SyncBackendType,
        path: String?,
    ) {
        if (backend != SyncBackendType.FILE || path == null) {
            mutableStatus.value = SyncStatus.Off
            return
        }
        hooks.bindTo(path)
        while (true) {
            runOnce()
            delay(intervalMs)
        }
    }

    private fun isOn(): Boolean = settings.settings.value?.let(::syncsToFolder) == true

    private suspend fun runOnce() {
        // Every sync, however it was started, runs against the position of the current folder.
        settings.settings.value
            ?.syncPath
            ?.let { hooks.bindTo(it) }
        mutableStatus.value = SyncStatus.Syncing(lastAtMs)
        mutableStatus.value =
            when (val result = syncer.sync()) {
                is SyncResult.Success -> {
                    lastAtMs = result.atMs
                    SyncStatus.Idle(result.atMs)
                }
                is SyncResult.Failed -> SyncStatus.Failed(result.message, lastAtMs)
            }
    }

    private fun syncsToFolder(settings: Settings) =
        settings.syncBackend == SyncBackendType.FILE && settings.syncPath != null

    private companion object {
        const val DEFAULT_INTERVAL_MS = 5L * 60 * 1000
        const val QUIT_TIMEOUT_MS = 3_000L
    }
}
