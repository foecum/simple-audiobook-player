package sap.desktop.ui

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import sap.desktop.FakePeakAnalyzer
import sap.desktop.MemoryWaveformCache
import sap.desktop.model.Book
import sap.desktop.playback.AudioFile
import sap.desktop.playback.BookUnavailableException
import sap.desktop.playback.Waveform
import sap.desktop.playback.WaveformService
import sap.desktop.testBook
import sap.desktop.ui.waveform.WaveformUiState
import sap.desktop.ui.waveform.WaveformViewModel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class WaveformViewModelTest {
    private val analyzer = FakePeakAnalyzer()
    private val cache = MemoryWaveformCache()
    private val book = MutableStateFlow<Book?>(null)
    private var unavailable = false

    private fun TestScope.viewModel() =
        WaveformViewModel(
            book,
            WaveformService(
                {
                    if (unavailable) {
                        throw BookUnavailableException(
                            "gone",
                        )
                    } else {
                        listOf(AudioFile("/b/${it.id}.mp3", 1_000))
                    }
                },
                analyzer,
                cache,
                backgroundScope,
            ),
            backgroundScope,
        )

    private suspend fun WaveformViewModel.await(condition: (WaveformUiState) -> Boolean) =
        withTimeout(WAIT_MS) { state.first(condition) }

    @Test
    fun noBookMeansNoWaveform() =
        runTest(UnconfinedTestDispatcher()) {
            assertEquals(WaveformUiState(), viewModel().state.value)
        }

    @Test
    fun anOpenBookIsAnalysedAndThenShown() =
        runTest(UnconfinedTestDispatcher()) {
            analyzer.gate = CompletableDeferred()
            val vm = viewModel()
            book.value = testBook("a")
            assertTrue(vm.await { it.analysing }.analysing)
            assertNull(vm.state.value.waveform)
            analyzer.gate!!.complete(Unit)
            val done = vm.await { it.waveform != null }
            assertFalse(done.analysing)
            assertEquals(analyzer.result, done.waveform)
        }

    @Test
    fun aBookAlreadyAnalysedShowsAtOnce() =
        runTest(UnconfinedTestDispatcher()) {
            cache.saved["a"] = Waveform(byteArrayOf(5, 6))
            val vm = viewModel()
            book.value = testBook("a")
            assertEquals(Waveform(byteArrayOf(5, 6)), vm.await { it.waveform != null }.waveform)
            assertTrue(analyzer.calls.isEmpty())
        }

    @Test
    fun switchingBooksIgnoresTheOldOnesLateResult() =
        runTest(UnconfinedTestDispatcher()) {
            val slow = CompletableDeferred<Unit>()
            analyzer.gate = slow
            val vm = viewModel()
            book.value = testBook("a")
            vm.await { it.analysing }
            cache.saved["b"] = Waveform(byteArrayOf(9))
            book.value = testBook("b")
            assertEquals(Waveform(byteArrayOf(9)), vm.await { it.waveform != null }.waveform)
            slow.complete(Unit)
            assertEquals(Waveform(byteArrayOf(9)), vm.state.value.waveform)
        }

    @Test
    fun theFirstBooksAnalysisStillFinishesAndIsKept() =
        runTest(UnconfinedTestDispatcher()) {
            val slow = CompletableDeferred<Unit>()
            analyzer.gate = slow
            val vm = viewModel()
            book.value = testBook("a")
            vm.await { it.analysing }
            book.value = null
            slow.complete(Unit)
            testScheduler.advanceUntilIdle()
            assertEquals(analyzer.result, cache.saved["a"])
        }

    @Test
    fun aFailedAnalysisLeavesNoWaveformAndNoNote() =
        runTest(UnconfinedTestDispatcher()) {
            analyzer.result = null
            val vm = viewModel()
            book.value = testBook("a")
            assertEquals(
                WaveformUiState(null, false),
                vm.await {
                    !it.analysing &&
                        it.waveform == null &&
                        analyzer.calls.isNotEmpty()
                },
            )
        }

    @Test
    fun missingFilesLeaveNoWaveform() =
        runTest(UnconfinedTestDispatcher()) {
            unavailable = true
            val vm = viewModel()
            book.value = testBook("a")
            assertEquals(WaveformUiState(null, false), vm.await { !it.analysing })
        }

    @Test
    fun closingTheBookClearsIt() =
        runTest(UnconfinedTestDispatcher()) {
            val vm = viewModel()
            book.value = testBook("a")
            vm.await { it.waveform != null }
            book.value = null
            assertEquals(WaveformUiState(), vm.await { it.waveform == null })
        }

    private companion object {
        const val WAIT_MS = 5_000L
    }
}
