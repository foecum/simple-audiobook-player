package sap.desktop.playback

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WaveformTest {
    private fun wave(vararg levels: Int) = Waveform(ByteArray(levels.size) { levels[it].toByte() })

    @Test
    fun anEmptyWaveformGivesThinBars() {
        val bars = Waveform(ByteArray(0)).bars(5)
        assertEquals(5, bars.size)
        assertTrue(bars.all { it == Waveform.MIN_HEIGHT })
    }

    @Test
    fun noBarsWereAskedFor() {
        assertEquals(0, wave(10, 20).bars(0).size)
        assertEquals(0, wave(10, 20).bars(-3).size)
    }

    @Test
    fun eachBarIsTheLoudestSecondItCovers() {
        val bars = wave(10, 200, 10, 10, 10, 10, 10, 10).bars(2)
        assertTrue(bars[0] > bars[1], "the first half holds the loud second")
    }

    @Test
    fun theLoudPartsReachNearTheTopWhateverTheOverallVolume() {
        val quiet = wave(*IntArray(100) { 20 + it % 5 }).bars(10)
        val loud = wave(*IntArray(100) { 200 + it % 5 }).bars(10)
        assertTrue(quiet.max() > 0.85f, "quiet book: ${quiet.max()}")
        assertTrue(loud.max() > 0.85f, "loud book: ${loud.max()}")
        assertTrue(quiet.max() <= 1f && loud.max() <= 1f)
    }

    @Test
    fun silenceStillShowsAThinLine() {
        val bars = wave(*IntArray(50) { if (it < 25) 200 else 0 }).bars(10)
        assertEquals(Waveform.MIN_HEIGHT, bars.last())
        assertTrue(bars.first() > 0.5f)
    }

    @Test
    fun moreBarsThanSecondsRepeatsTheSecondsAcrossBars() {
        val bars = wave(255, 0).bars(8)
        assertEquals(8, bars.size)
        assertTrue(bars.take(4).all { it > 0.5f })
        assertTrue(bars.drop(4).all { it == Waveform.MIN_HEIGHT })
    }

    @Test
    fun theShapeIsTheSameAtAnyBarCount() {
        val levels = IntArray(600) { (it / 3) % 255 }
        val wave = wave(*levels)
        val coarse = wave.bars(20)
        val fine = wave.bars(200)
        val coarsePeak = coarse.toList().indexOf(coarse.max())
        val finePeak = fine.toList().indexOf(fine.max()) / 10
        assertTrue(kotlin.math.abs(coarsePeak - finePeak) <= 1, "$coarsePeak vs $finePeak")
    }

    @Test
    fun levelsAboveTheByteRangeReadAsUnsigned() {
        val bars = Waveform(byteArrayOf(0xF0.toByte(), 0x10)).bars(2)
        assertTrue(bars[0] > bars[1])
    }

    @Test
    fun equalWaveformsAreEqual() {
        assertEquals(wave(1, 2, 3), wave(1, 2, 3))
        assertEquals(wave(1, 2, 3).hashCode(), wave(1, 2, 3).hashCode())
    }
}
