package sap.desktop.platform

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import sap.desktop.database.Clock
import sap.desktop.model.Settings
import sap.desktop.playback.AutoRewind
import sap.desktop.sync.SyncMerge
import sap.desktop.sync.SyncSettings

/**
 * The one owner of the user's [Settings] while the app runs. Everything reads them from here
 * (without suspending) and changes them through [updateSynced] or [updateLocal], which save to
 * disk. Until the file has loaded, [settings] is null and the defaults apply.
 */
internal class SettingsHolder(
    private val config: ConfigStore,
    private val scope: CoroutineScope,
    private val clock: Clock = Clock.System,
) {
    private val current = MutableStateFlow<Settings?>(null)
    private val saving = Mutex()

    val settings: StateFlow<Settings?> = current.asStateFlow()

    /** Whether playback pauses at the end of each chapter. */
    val stopAtChapterEndFlow: StateFlow<Boolean> =
        current.map { it?.stopAtChapterEnd ?: false }.stateIn(scope, SharingStarted.Eagerly, false)

    init {
        scope.launch { current.value = config.load() }
    }

    fun autoRewind(): AutoRewind =
        current.value?.let { AutoRewind(it.autoRewindThresholdMs, it.autoRewindMs) }
            ?: AutoRewind.DEFAULT

    fun stopAtChapterEnd(): Boolean = stopAtChapterEndFlow.value

    fun skipSilence(): Boolean = current.value?.skipSilence ?: false

    fun setStopAtChapterEnd(enabled: Boolean) = updateSynced { it.copy(stopAtChapterEnd = enabled) }

    /** Takes the synced settings of another device; this device's own settings stay. */
    suspend fun applyRemote(remote: Settings) {
        val base = current.filterNotNull().first()
        val next = SyncMerge.withSyncedFields(base, remote)
        current.value = next
        saving.withLock { config.save(next) }
    }

    /** Changes a setting that syncs to other devices, so `updatedAt` is bumped. */
    fun updateSynced(change: (Settings) -> Settings) = update(synced = true, change)

    /** Changes a device-local setting; `updatedAt` stays, so nothing is pushed for it. */
    fun updateLocal(change: (Settings) -> Settings) = update(synced = false, change)

    private fun update(
        synced: Boolean,
        change: (Settings) -> Settings,
    ) {
        scope.launch {
            val base = current.filterNotNull().first()
            val changed = change(base)
            val next = if (synced) changed.copy(updatedAt = clock.nowMs()) else changed
            current.value = next
            saving.withLock { config.save(next) }
        }
    }
}

/** The engine's view of [SettingsHolder]. [onSeen] gets the `updatedAt` of remote settings. */
internal class HolderSyncSettings(
    private val holder: SettingsHolder,
    private val onSeen: (Long) -> Unit,
) : SyncSettings {
    override suspend fun current(): Settings = holder.settings.filterNotNull().first()

    override suspend fun applyRemote(remote: Settings) {
        holder.applyRemote(remote)
        onSeen(remote.updatedAt)
    }
}
