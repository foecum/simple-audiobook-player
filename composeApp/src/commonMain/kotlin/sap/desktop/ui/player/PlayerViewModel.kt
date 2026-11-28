package sap.desktop.ui.player

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import sap.desktop.database.BookRepository
import sap.desktop.database.ProgressRepository
import sap.desktop.model.Book
import sap.desktop.playback.PlaybackState
import sap.desktop.playback.Player
import sap.desktop.playback.PlayerState
import sap.desktop.playback.ProgressRecorder
import sap.desktop.playback.SleepTimer
import sap.desktop.playback.SleepTimerState

internal data class PlayerUiState(
    val book: Book? = null,
    val playback: PlayerState = PlayerState(),
    val sleepTimer: SleepTimerState = SleepTimerState.Off,
) {
    val isPlaying: Boolean get() = playback.state == PlaybackState.PLAYING

    /** False while the book could not be loaded, so there is nothing to play. */
    val canPlay: Boolean get() = playback.error == null || playback.state != PlaybackState.IDLE
}

/** The player screen: the open book and what the [Player] is doing with it. */
internal class PlayerViewModel(
    private val player: Player,
    private val books: BookRepository,
    private val progress: ProgressRepository,
    private val recorder: ProgressRecorder,
    private val timer: SleepTimer,
    private val scope: CoroutineScope,
) {
    private val book = MutableStateFlow<Book?>(null)

    val state: StateFlow<PlayerUiState> =
        combine(book, player.state, timer.state) { current, playback, sleep ->
            PlayerUiState(current, playback, sleep)
        }.stateIn(scope, SharingStarted.Eagerly, PlayerUiState())

    /**
     * Opens [bookId] paused at its saved position. A finished book starts over, and is no
     * longer marked finished.
     */
    fun open(bookId: String) {
        scope.launch {
            val opened = books.get(bookId) ?: return@launch
            val startMs =
                if (opened.completed) {
                    books.setCompleted(bookId, false)
                    0
                } else {
                    progress.get(bookId)?.positionMs ?: 0
                }
            book.value = opened
            player.load(opened, startMs)
        }
    }

    fun togglePlay() {
        if (state.value.isPlaying) player.pause() else player.play()
    }

    fun seekTo(positionMs: Long) = player.seekTo(positionMs)

    /** The user let go of the seek bar: remember where they ended up. */
    fun seekFinished() {
        scope.launch { recorder.flush() }
    }

    fun startSleepTimer(minutes: Int) = timer.start(minutes * MS_PER_MINUTE)

    fun startSleepTimerAtChapterEnd() = timer.startAtChapterEnd()

    fun cancelSleepTimer() = timer.cancel()

    /** Leaves the player screen: the timer is cancelled, playback stops and the position saved. */
    fun close() {
        timer.cancel()
        player.pause()
        scope.launch { recorder.flush() }
    }
}

private const val MS_PER_MINUTE = 60_000L
