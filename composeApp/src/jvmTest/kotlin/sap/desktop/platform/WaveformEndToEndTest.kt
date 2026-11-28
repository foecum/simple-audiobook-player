package sap.desktop.platform

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assume.assumeTrue
import sap.desktop.FakeConfigStore
import sap.desktop.model.Book
import sap.desktop.playback.FileWaveformCache
import sap.desktop.playback.LibVlc
import sap.desktop.playback.VlcPeakAnalyzer
import sap.desktop.playback.WaveformService
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.Path
import kotlin.math.sin
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** A real book on disk through the real source, analyser and cache. Skipped without LibVLC. */
@OptIn(ExperimentalCoroutinesApi::class)
class WaveformEndToEndTest {
    private val root: Path = Files.createTempDirectory("e2e-library")
    private val data: Path = Files.createTempDirectory("e2e-data")
    private var analyzer: VlcPeakAnalyzer? = null

    @AfterTest
    fun cleanUp() {
        analyzer?.close()
        root.toFile().deleteRecursively()
        data.toFile().deleteRecursively()
    }

    private fun wav(
        path: Path,
        vararg parts: Pair<Int, Int>,
    ) {
        val rate = 8_000
        val total = parts.sumOf { it.first } * rate
        val pcm = ByteBuffer.allocate(total * 2).order(ByteOrder.LITTLE_ENDIAN)
        parts.forEach { (s, amp) ->
            repeat(s * rate) { pcm.putShort((amp * sin(it * 0.2)).toInt().toShort()) }
        }
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray()).putInt(36 + pcm.capacity()).put("WAVEfmt ".toByteArray())
        header
            .putInt(
                16,
            ).putShort(1)
            .putShort(1)
            .putInt(rate)
            .putInt(rate * 2)
            .putShort(2)
            .putShort(16)
        header.put("data".toByteArray()).putInt(pcm.capacity())
        Files.createDirectories(path.parent)
        Files.write(path, header.array() + pcm.array())
    }

    @Test
    fun aBookOnDiskGetsItsWaveformMeasuredCachedAndReusedWithoutAnalysingAgain() =
        runTest(UnconfinedTestDispatcher()) {
            assumeTrue("LibVLC is not installed", LibVlc.isAvailable())
            wav(root.resolve("Story/1.wav"), 3 to 20_000)
            wav(root.resolve("Story/2.wav"), 3 to 0)
            val book = Book("id1", "Story", "Story", null, null, 6_000, 0, false, 0)
            val real = VlcPeakAnalyzer().also { analyzer = it }
            var analysed = 0
            val counting =
                sap.desktop.playback.PeakAnalyzer { files ->
                    analysed++
                    real.analyze(files)
                }
            val source = LibraryBookSource(FakeConfigStore(root.toString()))
            val cache = FileWaveformCache(data.resolve("waveforms"))

            val first =
                assertNotNull(
                    WaveformService(source, counting, cache, backgroundScope).waveformFor(book),
                )
            assertEquals(6, first.seconds)
            val levels = first.levels.map { it.toInt() and 0xFF }
            assertTrue(levels.take(3).all { it > 150 } && levels.drop(3).all { it < 10 }, "$levels")
            assertTrue(Files.isRegularFile(data.resolve("waveforms/id1.wf")), "saved for next time")

            val again = WaveformService(source, counting, cache, backgroundScope).waveformFor(book)
            assertEquals(first, again)
            assertEquals(1, analysed, "the second request came from the cache")
        }
}
