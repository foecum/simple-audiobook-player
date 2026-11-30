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
import kotlin.math.sin
import kotlin.system.measureTimeMillis
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertTrue

/** Speed, volume boost and silence skipping through real LibVLC. Skipped without it. */
class VlcAudioControlsTest {
    private val dir: Path = Files.createTempDirectory("vlc-controls")
    private val thread = Executors.newSingleThreadExecutor()
    private val dispatcher = thread.asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private var player: TimelinePlayer? = null
    private var engine: VlcEngine? = null
    private var analyzer: VlcPeakAnalyzer? = null

    @AfterTest
    fun cleanUp() {
        runBlocking { withContext(dispatcher) { player?.close() } }
        analyzer?.close()
        scope.cancel()
        thread.shutdown()
        dir.toFile().deleteRecursively()
    }

    /** 8 kHz mono 16-bit WAV: each (seconds, amplitude) part is a tone. */
    private fun wav(
        name: String,
        vararg parts: Pair<Int, Int>,
    ): AudioFile {
        val total = parts.sumOf { it.first } * RATE
        val data = ByteBuffer.allocate(total * 2).order(ByteOrder.LITTLE_ENDIAN)
        parts.forEach { (s, amp) ->
            repeat(s * RATE) { data.putShort((amp * sin(it * 0.2)).toInt().toShort()) }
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

    private fun book(files: List<AudioFile>) =
        Book("b", "b", "Book", null, null, files.sumOf { it.durationMs }, 0, false, 0)

    private fun start(
        files: List<AudioFile>,
        settings: PlaybackSettings = PlaybackSettings(),
    ): TimelinePlayer {
        assumeTrue("LibVLC is not installed", LibVlc.isAvailable())
        val vlc = VlcEngine("--no-video", "--aout=dummy", "--quiet").also { engine = it }
        return TimelinePlayer(vlc, { files }, scope, settings).also { player = it }
    }

    private suspend fun TimelinePlayer.await(condition: (PlayerState) -> Boolean) =
        withTimeout(WAIT_MS) { state.first(condition) }

    @Test
    fun doubleSpeedPlaysTwiceAsFastAndKeepsItForTheNextFile() {
        val files = listOf(wav("1.wav", 4 to 8_000), wav("2.wav", 4 to 8_000))
        val player = start(files)
        val ms =
            measureTimeMillis {
                runBlocking {
                    withContext(dispatcher) {
                        player.setSpeed(2f)
                        player.load(book(files))
                        player.play()
                    }
                    player.await { it.state == PlaybackState.COMPLETED }
                }
            }
        // Eight seconds of audio: about 4 s at 2x for both files (VLC reports the end a little
        // early); about 5 s or more if the second file had reset to 1x, and about 7 s at 1x.
        assertTrue(ms in 2_000..4_300, "took $ms ms")
    }

    @Test
    fun theSpeedCanChangeWhilePlaying() {
        val files = listOf(wav("1.wav", 12 to 8_000))
        val player = start(files)
        runBlocking {
            withContext(dispatcher) {
                player.load(book(files))
                player.play()
            }
            player.await { it.positionMs > 500 }
            withContext(dispatcher) { player.setSpeed(3f) }
            val ms = measureTimeMillis { player.await { it.state == PlaybackState.COMPLETED } }
            assertTrue(ms < 5_500, "the rest took $ms ms")
        }
    }

    @Test
    fun theEngineReportsTheRateItWasGiven() {
        val files = listOf(wav("1.wav", 6 to 8_000))
        val player = start(files)
        runBlocking {
            withContext(dispatcher) {
                player.load(book(files))
                player.setSpeed(1.5f)
                player.play()
            }
            player.await { it.positionMs > 0 }
            assertTrue(kotlin.math.abs(engine!!.rate() - 1.5f) < 0.05f, "rate ${engine!!.rate()}")
        }
    }

    /**
     * LibVLC's "dummy" audio output (used so tests need no sound card) does not report a volume,
     * so the level itself cannot be read back here; this checks a boost never disturbs playback.
     */
    @Test
    fun aBoostAcrossFilesDoesNotDisturbPlayback() {
        val files = listOf(wav("1.wav", 2 to 8_000), wav("2.wav", 2 to 8_000))
        val player = start(files)
        runBlocking {
            withContext(dispatcher) {
                player.setVolumeBoost(6f)
                player.load(book(files))
                player.play()
            }
            val done = player.await { it.state == PlaybackState.COMPLETED }
            assertTrue(done.positionMs == 4_000L)
        }
    }

    @Test
    fun fadingWithABoostStillEndsPausedAndCanResume() {
        val files = listOf(wav("1.wav", 20 to 8_000))
        val player = start(files)
        runBlocking {
            withContext(dispatcher) {
                player.setVolumeBoost(6f)
                player.load(book(files))
                player.play()
            }
            player.await { it.positionMs > 0 }
            withContext(dispatcher) { player.fadeOutAndPause(1_000) }
            player.await { it.state == PlaybackState.PAUSED }
            withContext(dispatcher) { player.play() }
            player.await { it.state == PlaybackState.PLAYING }
        }
    }

    @Test
    fun aLongSilenceIsSkippedSoThePlayFinishesSoonerThanItsLength() {
        val file = wav("a.wav", 3 to 8_000, 10 to 0, 3 to 8_000)
        val wave = runBlocking { VlcPeakAnalyzer().also { analyzer = it }.analyze(listOf(file)) }
        val player =
            start(listOf(file), PlaybackSettings(skipSilence = { true }, waveform = { wave }))
        var biggestJump = 0L
        val ms =
            measureTimeMillis {
                runBlocking {
                    withContext(dispatcher) {
                        player.load(book(listOf(file)))
                        player.play()
                    }
                    var last = 0L
                    while (player.state.value.state != PlaybackState.COMPLETED) {
                        val now = player.state.value.positionMs
                        biggestJump = maxOf(biggestJump, now - last)
                        last = now
                        kotlinx.coroutines.delay(50)
                        check(System.nanoTime() > 0)
                    }
                }
            }
        assertTrue(
            biggestJump > 5_000,
            "the position should jump over the silence; biggest step $biggestJump",
        )
        assertTrue(ms < 12_500, "16 s of audio took $ms ms")
    }

    @Test
    fun withoutSkippingTheSameFileTakesItsFullLength() {
        val file = wav("a.wav", 2 to 8_000, 4 to 0, 2 to 8_000)
        val player = start(listOf(file))
        val ms =
            measureTimeMillis {
                runBlocking {
                    withContext(dispatcher) {
                        player.load(book(listOf(file)))
                        player.play()
                    }
                    player.await { it.state == PlaybackState.COMPLETED }
                }
            }
        assertTrue(ms > 6_000, "8 s of audio took only $ms ms")
    }

    private companion object {
        const val RATE = 8_000
        const val WAIT_MS = 30_000L
    }
}
