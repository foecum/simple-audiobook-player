package sap.desktop.ui.player

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import sap.desktop.database.BookmarkRepository
import sap.desktop.database.Clock
import sap.desktop.model.Bookmark
import sap.desktop.playback.Player
import sap.desktop.playback.ProgressRecorder
import kotlin.uuid.Uuid

/** The bookmarks of the book that is open in the [Player]. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class BookmarkViewModel(
    private val bookmarks: BookmarkRepository,
    private val player: Player,
    private val recorder: ProgressRecorder,
    private val scope: CoroutineScope,
    private val clock: Clock = Clock.System,
) {
    val state: StateFlow<List<Bookmark>> =
        player.state
            .map { it.bookId }
            .distinctUntilChanged()
            .flatMapLatest { id ->
                if (id ==
                    null
                ) {
                    flowOf(emptyList())
                } else {
                    bookmarks.observeForBook(id)
                }
            }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** Bookmarks the position playback is at right now, whatever happens next. */
    fun add() {
        val current = player.state.value
        val bookId = current.bookId ?: return
        val position = current.positionMs
        val now = clock.nowMs()
        scope.launch {
            bookmarks.save(
                Bookmark(
                    id = Uuid.random().toString(),
                    bookId = bookId,
                    positionMs = position,
                    label = null,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
        }
    }

    fun jumpTo(bookmark: Bookmark) {
        player.seekTo(bookmark.positionMs)
        scope.launch { recorder.flush() }
    }

    fun delete(bookmark: Bookmark) {
        scope.launch { bookmarks.softDelete(bookmark.id) }
    }
}
