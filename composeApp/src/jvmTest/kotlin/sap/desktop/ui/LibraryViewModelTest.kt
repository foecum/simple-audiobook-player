package sap.desktop.ui

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import sap.desktop.FakeConfigStore
import sap.desktop.FakeFolderPicker
import sap.desktop.FakeStatusSource
import sap.desktop.database.AppDatabase
import sap.desktop.database.Clock
import sap.desktop.database.DatabaseFactory
import sap.desktop.model.LibraryView
import sap.desktop.platform.LibraryStatus
import sap.desktop.platform.SettingsHolder
import sap.desktop.testBook
import sap.desktop.ui.books.Shelf
import sap.desktop.ui.books.ShelfTab
import sap.desktop.ui.library.LibraryUiState
import sap.desktop.ui.library.LibraryViewModel
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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

    private fun TestScope.viewModel(): LibraryViewModel =
        LibraryViewModel(
            db.books,
            db.progress,
            SettingsHolder(config, backgroundScope),
            picker,
            source,
            backgroundScope,
        )

    private suspend fun LibraryViewModel.await(condition: (LibraryUiState) -> Boolean) =
        withTimeout(WAIT_MS) { state.first(condition) }

    private fun LibraryUiState.ids(shelf: Shelf) =
        sections
            .firstOrNull { it.shelf == shelf }
            ?.entries
            ?.map { it.book.id }
            .orEmpty()

    @Test
    fun promptsForAFolderWhenNoneIsSaved() =
        runTest(UnconfinedTestDispatcher()) {
            val state = viewModel().await { it.loaded }
            assertNull(state.rootPath)
            assertEquals(LibraryStatus.NoRoot, state.status)
            assertTrue(source.watched.isEmpty())
        }

    @Test
    fun watchesTheSavedFolderAndReportsItsStatus() =
        runTest(UnconfinedTestDispatcher()) {
            config.settings = config.settings.copy(libraryRootPath = "/lib")
            val state = viewModel().await { it.status is LibraryStatus.Synced }
            assertEquals("/lib", state.rootPath)
            assertEquals(listOf("/lib"), source.watched)
        }

    @Test
    fun putsBooksOnTheRightShelvesInOrder() =
        runTest(UnconfinedTestDispatcher()) {
            config.settings = config.settings.copy(libraryRootPath = "/lib")
            listOf("a", "b", "c", "d").forEach {
                db.books.upsert(testBook(it).copy(addedAt = it[0].code.toLong()))
            }
            db.books.setCompleted("d", true)
            db.progress.save("a", 1_000, 1.0f)
            db.progress.save("b", 2_000, 1.0f)
            val state = viewModel().await { it.totalBooks == 4 && it.sections.size == 3 }
            assertEquals(listOf("a", "b"), state.ids(Shelf.IN_PROGRESS).sorted())
            assertEquals(listOf("c"), state.ids(Shelf.NOT_STARTED))
            assertEquals(listOf("d"), state.ids(Shelf.COMPLETED))
        }

    @Test
    fun aBookMovesToInProgressOnceItHasProgress() =
        runTest(UnconfinedTestDispatcher()) {
            db.books.upsert(testBook("a"))
            val vm = viewModel()
            assertEquals(
                listOf("a"),
                vm
                    .await {
                        it.ids(Shelf.NOT_STARTED).isNotEmpty()
                    }.ids(Shelf.NOT_STARTED),
            )
            db.progress.save("a", 5_000, 1.0f)
            assertEquals(
                listOf("a"),
                vm
                    .await {
                        it.ids(Shelf.IN_PROGRESS).isNotEmpty()
                    }.ids(Shelf.IN_PROGRESS),
            )
        }

    @Test
    fun searchFiltersAndTabsPickAShelf() =
        runTest(UnconfinedTestDispatcher()) {
            db.books.upsert(testBook("a", title = "Dune"))
            db.books.upsert(testBook("b", title = "Emma"))
            db.progress.save("a", 1_000, 1.0f)
            val vm = viewModel()
            vm.await { it.totalBooks == 2 }
            vm.setQuery("emm")
            assertEquals(
                listOf("b"),
                vm.await { it.query == "emm" }.sections.flatMap { s ->
                    s.entries.map { it.book.id }
                },
            )
            vm.setQuery("")
            vm.setTab(ShelfTab.IN_PROGRESS)
            assertEquals(
                listOf(Shelf.IN_PROGRESS),
                vm
                    .await {
                        it.tab == ShelfTab.IN_PROGRESS
                    }.sections
                    .map { it.shelf },
            )
        }

    @Test
    fun theCompletedShelfStartsCollapsedAndToggles() =
        runTest(UnconfinedTestDispatcher()) {
            val vm = viewModel()
            assertFalse(vm.state.value.completedExpanded)
            vm.toggleCompleted()
            assertTrue(vm.state.value.completedExpanded)
        }

    @Test
    fun theViewModeIsSavedAsALocalSetting() =
        runTest(UnconfinedTestDispatcher()) {
            val vm = viewModel()
            vm.await { it.loaded }
            vm.setView(LibraryView.LIST)
            assertEquals(LibraryView.LIST, vm.await { it.view == LibraryView.LIST }.view)
            assertEquals(LibraryView.LIST, config.settings.libraryView)
            assertEquals(0, config.settings.updatedAt)
        }

    @Test
    fun choosingAFolderSavesItAndStartsWatching() =
        runTest(UnconfinedTestDispatcher()) {
            picker.answer = "/chosen"
            val vm = viewModel()
            vm.await { it.loaded }
            vm.chooseFolder()
            assertEquals("/chosen", vm.await { it.rootPath == "/chosen" }.rootPath)
            assertEquals("/chosen", config.settings.libraryRootPath)
            assertEquals(listOf("/chosen"), source.watched)
        }

    @Test
    fun cancellingThePickerChangesNothing() =
        runTest(UnconfinedTestDispatcher()) {
            config.settings = config.settings.copy(libraryRootPath = "/lib")
            val vm = viewModel()
            vm.await { it.rootPath == "/lib" }
            vm.chooseFolder()
            assertEquals("/lib", picker.startedAt)
            assertEquals("/lib", config.settings.libraryRootPath)
        }

    private companion object {
        const val WAIT_MS = 5_000L
    }
}
