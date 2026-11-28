package sap.desktop

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import sap.desktop.ui.library.LibraryScreen
import sap.desktop.ui.library.LibraryViewModel
import sap.desktop.ui.player.BookmarkViewModel
import sap.desktop.ui.player.ChapterActions
import sap.desktop.ui.player.ChapterViewModel
import sap.desktop.ui.player.PlayerActions
import sap.desktop.ui.player.PlayerScreen
import sap.desktop.ui.player.PlayerViewModel

internal const val APP_TITLE: String = "Simple Audiobook Player"

@Composable
internal fun App(
    library: LibraryViewModel,
    player: PlayerViewModel,
    bookmarks: BookmarkViewModel,
    chapters: ChapterViewModel,
) {
    var playerOpen by remember { mutableStateOf(false) }
    MaterialTheme {
        Surface {
            if (playerOpen) {
                val state by player.state.collectAsState()
                val bookmarkList by bookmarks.state.collectAsState()
                val chapterState by chapters.state.collectAsState()
                PlayerScreen(
                    state = state,
                    chapters = chapterState,
                    bookmarks = bookmarkList,
                    actions =
                        PlayerActions(
                            onTogglePlay = player::togglePlay,
                            onSeek = player::seekTo,
                            onSeekFinished = player::seekFinished,
                            onBack = {
                                player.close()
                                playerOpen = false
                            },
                            onStartSleepTimer = player::startSleepTimer,
                            onCancelSleepTimer = player::cancelSleepTimer,
                            onAddBookmark = bookmarks::add,
                            onJumpToBookmark = bookmarks::jumpTo,
                            onDeleteBookmark = bookmarks::delete,
                        ),
                    chapterActions =
                        ChapterActions(
                            onPrevious = chapters::previous,
                            onNext = chapters::next,
                            onJumpTo = chapters::jumpTo,
                            onStopAtChapterEnd = chapters::setStopAtChapterEnd,
                            onSleepAtChapterEnd = player::startSleepTimerAtChapterEnd,
                        ),
                )
            } else {
                val state by library.state.collectAsState()
                LibraryScreen(
                    state = state,
                    onChooseFolder = library::chooseFolder,
                    onOpenBook = {
                        player.open(it.id)
                        playerOpen = true
                    },
                )
            }
        }
    }
}
