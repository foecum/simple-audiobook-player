package sap.desktop.ui.books

import sap.desktop.model.Book
import sap.desktop.model.LibraryView

/** What the books pane can ask for. */
internal data class LibraryActions(
    val onQuery: (String) -> Unit,
    val onTab: (ShelfTab) -> Unit,
    val onToggleCompleted: () -> Unit,
    val onView: (LibraryView) -> Unit,
    val onChooseFolder: () -> Unit,
    val onOpen: (Book) -> Unit,
    val onOpenSettings: () -> Unit,
)
