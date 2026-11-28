package sap.desktop.ui

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import sap.desktop.FakeConfigStore
import sap.desktop.FakeFolderPicker
import sap.desktop.FakeStatusSource
import sap.desktop.database.AppDatabase
import sap.desktop.database.Clock
import sap.desktop.database.DatabaseFactory
import sap.desktop.platform.LibraryStatus
import sap.desktop.testBook
import sap.desktop.ui.library.LibraryUiState
import sap.desktop.ui.library.LibraryViewModel
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModelTest {
    private val db: AppDatabase = DatabaseFactory.inMemory(Clock.System, Dispatchers.Unconfined)
    private val config = FakeConfigStore()
    private val picker = FakeFolderPicker()
    private val source = FakeStatusSource()

    @AfterTest
    fun close() = db.close()

    private fun kotlinx.coroutines.test.TestScope.viewModel() =
        LibraryViewModel(db.books, config, picker, source, backgroundScope)

    private suspend fun LibraryViewModel.await(condition: (LibraryUiState) -> Boolean) =
        withTimeout(WAIT_MS) { state.first(condition) }

    @Test
    fun promptsForAFolderWhenNoneIsSaved() =
        runTest(UnconfinedTestDispatcher()) {
            val state = viewModel().await { it.loaded }
            assertNull(state.rootPath)
            assertEquals(LibraryStatus.NoRoot, state.status)
            assertTrue(source.watched.isEmpty())
        }

    @Test
    fun listsBooksByTitleOnceARootIsKnown() =
        runTest(UnconfinedTestDispatcher()) {
            config.settings = config.settings.copy(libraryRootPath = "/lib")
            db.books.upsert(testBook("b", title = "beta"))
            db.books.upsert(testBook("a", title = "Alpha"))
            val state = viewModel().await { it.books.size == 2 }
            assertEquals(listOf("Alpha", "beta"), state.books.map { it.title })
            assertEquals("/lib", state.rootPath)
            assertEquals(listOf("/lib"), source.watched)
        }

    @Test
    fun reportsTheWatcherStatus() =
        runTest(UnconfinedTestDispatcher()) {
            config.settings = config.settings.copy(libraryRootPath = "/lib")
            val state = viewModel().await { it.status is LibraryStatus.Synced }
            assertEquals(LibraryStatus.Synced(0), state.status)
        }

    @Test
    fun hidesDeletedBooks() =
        runTest(UnconfinedTestDispatcher()) {
            db.books.upsert(testBook("a"))
            db.books.upsert(testBook("b"))
            val vm = viewModel()
            vm.await { it.books.size == 2 }
            db.books.softDelete("a")
            assertEquals(listOf("b"), vm.await { it.books.size == 1 }.books.map { it.id })
        }

    @Test
    fun choosingAFolderSavesItAndStartsWatching() =
        runTest(UnconfinedTestDispatcher()) {
            picker.answer = "/chosen"
            val vm = viewModel()
            vm.await { it.loaded }
            vm.chooseFolder()
            val state = vm.await { it.rootPath == "/chosen" }
            assertEquals("/chosen", config.settings.libraryRootPath)
            assertEquals(listOf("/chosen"), source.watched)
            assertEquals(
                LibraryStatus.Synced(0),
                vm.await { it.status is LibraryStatus.Synced }.status,
            )
            assertEquals("/chosen", state.rootPath)
        }

    @Test
    fun cancellingThePickerChangesNothing() =
        runTest(UnconfinedTestDispatcher()) {
            config.settings = config.settings.copy(libraryRootPath = "/lib")
            picker.answer = null
            val vm = viewModel()
            vm.await { it.rootPath == "/lib" }
            vm.chooseFolder()
            assertEquals("/lib", picker.startedAt)
            assertEquals("/lib", config.settings.libraryRootPath)
            assertEquals(listOf("/lib"), source.watched)
        }

    private companion object {
        const val WAIT_MS = 5_000L
    }
}
