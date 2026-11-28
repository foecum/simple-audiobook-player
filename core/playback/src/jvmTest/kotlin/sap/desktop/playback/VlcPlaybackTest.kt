package sap.desktop.playback

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assume.assumeTrue
import sap.desktop.model.Book
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.Executors
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Plays generated silence through real LibVLC. Skipped where LibVLC is not installed
 * (CI installs it), so it needs no audio device: the dummy output module is used.
 */
class VlcPlaybackTest {
    private val dir: Path = Files.createTempDirectory("vlc-test")
    private val thread = Executors.newSingleThreadExecutor()
    private val dispatcher = thread.asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private var player: TimelinePlayer? = null

    @AfterTest
    fun cleanUp() {
        runBlocking { withContext(dispatcher) { player?.close() } }
        scope.cancel()
        thread.shutdown()
        dir.toFile().deleteRecursively()
    }

    private fun silence(
        name: String,
        seconds: Int,
    ): AudioFile {
        val data = ByteArray(SAMPLE_RATE * seconds) { 0x80.toByte() }
        val header = ByteBuffer.allocate(WAV_HEADER).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray()).putInt(36 + data.size).put("WAVEfmt ".toByteArray())
        header
            .putInt(16)
            .putShort(1)
            .putShort(1)
            .putInt(SAMPLE_RATE)
            .putInt(SAMPLE_RATE)
        header
            .putShort(1)
            .putShort(8)
            .put("data".toByteArray())
            .putInt(data.size)
        val path = dir.resolve(name)
        Files.write(path, header.array() + data)
        return AudioFile(path.toString(), seconds * 1000L)
    }

    private fun startPlayer(
        files: List<AudioFile>,
        settings: PlaybackSettings = PlaybackSettings(),
        probe: ChapterProbe = ChapterProbe.None,
    ): TimelinePlayer {
        assumeTrue("LibVLC is not installed", LibVlc.isAvailable())
        val engine = VlcEngine("--no-video", "--aout=dummy", "--quiet")
        return TimelinePlayer(engine, { files }, scope, settings, chapterProbe = probe).also {
            player =
                it
        }
    }

    private fun book(durationMs: Long) = Book("b", "b", "Book", null, null, durationMs, 0, false, 0)

    private suspend fun TimelinePlayer.await(condition: (PlayerState) -> Boolean) =
        withTimeout(WAIT_MS) {
            state.first(condition)
        }

    @Test
    fun playsAcrossFilesToTheEnd() =
        runBlocking {
            val player = startPlayer(listOf(silence("1.wav", 2), silence("2.wav", 2)))
            withContext(dispatcher) {
                player.load(book(4_000))
                player.play()
            }
            player.await { it.positionMs > 0 }
            val finished = player.await { it.state == PlaybackState.COMPLETED }
            assertEquals(4_000, finished.positionMs)
        }

    @Test
    fun pausingStopsThePosition() =
        runBlocking {
            val player = startPlayer(listOf(silence("1.wav", 10)))
            withContext(dispatcher) {
                player.load(book(10_000))
                player.play()
            }
            player.await { it.positionMs > 0 }
            withContext(dispatcher) { player.pause() }
            val paused = player.state.value.positionMs
            kotlinx.coroutines.delay(SETTLE_MS)
            assertEquals(paused, player.state.value.positionMs)
            assertEquals(PlaybackState.PAUSED, player.state.value.state)
        }

    @Test
    fun seekingIntoTheSecondFileContinuesThere() =
        runBlocking {
            val player = startPlayer(listOf(silence("1.wav", 10), silence("2.wav", 10)))
            withContext(dispatcher) {
                player.load(book(20_000))
                player.play()
            }
            player.await { it.positionMs > 0 }
            withContext(dispatcher) { player.seekTo(15_000) }
            val state =
                player.await {
                    it.positionMs >= 15_000 && it.state == PlaybackState.PLAYING
                }
            assertTrue(state.positionMs in 15_000..19_999)
        }

    @Test
    fun startsFromTheSavedPosition() =
        runBlocking {
            val player = startPlayer(listOf(silence("1.wav", 10)))
            withContext(dispatcher) {
                player.load(book(10_000), startMs = 6_000)
                player.play()
            }
            val state = player.await { it.state == PlaybackState.PLAYING && it.positionMs > 6_000 }
            assertTrue(state.positionMs in 6_001..9_999, "was ${state.positionMs}")
        }

    @Test
    fun fadeOutPausesAndPlaybackCanResume() =
        runBlocking {
            val player = startPlayer(listOf(silence("1.wav", 20)))
            withContext(dispatcher) {
                player.load(book(20_000))
                player.play()
            }
            player.await { it.positionMs > 0 }
            withContext(dispatcher) { player.fadeOutAndPause(1_000) }
            assertEquals(PlaybackState.FADING, player.state.value.state)
            val paused = player.await { it.state == PlaybackState.PAUSED }
            kotlinx.coroutines.delay(SETTLE_MS)
            assertEquals(paused.positionMs, player.state.value.positionMs)
            withContext(dispatcher) { player.play() }
            val resumed =
                player.await {
                    it.state == PlaybackState.PLAYING &&
                        it.positionMs > paused.positionMs
                }
            assertTrue(resumed.positionMs > paused.positionMs)
        }

    private fun chaptered(): AudioFile {
        val chapters = listOf("One" to 0L, "Two" to 3_000L, "Three" to 6_000L)
        val file = M4bFixture.write(dir.resolve("book.m4b"), 9, chapters)
        return AudioFile(file.toString(), 9_000, "Book")
    }

    @Test
    fun anM4bShowsItsChaptersAndPlaysThroughThem() =
        runBlocking {
            val probe = VlcChapterProbe()
            val player = startPlayer(listOf(chaptered()), probe = probe)
            withContext(dispatcher) { player.load(book(9_000), startMs = 2_000) }
            val chapters = withTimeout(WAIT_MS) { player.chapters.first { it.size == 3 } }
            assertEquals(listOf("One", "Two", "Three"), chapters.map { it.title })
            withContext(dispatcher) { player.play() }
            val state = player.await { it.positionMs > 2_500 }
            assertTrue(state.positionMs in 2_501..8_999, "was ${state.positionMs}")
            player.await { it.state == PlaybackState.COMPLETED }
            probe.close()
        }

    @Test
    fun stopAtChapterEndPausesAtTheBoundaryAndResumesInTheNextChapter() =
        runBlocking {
            val probe = VlcChapterProbe()
            val settings = PlaybackSettings(stopAtChapterEnd = { true })
            val player = startPlayer(listOf(chaptered()), settings, probe)
            withContext(dispatcher) { player.load(book(9_000), startMs = 1_000) }
            withTimeout(WAIT_MS) { player.chapters.first { it.size == 3 } }
            withContext(dispatcher) { player.play() }
            val stopped = player.await { it.state == PlaybackState.PAUSED }
            assertEquals(3_000, stopped.positionMs)
            withContext(dispatcher) { player.play() }
            val moved = player.await { it.state == PlaybackState.PLAYING && it.positionMs > 3_200 }
            assertTrue(moved.positionMs in 3_201..5_999, "was ${moved.positionMs}")
            probe.close()
        }

    private companion object {
        const val SAMPLE_RATE = 8_000
        const val WAV_HEADER = 44
        const val WAIT_MS = 20_000L
        const val SETTLE_MS = 700L
    }
}
