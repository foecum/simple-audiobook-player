package sap.desktop.ui.waveform

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import sap.desktop.model.Book
import sap.desktop.playback.Waveform
import sap.desktop.playback.WaveformService

internal data class WaveformUiState(
    /** The loudness of the open book, or null while it is being worked out (or cannot be). */
    val waveform: Waveform? = null,
    /** True while the book's audio is being analysed. */
    val analysing: Boolean = false,
)

/** The waveform of whichever book is open. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class WaveformViewModel(
    openBook: Flow<Book?>,
    private val service: WaveformService,
    scope: CoroutineScope,
) {
    val state: StateFlow<WaveformUiState> =
        openBook
            .distinctUntilChangedBy { it?.id }
            .transformLatest { book ->
                if (book == null) {
                    emit(WaveformUiState())
                } else {
                    emit(WaveformUiState(analysing = true))
                    emit(WaveformUiState(waveform = service.waveformFor(book)))
                }
            }.stateIn(scope, SharingStarted.Eagerly, WaveformUiState())
}
