package sap.desktop.playback

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import sap.desktop.model.Book
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SilenceSkipPlayerTest {
    private val engine = FakeEngine()
    private var on = true
    private var wave: Waveform? = Waveform(ByteArray(30) { if (it in 10..19) 2 else 100 })
    private var files = listOf(AudioFile("/b/1.mp3", 30_000))

    private fun book() = Book("b1", "b1", "Book", null, null, 30_000, 0, false, 0)

    private fun run(block: suspend TestScope.(TimelinePlayer) -> Unit) =
        runTest(UnconfinedTestDispatcher()) {
            val settings = PlaybackSettings(skipSilence = { on }, waveform = { wave })
            block(TimelinePlayer(engine, { files }, backgroundScope, settings))
        }

    private fun seeks() = engine.calls.filter { it.startsWith("seek") }

    @Test
    fun jumpsOverTheMiddleOfALongSilence() =
        run { player ->
            player.load(book())
            player.play()
            engine.time(9_500)
            assertTrue(seeks().isEmpty())
            engine.time(11_200)
            assertEquals(listOf("seek 19500"), seeks())
            assertEquals(19_500, player.state.value.positionMs)
        }

    @Test
    fun lateTimeEventsFromBeforeTheJumpDoNotJumpAgain() =
        run { player ->
            player.load(book())
            player.play()
            engine.time(11_200)
            engine.time(11_400)
            engine.time(11_600)
            assertEquals(1, seeks().size)
            assertEquals(19_500, player.state.value.positionMs)
        }

    @Test
    fun ifTheEngineNeverLandsPlaybackCarriesOnAndTriesAgain() =
        run { player ->
            player.load(book())
            player.play()
            engine.time(11_200)
            repeat(3) { engine.time(11_400 + it * 100L) }
            assertEquals(19_500, player.state.value.positionMs)
            engine.time(12_000)
            assertEquals(2, seeks().size)
        }

    @Test
    fun afterLandingPlaybackContinuesNormally() =
        run { player ->
            player.load(book())
            player.play()
            engine.time(11_200)
            engine.time(19_600)
            engine.time(21_000)
            assertEquals(21_000, player.state.value.positionMs)
            assertEquals(1, seeks().size)
        }

    @Test
    fun aLaterSilenceIsSkippedToo() =
        run { player ->
            wave = Waveform(ByteArray(40) { if (it in 5..9 || it in 20..30) 2 else 100 })
            files = listOf(AudioFile("/b/1.mp3", 40_000))
            player.load(book().copy(durationMs = 40_000))
            player.play()
            engine.time(7_000)
            engine.time(10_500)
            engine.time(22_000)
            assertEquals(listOf("seek 9500", "seek 30500"), seeks())
        }

    @Test
    fun doesNothingWhenSwitchedOff() =
        run { player ->
            on = false
            player.load(book())
            player.play()
            engine.time(12_000)
            assertTrue(seeks().isEmpty())
            assertEquals(12_000, player.state.value.positionMs)
        }

    @Test
    fun doesNothingWithoutAWaveform() =
        run { player ->
            wave = null
            player.load(book())
            player.play()
            engine.time(12_000)
            assertTrue(seeks().isEmpty())
        }

    @Test
    fun followsTheSettingAsItChanges() =
        run { player ->
            on = false
            player.load(book())
            player.play()
            engine.time(11_500)
            on = true
            engine.time(12_000)
            assertEquals(listOf("seek 19500"), seeks())
        }

    @Test
    fun neverJumpsOverAChapterBoundary() =
        run { player ->
            files = listOf(AudioFile("/b/1.mp3", 15_000), AudioFile("/b/2.mp3", 15_000))
            player.load(book())
            player.play()
            engine.time(11_000)
            assertEquals(15_000, player.state.value.positionMs)
            assertEquals("start /b/2.mp3 @0", engine.calls.last { it.startsWith("start") })
        }

    @Test
    fun aSilenceToTheEndOfTheBookIsLeftAlone() =
        run { player ->
            wave = Waveform(ByteArray(30) { if (it >= 20) 2 else 100 })
            player.load(book())
            player.play()
            engine.time(23_000)
            assertTrue(seeks().isEmpty())
        }

    @Test
    fun aUserSeekIntoASilenceStillGetsSkippedFromThere() =
        run { player ->
            player.load(book())
            player.play()
            engine.time(11_200)
            player.seekTo(12_000)
            engine.time(12_300)
            assertEquals(19_500, player.state.value.positionMs)
        }

    @Test
    fun nothingIsSkippedWhilePaused() =
        run { player ->
            player.load(book())
            player.play()
            engine.time(9_000)
            player.pause()
            engine.time(12_000)
            assertTrue(seeks().isEmpty())
        }
}
