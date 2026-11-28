package sap.desktop.playback

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FileWaveformCacheTest {
    private val dir: Path = Files.createTempDirectory("wave-cache")
    private val audio: Path =
        Files.createTempFile("wave-audio", ".mp3").also {
            Files.write(it, ByteArray(100))
        }
    private val cache = FileWaveformCache(dir.resolve("waveforms"), Dispatchers.Unconfined)
    private val files get() = listOf(AudioFile(audio.toString(), 5_000))
    private val wave = Waveform(byteArrayOf(1, 2, 3, 4))

    @AfterTest
    fun cleanUp() {
        dir.toFile().deleteRecursively()
        Files.deleteIfExists(audio)
    }

    @Test
    fun nothingIsSavedAtFirst() = runTest { assertNull(cache.load("b1", files)) }

    @Test
    fun aSavedWaveformComesBack() =
        runTest {
            cache.save("b1", files, wave)
            assertEquals(wave, cache.load("b1", files))
        }

    @Test
    fun eachBookHasItsOwn() =
        runTest {
            cache.save("b1", files, wave)
            assertNull(cache.load("b2", files))
        }

    @Test
    fun aChangedFileInvalidatesIt() =
        runTest {
            cache.save("b1", files, wave)
            Files.write(audio, ByteArray(250))
            assertNull(cache.load("b1", files))
        }

    @Test
    fun aDifferentDurationOrFileListInvalidatesIt() =
        runTest {
            cache.save("b1", files, wave)
            assertNull(cache.load("b1", listOf(AudioFile(audio.toString(), 6_000))))
            assertNull(cache.load("b1", files + AudioFile(audio.toString(), 1_000)))
        }

    @Test
    fun aMovedFileInvalidatesIt() =
        runTest {
            cache.save("b1", files, wave)
            assertNull(cache.load("b1", listOf(AudioFile("/elsewhere/a.mp3", 5_000))))
        }

    @Test
    fun aDamagedFileIsIgnored() =
        runTest {
            cache.save("b1", files, wave)
            Files.write(dir.resolve("waveforms/b1.wf"), byteArrayOf(1, 2, 3))
            assertNull(cache.load("b1", files))
        }

    @Test
    fun aTruncatedFileIsIgnored() =
        runTest {
            cache.save("b1", files, wave)
            val file = dir.resolve("waveforms/b1.wf")
            Files.write(file, Files.readAllBytes(file).copyOf(Files.size(file).toInt() - 2))
            assertNull(cache.load("b1", files))
        }

    @Test
    fun savingAgainReplacesTheOldOne() =
        runTest {
            cache.save("b1", files, wave)
            cache.save("b1", files, Waveform(byteArrayOf(9)))
            assertEquals(Waveform(byteArrayOf(9)), cache.load("b1", files))
        }
}
