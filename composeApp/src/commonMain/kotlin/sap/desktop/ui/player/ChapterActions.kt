package sap.desktop.ui.player

import sap.desktop.model.Chapter

/** What the chapter parts of the player screen can ask for. */
internal data class ChapterActions(
    val onPrevious: () -> Unit,
    val onNext: () -> Unit,
    val onJumpTo: (Chapter) -> Unit,
    val onStopAtChapterEnd: (Boolean) -> Unit,
    val onSleepAtChapterEnd: () -> Unit,
)
