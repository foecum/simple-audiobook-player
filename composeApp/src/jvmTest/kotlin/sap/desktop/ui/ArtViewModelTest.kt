package sap.desktop.ui

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import sap.desktop.FakeArtStore
import sap.desktop.FakeImagePicker
import sap.desktop.ui.art.ArtException
import sap.desktop.ui.art.ArtViewModel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class ArtViewModelTest {
    private val store = FakeArtStore()
    private val picker = FakeImagePicker()

    private fun kotlinx.coroutines.test.TestScope.vm() =
        ArtViewModel(store, picker, backgroundScope)

    @Test
    fun choosingStoresTheImageForThatBook() =
        runTest(UnconfinedTestDispatcher()) {
            picker.answer = "/pics/a.png"
            vm().choose("book1")
            assertEquals(mapOf("book1" to "/pics/a.png"), store.custom)
        }

    @Test
    fun cancellingDoesNothing() =
        runTest(UnconfinedTestDispatcher()) {
            val vm = vm()
            vm.choose("book1")
            assertEquals(emptyMap(), store.custom)
            assertNull(vm.notice.value)
        }

    @Test
    fun aRefusedImageLeavesAMessageUntilItIsDismissed() =
        runTest(UnconfinedTestDispatcher()) {
            picker.answer = "/pics/a.txt"
            store.failWith = ArtException("a.txt is not an image the app can show.")
            val vm = vm()
            vm.choose("book1")
            assertEquals("a.txt is not an image the app can show.", vm.notice.value)
            vm.dismissNotice()
            assertNull(vm.notice.value)
        }

    @Test
    fun aLaterSuccessClearsTheOldMessage() =
        runTest(UnconfinedTestDispatcher()) {
            val vm = vm()
            picker.answer = "/pics/a.txt"
            store.failWith = ArtException("nope")
            vm.choose("book1")
            store.failWith = null
            picker.answer = "/pics/b.png"
            vm.choose("book1")
            assertNull(vm.notice.value)
        }

    @Test
    fun clearingRemovesTheChosenImage() =
        runTest(UnconfinedTestDispatcher()) {
            store.custom["book1"] = "/pics/a.png"
            vm().clear("book1")
            assertEquals(emptyMap(), store.custom)
        }
}
