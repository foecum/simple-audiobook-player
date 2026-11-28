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
import sap.desktop.ui.player.PlayerScreen
import sap.desktop.ui.player.PlayerViewModel

internal const val APP_TITLE: String = "Simple Audiobook Player"

@Composable
internal fun App(
    library: LibraryViewModel,
    player: PlayerViewModel,
) {
    var playerOpen by remember { mutableStateOf(false) }
    MaterialTheme {
        Surface {
            if (playerOpen) {
                val state by player.state.collectAsState()
                PlayerScreen(
                    state = state,
                    onTogglePlay = player::togglePlay,
                    onSeek = player::seekTo,
                    onSeekFinished = player::seekFinished,
                    onBack = {
                        player.close()
                        playerOpen = false
                    },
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
