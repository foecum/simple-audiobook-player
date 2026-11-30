package sap.desktop.ui.player

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import sap.desktop.platform.SettingsHolder
import sap.desktop.playback.MAX_BOOST_DB
import sap.desktop.playback.MAX_SPEED
import sap.desktop.playback.MIN_SPEED
import sap.desktop.playback.Player
import sap.desktop.playback.ProgressRecorder
import kotlin.math.roundToInt

internal data class AudioUiState(
    val speed: Float = 1.0f,
    val boostDb: Float = 0f,
    val skipSilence: Boolean = false,
)

/** Playback speed, volume boost and silence skipping. */
internal class AudioViewModel(
    private val player: Player,
    private val recorder: ProgressRecorder,
    private val settings: SettingsHolder,
    private val scope: CoroutineScope,
) {
    val state: StateFlow<AudioUiState> =
        combine(
            player.state.map { it.speed }.distinctUntilChanged(),
            settings.settings,
        ) { speed, saved ->
            AudioUiState(speed, saved?.volumeBoostDb ?: 0f, saved?.skipSilence ?: false)
        }.stateIn(scope, SharingStarted.Eagerly, AudioUiState())

    init {
        scope.launch {
            // Start at the speed last chosen, unless a book (with its own speed) is already open.
            val first = settings.settings.filterNotNull().first()
            if (player.state.value.bookId == null) player.setSpeed(first.playbackSpeed)
        }
        scope.launch {
            settings.settings
                .filterNotNull()
                .map { it.volumeBoostDb }
                .distinctUntilChanged()
                .collect { player.setVolumeBoost(it) }
        }
    }

    /**
     * Sets the speed for the open book, which remembers it with its position. The speed new books
     * start at is a separate setting (Settings, Playback) and is not changed here. Speeds move in
     * steps of 0.05.
     */
    fun setSpeed(speed: Float) {
        val snapped = snapSpeed(speed)
        player.setSpeed(snapped)
        scope.launch { recorder.flush() }
    }

    /**
     * Steps from the player's own speed, not from [state], which follows it a moment later: two
     * quick taps must make two steps.
     */
    fun nudgeSpeed(delta: Float) = setSpeed(player.state.value.speed + delta)

    fun setBoost(db: Float) =
        settings.updateSynced {
            it.copy(volumeBoostDb = db.coerceIn(0f, MAX_BOOST_DB))
        }

    fun setSkipSilence(enabled: Boolean) = settings.updateSynced { it.copy(skipSilence = enabled) }
}

private const val STEPS_PER_UNIT = 20f

/** [speed] moved to the nearest step of 0.05 and kept within the supported range. */
internal fun snapSpeed(speed: Float): Float =
    ((speed * STEPS_PER_UNIT).roundToInt() / STEPS_PER_UNIT).coerceIn(MIN_SPEED, MAX_SPEED)
