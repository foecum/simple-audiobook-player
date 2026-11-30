package sap.desktop.ui.books

import sap.desktop.ui.library.LibraryUiState

/** What the books pane shows: the library, the book that is open, and whether to add a header. */
internal data class BooksPaneData(
    val library: LibraryUiState,
    val currentBookId: String?,
    /** A "Library" title with the settings button, for layouts that have no bottom strip. */
    val showHeader: Boolean = false,
)
