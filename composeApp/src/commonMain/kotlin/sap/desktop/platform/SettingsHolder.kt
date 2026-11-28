package sap.desktop.platform

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import sap.desktop.model.Settings
import sap.desktop.playback.AutoRewind
import kotlin.concurrent.Volatile

/**
 * The settings as loaded at startup, readable without suspending. Until they have loaded the
 * defaults apply. There is no way to change them yet (the settings screen comes later).
 */
internal class SettingsHolder(
    config: ConfigStore,
    scope: CoroutineScope,
) {
    @Volatile
    private var loaded: Settings? = null

    init {
        scope.launch { loaded = config.load() }
    }

    fun autoRewind(): AutoRewind =
        loaded?.let { AutoRewind(it.autoRewindThresholdMs, it.autoRewindMs) } ?: AutoRewind.DEFAULT
}
