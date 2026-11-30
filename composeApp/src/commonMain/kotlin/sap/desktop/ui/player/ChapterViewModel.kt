package sap.desktop.ui.player

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import sap.desktop.model.Chapter
import sap.desktop.platform.SettingsHolder
import sap.desktop.playback.ChapterNavigation
import sap.desktop.playback.Player
import sap.desktop.playback.ProgressRecorder

internal data class ChapterUiState(
    val chapters: List<Chapter> = emptyList(),
    /** Index into [chapters] of the chapter being played, or -1. */
    val currentIndex: Int = -1,
    val stopAtChapterEnd: Boolean = false,
    /** How far through the current chapter you are, 0 to 1. */
    val currentProgress: Float = 0f,
) {
    /** Chapter controls only make sense when there is more than one chapter. */
    val hasChapters: Boolean get() = chapters.size > 1
}

/** Chapter list, navigation and the "stop at end of chapter" switch. */
internal class ChapterViewModel(
    private val player: Player,
    private val recorder: ProgressRecorder,
    private val settings: SettingsHolder,
    private val scope: CoroutineScope,
) {
    val state: StateFlow<ChapterUiState> =
        combine(
            player.chapters,
            player.state,
            settings.stopAtChapterEndFlow,
        ) { chapters, playback, stop ->
            val index = ChapterNavigation.indexAt(chapters, playback.positionMs)
            ChapterUiState(
                chapters,
                index,
                stop,
                progressInChapter(chapters, index, playback.positionMs, playback.durationMs),
            )
        }.stateIn(scope, SharingStarted.Eagerly, ChapterUiState())

    fun next() {
        ChapterNavigation.next(player.chapters.value, player.state.value.positionMs)?.let(::jumpTo)
    }

    fun previous() {
        ChapterNavigation
            .previous(
                player.chapters.value,
                player.state.value.positionMs,
            )?.let(::jumpTo)
    }

    fun jumpTo(chapter: Chapter) {
        player.seekTo(chapter.startMs)
        scope.launch { recorder.flush() }
    }

    fun setStopAtChapterEnd(enabled: Boolean) = settings.setStopAtChapterEnd(enabled)
}

/** The fraction of chapter [index] that has been played at [positionMs]. */
private fun progressInChapter(
    chapters: List<Chapter>,
    index: Int,
    positionMs: Long,
    durationMs: Long?,
): Float {
    val start = chapters.getOrNull(index)?.startMs ?: return 0f
    val end = ChapterNavigation.endOf(chapters, durationMs ?: positionMs, positionMs)
    return if (end >
        start
    ) {
        ((positionMs - start).toFloat() / (end - start)).coerceIn(0f, 1f)
    } else {
        0f
    }
}
