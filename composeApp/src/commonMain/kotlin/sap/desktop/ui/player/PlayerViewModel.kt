package sap.desktop.ui.player

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import sap.desktop.database.BookRepository
import sap.desktop.database.ProgressRepository
import sap.desktop.model.Book
import sap.desktop.platform.SettingsHolder
import sap.desktop.playback.PlaybackState
import sap.desktop.playback.Player
import sap.desktop.playback.PlayerState
import sap.desktop.playback.ProgressRecorder
import sap.desktop.playback.SleepTimer
import sap.desktop.playback.SleepTimerState
import sap.desktop.ui.books.lastListened

internal data class PlayerUiState(
    val book: Book? = null,
    val playback: PlayerState = PlayerState(),
    val sleepTimer: SleepTimerState = SleepTimerState.Off,
) {
    /** True while audio is playing, including while it fades out. */
    val isPlaying: Boolean
        get() = playback.state == PlaybackState.PLAYING || playback.state == PlaybackState.FADING

    /** False while the book could not be loaded, so there is nothing to play. */
    val canPlay: Boolean get() = playback.error == null || playback.state != PlaybackState.IDLE
}

/** The open book and what the [Player] is doing with it. */
@Suppress("LongParameterList") // Collaborators of one view model; each has one job.
internal class PlayerViewModel(
    private val player: Player,
    private val books: BookRepository,
    private val progress: ProgressRepository,
    private val recorder: ProgressRecorder,
    private val timer: SleepTimer,
    private val settings: SettingsHolder,
    private val scope: CoroutineScope,
) {
    private val book = MutableStateFlow<Book?>(null)

    val state: StateFlow<PlayerUiState> =
        combine(book, player.state, timer.state) { current, playback, sleep ->
            PlayerUiState(current, playback, sleep)
        }.stateIn(scope, SharingStarted.Eagerly, PlayerUiState())

    /**
     * Opens [bookId] paused at its saved position, after saving where the previous book was
     * left. A finished book starts over, and is no longer marked finished. Opening the book that
     * is already open does nothing.
     */
    fun open(bookId: String) {
        if (bookId == player.state.value.bookId) return
        scope.launch {
            val opened = books.get(bookId) ?: return@launch
            timer.cancel()
            player.pause()
            recorder.flush()
            val startMs =
                if (opened.completed) {
                    books.setCompleted(bookId, false)
                    progress.save(bookId, 0, 1.0f)
                    0
                } else {
                    progress.get(bookId)?.positionMs ?: 0
                }
            // The book's own speed, else the speed last chosen. Set before loading so that merely
            // opening a book never looks like a change worth saving.
            val speed =
                progress.get(bookId)?.speed?.takeIf { it > 0f }
                    ?: settings.settings.value?.playbackSpeed
            speed?.let(player::setSpeed)
            book.value = opened
            player.load(opened, startMs)
        }
    }

    /**
     * Sync merged the book [oldId] into [newId] (the same folder had a different id on another
     * device). If it is the open book, the player and this view model follow the new id, so
     * listening and saving go on without a pause.
     */
    suspend fun onBookRekeyed(
        oldId: String,
        newId: String,
    ) {
        if (book.value?.id != oldId && player.state.value.bookId != oldId) return
        books.get(newId)?.let { book.value = it }
        player.renameBook(oldId, newId)
    }

    /** Opens the book listened to most recently, unless something is already open. */
    fun restoreLastListened() {
        scope.launch {
            val last = lastListened(books.observeActive().first(), progress.observeAll().first())
            if (last != null && player.state.value.bookId == null) open(last.id)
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

    /** Jumps [deltaMs] forward (or back, if negative) and remembers where that lands. */
    fun skip(deltaMs: Long) {
        player.seekTo(state.value.playback.positionMs + deltaMs)
        seekFinished()
    }
}

private const val MS_PER_MINUTE = 60_000L
