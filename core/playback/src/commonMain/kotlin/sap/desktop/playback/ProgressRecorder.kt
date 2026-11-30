package sap.desktop.playback

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** Where listening progress is stored. */
public interface ProgressSink {
    public suspend fun save(
        bookId: String,
        positionMs: Long,
        speed: Float,
    )

    public suspend fun markCompleted(bookId: String)
}

/**
 * Saves the listening position of the book in a [Player]: at most once per [interval] while
 * playing, and at once when playback pauses or finishes, and on [flush] (seeks, leaving the
 * book, quitting). A position equal to the one already stored is not written again, so merely
 * opening a book never touches the database.
 */
public class ProgressRecorder(
    private val player: Player,
    private val sink: ProgressSink,
    private val scope: CoroutineScope,
    private val interval: Duration = DEFAULT_INTERVAL,
) {
    private var collector: Job? = null
    private var ticker: Job? = null
    private var bookId: String? = null
    private var storedMs: Long = 0
    private var storedSpeed: Float = 1.0f

    /** Starts watching the player. */
    public fun start() {
        if (collector != null) return
        collector = scope.launch { player.state.collect(::onState) }
    }

    public fun stop() {
        collector?.cancel()
        ticker?.cancel()
        collector = null
        ticker = null
    }

    /** Writes the current position now, unless it is already stored. */
    public suspend fun flush() {
        save(player.state.value)
    }

    private suspend fun onState(state: PlayerState) {
        if (state.bookId != bookId) {
            stopTicker()
            bookId = state.bookId
            storedMs = state.positionMs
            storedSpeed = state.speed
        }
        when (state.state) {
            PlaybackState.PLAYING, PlaybackState.FADING -> startTicker()
            PlaybackState.COMPLETED -> {
                stopTicker()
                save(state)
                state.bookId?.let { sink.markCompleted(it) }
            }
            else -> {
                if (ticker != null) save(state)
                stopTicker()
            }
        }
    }

    private fun startTicker() {
        if (ticker != null) return
        ticker =
            scope.launch {
                while (true) {
                    delay(interval)
                    save(player.state.value)
                }
            }
    }

    private fun stopTicker() {
        ticker?.cancel()
        ticker = null
    }

    private suspend fun save(state: PlayerState) {
        val id = state.bookId ?: return
        if (id != bookId || (state.positionMs == storedMs && state.speed == storedSpeed)) return
        sink.save(id, state.positionMs, state.speed)
        storedMs = state.positionMs
        storedSpeed = state.speed
    }

    public companion object {
        public val DEFAULT_INTERVAL: Duration = 5.seconds
    }
}
