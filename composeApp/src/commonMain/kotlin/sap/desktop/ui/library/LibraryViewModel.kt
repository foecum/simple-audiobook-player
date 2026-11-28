package sap.desktop.ui.library

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import sap.desktop.database.BookRepository
import sap.desktop.database.ProgressRepository
import sap.desktop.model.LibraryView
import sap.desktop.platform.FolderPicker
import sap.desktop.platform.LibraryStatus
import sap.desktop.platform.LibraryStatusSource
import sap.desktop.platform.SettingsHolder
import sap.desktop.ui.books.BookSection
import sap.desktop.ui.books.ShelfTab
import sap.desktop.ui.books.groupBooks

internal data class LibraryUiState(
    /** False until the settings have been read. */
    val loaded: Boolean = false,
    val rootPath: String? = null,
    val status: LibraryStatus = LibraryStatus.NoRoot,
    val query: String = "",
    val tab: ShelfTab = ShelfTab.ALL,
    val view: LibraryView = LibraryView.THUMBNAILS,
    /** The shelves to show for the current tab and search. */
    val sections: List<BookSection> = emptyList(),
    /** Whether the Completed shelf is open on the All tab. */
    val completedExpanded: Boolean = false,
    /** Books in the library, before any search. */
    val totalBooks: Int = 0,
)

/** The books list: shelves, search, view mode, and the state of the library folder. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class LibraryViewModel(
    books: BookRepository,
    progress: ProgressRepository,
    private val settings: SettingsHolder,
    private val picker: FolderPicker,
    statusSource: LibraryStatusSource,
    private val scope: CoroutineScope,
) {
    private data class Prefs(
        val query: String = "",
        val tab: ShelfTab = ShelfTab.ALL,
        val completedExpanded: Boolean = false,
    )

    private val prefs = MutableStateFlow(Prefs())

    /** The chosen folder; null while loading or when none is chosen yet. */
    private val root: StateFlow<String?> =
        settings.settings
            .map { it?.libraryRootPath }
            .distinctUntilChanged()
            .stateIn(scope, SharingStarted.Eagerly, null)

    private val status =
        root.flatMapLatest { path ->
            if (path == null) {
                flowOf(LibraryStatus.NoRoot)
            } else {
                statusSource.statuses(path).onStart { emit(LibraryStatus.Scanning) }
            }
        }

    private val library =
        combine(books.observeActive(), progress.observeAll()) { list, saved ->
            list to saved.associateBy { it.bookId }
        }

    val state: StateFlow<LibraryUiState> =
        combine(
            settings.settings,
            status,
            prefs,
            library,
        ) { saved, libraryStatus, ui, (list, byBook) ->
            val shelves = groupBooks(list, byBook, ui.query)
            LibraryUiState(
                loaded = saved != null,
                rootPath = saved?.libraryRootPath,
                status = libraryStatus,
                query = ui.query,
                tab = ui.tab,
                view = saved?.libraryView ?: LibraryView.THUMBNAILS,
                sections = shelves.filter { ui.tab.shelf == null || it.shelf == ui.tab.shelf },
                completedExpanded = ui.completedExpanded,
                totalBooks = list.size,
            )
        }.stateIn(scope, SharingStarted.Eagerly, LibraryUiState())

    fun setQuery(query: String) = prefs.update { it.copy(query = query) }

    fun setTab(tab: ShelfTab) = prefs.update { it.copy(tab = tab) }

    fun toggleCompleted() = prefs.update { it.copy(completedExpanded = !it.completedExpanded) }

    fun setView(view: LibraryView) = settings.updateLocal { it.copy(libraryView = view) }

    /** Asks the user for a library folder and, if they pick one, remembers it. */
    fun chooseFolder() {
        scope.launch {
            val picked = picker.pick(state.value.rootPath) ?: return@launch
            settings.updateLocal { it.copy(libraryRootPath = picked) }
        }
    }

    private fun MutableStateFlow<Prefs>.update(change: (Prefs) -> Prefs) {
        value = change(value)
    }
}
