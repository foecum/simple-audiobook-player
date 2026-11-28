package sap.desktop.playback

import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.Path
import kotlin.math.sin
import kotlin.system.measureTimeMillis
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Real LibVLC. Skipped where it is not installed (CI installs it). */
class VlcPeakAnalyzerTest {
    private val dir: Path = Files.createTempDirectory("peaks")
    private var analyzer: VlcPeakAnalyzer? = null

    @AfterTest
    fun cleanUp() {
        analyzer?.close()
        dir.toFile().deleteRecursively()
    }

    private fun analyzer(): VlcPeakAnalyzer {
        assumeTrue("LibVLC is not installed", LibVlc.isAvailable())
        return VlcPeakAnalyzer().also { analyzer = it }
    }

    /** 8 kHz mono 16-bit WAV; each (seconds, amplitude) part is a tone. */
    private fun wav(
        name: String,
        vararg parts: Pair<Int, Int>,
    ): AudioFile {
        val total = parts.sumOf { it.first } * RATE
        val data = ByteBuffer.allocate(total * 2).order(ByteOrder.LITTLE_ENDIAN)
        parts.forEach { (seconds, amp) ->
            repeat(seconds * RATE) {
                data.putShort(
                    (
                        amp *
                            sin(it * 0.2)
                    ).toInt().toShort(),
                )
            }
        }
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray()).putInt(36 + data.capacity()).put("WAVEfmt ".toByteArray())
        header
            .putInt(
                16,
            ).putShort(1)
            .putShort(1)
            .putInt(RATE)
            .putInt(RATE * 2)
            .putShort(2)
            .putShort(16)
        header.put("data".toByteArray()).putInt(data.capacity())
        val path = dir.resolve(name)
        Files.write(path, header.array() + data.array())
        return AudioFile(path.toString(), parts.sumOf { it.first } * 1000L)
    }

    private fun Waveform.level(second: Int) = levels[second].toInt() and 0xFF

    @Test
    fun loudAndQuietPartsShowUpAtTheRightSeconds() {
        val file = wav("a.wav", 4 to 20_000, 4 to 0, 4 to 5_000)
        val wave = runBlocking { analyzer().analyze(listOf(file)) }!!
        assertEquals(12, wave.seconds)
        assertTrue((0..3).all { wave.level(it) > 150 }, "loud part: ${wave.levels.toList()}")
        assertTrue((4..7).all { wave.level(it) < 10 }, "silent part: ${wave.levels.toList()}")
        assertTrue((8..11).all { wave.level(it) in 20..140 }, "quiet part: ${wave.levels.toList()}")
    }

    @Test
    fun filesAreLaidEndToEndByTheirDurations() {
        val loud = wav("1.wav", 3 to 20_000)
        val quiet = wav("2.wav", 5 to 0)
        val wave = runBlocking { analyzer().analyze(listOf(loud, quiet)) }!!
        assertEquals(8, wave.seconds)
        assertTrue((0..2).all { wave.level(it) > 150 })
        assertTrue((3..7).all { wave.level(it) < 10 })
    }

    @Test
    fun aFileShorterThanItsDurationIsPaddedWithSilence() {
        val file = wav("a.wav", 2 to 20_000).copy(durationMs = 5_000)
        val wave = runBlocking { analyzer().analyze(listOf(file)) }!!
        assertEquals(5, wave.seconds)
        assertTrue(wave.level(4) < 10)
    }

    @Test
    fun aMissingFileGivesNull() {
        assertNull(
            runBlocking {
                analyzer().analyze(listOf(AudioFile(dir.resolve("gone.wav").toString(), 5_000)))
            },
        )
    }

    @Test
    fun aFileThatIsNotAudioGivesNull() {
        val junk = dir.resolve("junk.wav")
        Files.write(junk, ByteArray(500) { 0x41 })
        assertNull(runBlocking { analyzer().analyze(listOf(AudioFile(junk.toString(), 5_000))) })
    }

    @Test
    fun noTemporaryFilesAreLeftBehind() {
        val before = tempFiles()
        runBlocking { analyzer().analyze(listOf(wav("a.wav", 2 to 10_000))) }
        runBlocking {
            analyzer().analyze(
                listOf(AudioFile(dir.resolve("gone.wav").toString(), 1_000)),
            )
        }
        assertEquals(before, tempFiles())
    }

    @Test
    fun tenMinutesOfAudioAreMeasuredFarFasterThanTheyPlay() {
        val file = wav("long.wav", 600 to 8_000)
        val ms = measureTimeMillis { runBlocking { analyzer().analyze(listOf(file)) } }
        assertTrue(ms < 20_000, "took $ms ms for ten minutes")
    }

    private fun tempFiles() =
        Files.list(Path.of(System.getProperty("java.io.tmpdir"))).use { s ->
            s
                .map { it.fileName.toString() }
                .filter { it.startsWith("sap-wave-") }
                .toList()
                .toSet()
        }

    private companion object {
        const val RATE = 8_000
    }
}
