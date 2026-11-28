package sap.desktop.platform

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import sap.desktop.database.Clock
import sap.desktop.model.Settings
import sap.desktop.playback.AutoRewind
import kotlin.concurrent.Volatile

/**
 * The settings the player reads while playing, available without suspending. Until the file has
 * loaded the defaults apply. Only "stop at end of chapter" can be changed so far; the settings
 * screen comes later.
 */
internal class SettingsHolder(
    private val config: ConfigStore,
    private val scope: CoroutineScope,
    private val clock: Clock = Clock.System,
) {
    @Volatile
    private var loaded: Settings? = null

    private val stopFlow = MutableStateFlow(false)

    /** Whether playback pauses at the end of each chapter. */
    val stopAtChapterEndFlow: StateFlow<Boolean> = stopFlow.asStateFlow()

    init {
        scope.launch {
            val settings = config.load()
            loaded = settings
            stopFlow.value = settings.stopAtChapterEnd
        }
    }

    fun autoRewind(): AutoRewind =
        loaded?.let { AutoRewind(it.autoRewindThresholdMs, it.autoRewindMs) } ?: AutoRewind.DEFAULT

    fun stopAtChapterEnd(): Boolean = stopFlow.value

    fun setStopAtChapterEnd(enabled: Boolean) {
        stopFlow.value = enabled
        scope.launch {
            val saved = config.load().copy(stopAtChapterEnd = enabled, updatedAt = clock.nowMs())
            config.save(saved)
            loaded = saved
        }
    }
}
