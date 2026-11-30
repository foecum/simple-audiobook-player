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
    val onSpeed: (Float) -> Unit,
    val onNudgeSpeed: (Float) -> Unit,
    val onBoost: (Float) -> Unit,
    val onSkipSilence: (Boolean) -> Unit,
) {
    companion object {
        /** The durations the sleep timer menu offers. */
        val SLEEP_TIMER_MINUTES: List<Int> = listOf(15, 30, 45, 60)

        /** The speeds the speed menu offers. */
        val SPEED_PRESETS: List<Float> = listOf(0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f, 3.0f)

        /** Size of the fine speed adjustment. */
        const val SPEED_STEP: Float = 0.05f

        /** The volume boosts the audio menu offers, in decibels. */
        val BOOST_STEPS_DB: List<Int> = listOf(0, 1, 2, 3, 4, 5, 6)

        /** How far the skip buttons jump. */
        const val SKIP_MS: Long = 30_000
    }
}
