package sap.desktop.ui.main

import sap.desktop.ui.books.LibraryActions
import sap.desktop.ui.player.ChapterActions
import sap.desktop.ui.player.PlayerActions

internal fun libraryActions(
    app: AppViewModels,
    onOpenSettings: () -> Unit,
    onOpened: () -> Unit,
): LibraryActions =
    LibraryActions(
        onQuery = app.library::setQuery,
        onTab = app.library::setTab,
        onToggleCompleted = app.library::toggleCompleted,
        onView = app.library::setView,
        onChooseFolder = app.library::chooseFolder,
        onOpenSettings = onOpenSettings,
        onOpen = { book ->
            app.player.open(book.id)
            onOpened()
        },
    )

internal fun playerActions(
    app: AppViewModels,
    openImmersive: () -> Unit,
): PlayerActions {
    val player = app.player
    val bookId = {
        player.state.value.book
            ?.id
    }
    return PlayerActions(
        onTogglePlay = player::togglePlay,
        onSeek = player::seekTo,
        onSeekFinished = player::seekFinished,
        onSkip = player::skip,
        onStartSleepTimer = player::startSleepTimer,
        onCancelSleepTimer = player::cancelSleepTimer,
        onAddBookmark = app.bookmarks::add,
        onJumpToBookmark = app.bookmarks::jumpTo,
        onDeleteBookmark = app.bookmarks::delete,
        onOpenImmersive = openImmersive,
        onChooseArt = { bookId()?.let(app.artChooser::choose) },
        onClearArt = { bookId()?.let(app.artChooser::clear) },
        onDismissNotice = app.artChooser::dismissNotice,
        onSpeed = app.audio::setSpeed,
        onNudgeSpeed = app.audio::nudgeSpeed,
        onBoost = app.audio::setBoost,
        onSkipSilence = app.audio::setSkipSilence,
    )
}

internal fun chapterActions(app: AppViewModels): ChapterActions =
    ChapterActions(
        onPrevious = app.chapters::previous,
        onNext = app.chapters::next,
        onJumpTo = app.chapters::jumpTo,
        onStopAtChapterEnd = app.chapters::setStopAtChapterEnd,
        onSleepAtChapterEnd = app.player::startSleepTimerAtChapterEnd,
    )
