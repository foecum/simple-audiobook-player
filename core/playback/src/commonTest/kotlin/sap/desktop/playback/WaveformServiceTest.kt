package sap.desktop.playback

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import sap.desktop.model.Book
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class WaveformServiceTest {
    private class Cache : WaveformCache {
        val saved = mutableMapOf<String, Waveform>()
        var loads = 0

        override suspend fun load(
            bookId: String,
            files: List<AudioFile>,
        ): Waveform? {
            loads++
            return saved[bookId]
        }

        override suspend fun save(
            bookId: String,
            files: List<AudioFile>,
            waveform: Waveform,
        ) {
            saved[bookId] = waveform
        }
    }

    private class Analyzer(
        var result: Waveform? = Waveform(byteArrayOf(1, 2, 3)),
    ) : PeakAnalyzer {
        val calls = mutableListOf<List<AudioFile>>()
        var gate: CompletableDeferred<Unit>? = null
        var running = 0
        var maxRunning = 0

        override suspend fun analyze(files: List<AudioFile>): Waveform? {
            calls += files
            running++
            maxRunning = maxOf(maxRunning, running)
            gate?.await()
            running--
            return result
        }
    }

    private val cache = Cache()
    private val analyzer = Analyzer()
    private var unavailable = false

    private fun book(id: String = "b1") = Book(id, id, "Book $id", null, null, 3_000, 0, false, 0)

    private fun TestScope.service() =
        WaveformService(
            { b ->
                if (unavailable) throw BookUnavailableException("gone")
                listOf(AudioFile("/books/${b.id}.mp3", 3_000))
            },
            analyzer,
            cache,
            backgroundScope,
        )

    private fun run(block: suspend TestScope.(WaveformService) -> Unit) =
        runTest(UnconfinedTestDispatcher()) { block(service()) }

    @Test
    fun analysesABookAndSavesTheResult() =
        run { service ->
            assertEquals(Waveform(byteArrayOf(1, 2, 3)), service.waveformFor(book()))
            assertEquals(Waveform(byteArrayOf(1, 2, 3)), cache.saved["b1"])
            assertEquals(1, analyzer.calls.size)
        }

    @Test
    fun aSavedWaveformIsUsedWithoutAnalysing() =
        run { service ->
            cache.saved["b1"] = Waveform(byteArrayOf(9))
            assertEquals(Waveform(byteArrayOf(9)), service.waveformFor(book()))
            assertTrue(analyzer.calls.isEmpty())
        }

    @Test
    fun askingTwiceAnalysesOnce() =
        run { service ->
            service.waveformFor(book())
            service.waveformFor(book())
            assertEquals(1, analyzer.calls.size)
        }

    @Test
    fun concurrentRequestsForOneBookShareTheWork() =
        run { service ->
            analyzer.gate = CompletableDeferred()
            val first = async { service.waveformFor(book()) }
            val second = async { service.waveformFor(book()) }
            analyzer.gate!!.complete(Unit)
            assertEquals(first.await(), second.await())
            assertEquals(1, analyzer.calls.size)
        }

    @Test
    fun differentBooksAreAnalysedOneAtATime() =
        run { service ->
            analyzer.gate = CompletableDeferred()
            val a = async { service.waveformFor(book("a")) }
            val b = async { service.waveformFor(book("b")) }
            advanceUntilIdle()
            assertEquals(1, analyzer.running)
            analyzer.gate!!.complete(Unit)
            a.await()
            b.await()
            assertEquals(1, analyzer.maxRunning)
            assertEquals(2, analyzer.calls.size)
        }

    @Test
    fun stoppingWaitingDoesNotCancelTheAnalysisSoItIsStillSaved() =
        run { service ->
            analyzer.gate = CompletableDeferred()
            val waiting = launch { service.waveformFor(book()) }
            advanceUntilIdle()
            waiting.cancelAndJoin()
            analyzer.gate!!.complete(Unit)
            advanceUntilIdle()
            assertEquals(Waveform(byteArrayOf(1, 2, 3)), cache.saved["b1"])
        }

    @Test
    fun aFailedAnalysisGivesNullIsNotSavedAndIsTriedAgainLater() =
        run { service ->
            analyzer.result = null
            assertNull(service.waveformFor(book()))
            assertTrue(cache.saved.isEmpty())
            analyzer.result = Waveform(byteArrayOf(5))
            assertEquals(Waveform(byteArrayOf(5)), service.waveformFor(book()))
            assertEquals(2, analyzer.calls.size)
        }

    @Test
    fun aBookWhoseFilesAreMissingGivesNull() =
        run { service ->
            unavailable = true
            assertNull(service.waveformFor(book()))
            assertTrue(analyzer.calls.isEmpty())
        }
}
