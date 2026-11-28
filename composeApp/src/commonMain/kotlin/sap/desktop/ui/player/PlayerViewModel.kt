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

internal data class PlayerUiState(
    val book: Book? = null,
    val playback: PlayerState = PlayerState(),
) {
    val isPlaying: Boolean get() = playback.state == PlaybackState.PLAYING
}

/** The player screen: the open book and what the [Player] is doing with it. */
internal class PlayerViewModel(
    private val player: Player,
    private val books: BookRepository,
    private val progress: ProgressRepository,
    private val scope: CoroutineScope,
) {
    private val book = MutableStateFlow<Book?>(null)

    val state: StateFlow<PlayerUiState> =
        combine(book, player.state) { current, playback -> PlayerUiState(current, playback) }
            .stateIn(scope, SharingStarted.Eagerly, PlayerUiState())

    /** Opens [bookId] paused at its saved position. */
    fun open(bookId: String) {
        scope.launch {
            val opened = books.get(bookId) ?: return@launch
            val startMs = progress.get(bookId)?.positionMs ?: 0
            book.value = opened
            player.load(opened, startMs)
        }
    }

    fun togglePlay() {
        if (state.value.isPlaying) player.pause() else player.play()
    }

    fun seekTo(positionMs: Long) = player.seekTo(positionMs)

    /** Leaves the player screen: playback stops. */
    fun close() {
        player.pause()
    }
}
