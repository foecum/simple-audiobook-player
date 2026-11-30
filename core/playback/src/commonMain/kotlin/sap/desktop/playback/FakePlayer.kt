package sap.desktop.playback

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import sap.desktop.model.Book
import sap.desktop.model.Chapter

/**
 * A [Player] that makes no sound: it advances a position in real time while "playing". It
 * stands in for the VLC backend until that exists, and drives tests of everything above the
 * player.
 */
@Suppress("TooManyFunctions") // Implements the whole Player interface.
public class FakePlayer(
    private val scope: CoroutineScope,
    private val tickMs: Long = DEFAULT_TICK_MS,
    private val chaptersOf: (Book) -> List<Chapter> = { emptyList() },
) : Player {
    private val mutableState = MutableStateFlow(PlayerState())
    override val state: StateFlow<PlayerState> = mutableState.asStateFlow()

    private val mutableChapters = MutableStateFlow<List<Chapter>>(emptyList())
    override val chapters: StateFlow<List<Chapter>> = mutableChapters.asStateFlow()

    private var ticker: Job? = null
    private var fade: Job? = null

    override suspend fun load(
        book: Book,
        startMs: Long,
    ) {
        stopTicker()
        mutableChapters.value = chaptersOf(book)
        mutableState.value =
            PlayerState(
                state = PlaybackState.IDLE,
                speed = mutableState.value.speed,
                bookId = book.id,
                positionMs = clamp(startMs, book.durationMs),
                durationMs = book.durationMs,
            )
    }

    override fun play() {
        val current = mutableState.value
        if (current.bookId == null || !current.state.canTransitionTo(PlaybackState.PLAYING)) return
        if (current.state == PlaybackState.FADING) {
            stopFade()
            mutableState.update { it.copy(state = PlaybackState.PLAYING) }
            return
        }
        val restart = current.state == PlaybackState.COMPLETED
        mutableState.update {
            it.copy(state = PlaybackState.PLAYING, positionMs = if (restart) 0 else it.positionMs)
        }
        startTicker()
    }

    override fun pause() {
        if (!mutableState.value.state.canTransitionTo(PlaybackState.PAUSED)) return
        stopTicker()
        mutableState.update { it.copy(state = PlaybackState.PAUSED) }
    }

    override fun fadeOutAndPause(durationMs: Long) {
        if (mutableState.value.state != PlaybackState.PLAYING) return
        mutableState.update { it.copy(state = PlaybackState.FADING) }
        fade =
            scope.launch {
                delay(durationMs)
                fade = null
                stopTicker()
                mutableState.update { it.copy(state = PlaybackState.PAUSED) }
            }
    }

    override fun setSpeed(speed: Float) {
        mutableState.update { it.copy(speed = speed.coerceIn(MIN_SPEED, MAX_SPEED)) }
    }

    /** The boost last asked for; the fake makes no sound, so this is only for tests to read. */
    public var volumeBoostDb: Float = 0f
        private set

    override fun setVolumeBoost(db: Float) {
        volumeBoostDb = db.coerceIn(0f, MAX_BOOST_DB)
    }

    override fun seekTo(positionMs: Long) {
        mutableState.update { current ->
            if (current.bookId == null) {
                current
            } else {
                current.copy(positionMs = clamp(positionMs, current.durationMs))
            }
        }
    }

    override fun renameBook(
        from: String,
        to: String,
    ) {
        mutableState.update { if (it.bookId == from) it.copy(bookId = to) else it }
    }

    override fun close() {
        stopTicker()
    }

    private fun startTicker() {
        stopTicker()
        ticker =
            scope.launch {
                while (true) {
                    delay(tickMs)
                    if (!advance()) break
                }
            }
    }

    /** Moves the position forward one tick. Returns false once the book has ended. */
    private fun advance(): Boolean {
        var running = true
        mutableState.update { current ->
            val next = current.positionMs + (tickMs * current.speed).toLong()
            val end = current.durationMs
            if (end != null && next >= end) {
                running = false
                current.copy(state = PlaybackState.COMPLETED, positionMs = end)
            } else {
                current.copy(positionMs = next)
            }
        }
        if (!running) stopFade()
        return running
    }

    private fun stopTicker() {
        ticker?.cancel()
        ticker = null
        stopFade()
    }

    private fun stopFade() {
        fade?.cancel()
        fade = null
    }

    public companion object {
        public const val DEFAULT_TICK_MS: Long = 250
    }
}

private fun clamp(
    positionMs: Long,
    durationMs: Long?,
): Long = positionMs.coerceIn(0, durationMs ?: Long.MAX_VALUE)
