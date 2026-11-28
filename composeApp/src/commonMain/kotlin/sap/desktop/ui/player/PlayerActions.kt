package sap.desktop.ui.player

import sap.desktop.model.Bookmark

/** What the player screen can ask for. */
internal data class PlayerActions(
    val onTogglePlay: () -> Unit,
    val onSeek: (Long) -> Unit,
    val onSeekFinished: () -> Unit,
    val onBack: () -> Unit,
    val onStartSleepTimer: (minutes: Int) -> Unit,
    val onCancelSleepTimer: () -> Unit,
    val onAddBookmark: () -> Unit,
    val onJumpToBookmark: (Bookmark) -> Unit,
    val onDeleteBookmark: (Bookmark) -> Unit,
) {
    companion object {
        /** The durations the sleep timer menu offers. */
        val SLEEP_TIMER_MINUTES: List<Int> = listOf(15, 30, 45, 60)
    }
}
