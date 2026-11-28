package sap.desktop.ui.player

import androidx.compose.ui.graphics.ImageBitmap

/** What a player view shows: the playback, the chapters, the art, and any message to the user. */
internal data class PlayerData(
    val state: PlayerUiState,
    val chapters: ChapterUiState,
    val art: ImageBitmap?,
    /** Something to tell the user, such as why a chosen image could not be used. */
    val notice: String? = null,
)
