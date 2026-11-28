package sap.desktop.ui.library

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import sap.desktop.database.BookRepository
import sap.desktop.model.Book
import sap.desktop.platform.ConfigStore
import sap.desktop.platform.FolderPicker
import sap.desktop.platform.LibraryStatus
import sap.desktop.platform.LibraryStatusSource

internal data class LibraryUiState(
    /** False until the settings have been read. */
    val loaded: Boolean = false,
    val rootPath: String? = null,
    val books: List<Book> = emptyList(),
    val status: LibraryStatus = LibraryStatus.NoRoot,
)

/** The library list: the books in the database, and the state of the library folder. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class LibraryViewModel(
    books: BookRepository,
    private val config: ConfigStore,
    private val picker: FolderPicker,
    statusSource: LibraryStatusSource,
    private val scope: CoroutineScope,
) {
    private val root = MutableStateFlow<RootState>(RootState.Loading)

    private val status =
        root.flatMapLatest { current ->
            when (current) {
                RootState.Loading -> flowOf(LibraryStatus.NoRoot)
                is RootState.Chosen ->
                    statusSource
                        .statuses(current.path)
                        .onStart { emit(LibraryStatus.Scanning) }
                RootState.None -> flowOf(LibraryStatus.NoRoot)
            }
        }

    val state: StateFlow<LibraryUiState> =
        combine(root, books.observeActive(), status) { rootState, list, libraryStatus ->
            LibraryUiState(
                loaded = rootState != RootState.Loading,
                rootPath = (rootState as? RootState.Chosen)?.path,
                books = list.sortedBy { it.title.lowercase() },
                status = libraryStatus,
            )
        }.stateIn(scope, SharingStarted.Eagerly, LibraryUiState())

    init {
        scope.launch {
            val path = config.load().libraryRootPath
            root.value = if (path == null) RootState.None else RootState.Chosen(path)
        }
    }

    /** Asks the user for a library folder and, if they pick one, remembers it. */
    fun chooseFolder() {
        scope.launch {
            val picked = picker.pick(state.value.rootPath) ?: return@launch
            config.save(config.load().copy(libraryRootPath = picked))
            root.value = RootState.Chosen(picked)
        }
    }

    private sealed interface RootState {
        data object Loading : RootState

        data object None : RootState

        data class Chosen(
            val path: String,
        ) : RootState
    }
}
