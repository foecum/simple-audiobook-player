package sap.desktop.ui.player

import sap.desktop.model.Bookmark

/** What the player can be asked to do. */
internal data class PlayerActions(
    val onTogglePlay: () -> Unit,
    val onSeek: (Long) -> Unit,
    val onSeekFinished: () -> Unit,
    val onSkip: (Long) -> Unit,
    val onStartSleepTimer: (minutes: Int) -> Unit,
    val onCancelSleepTimer: () -> Unit,
    val onAddBookmark: () -> Unit,
    val onJumpToBookmark: (Bookmark) -> Unit,
    val onDeleteBookmark: (Bookmark) -> Unit,
    val onOpenImmersive: () -> Unit,
    val onChooseArt: () -> Unit,
    val onClearArt: () -> Unit,
    val onDismissNotice: () -> Unit,
) {
    companion object {
        /** The durations the sleep timer menu offers. */
        val SLEEP_TIMER_MINUTES: List<Int> = listOf(15, 30, 45, 60)

        /** How far the skip buttons jump. */
        const val SKIP_MS: Long = 30_000
    }
}
