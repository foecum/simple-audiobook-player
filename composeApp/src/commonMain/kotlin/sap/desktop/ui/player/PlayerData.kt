package sap.desktop.ui.player

import androidx.compose.ui.graphics.ImageBitmap
import sap.desktop.ui.waveform.WaveformUiState

/** What a player view shows: the playback, the chapters, the art, and any message to the user. */
internal data class PlayerData(
    val state: PlayerUiState,
    val chapters: ChapterUiState,
    val art: ImageBitmap?,
    /** Something to tell the user, such as why a chosen image could not be used. */
    val notice: String? = null,
    val waveform: WaveformUiState = WaveformUiState(),
    val audio: AudioUiState = AudioUiState(),
) {
    /** How far through the book you are, 0 to 1. */
    val progress: Float
        get() =
            state.playback.durationMs?.takeIf { it > 0 }?.let {
                state.playback.positionMs.toFloat() /
                    it
            }
                ?: 0f
}
