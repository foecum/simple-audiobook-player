package sap.desktop.playback

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SilenceSkipperTest {
    /** One level per character: `L` is loud, `s` is silent. */
    private fun wave(pattern: String) =
        Waveform(
            ByteArray(pattern.length) {
                if (pattern[it] ==
                    'L'
                ) {
                    100
                } else {
                    2
                }
            },
        )

    private fun target(
        pattern: String,
        positionMs: Long,
        limitMs: Long = 1_000_000,
    ) = SilenceSkipper.jumpTarget(wave(pattern), positionMs, limitMs)

    private val twentySeconds = "LLLLLLLLLLsssssLLLLL"

    @Test
    fun nothingToSkipInLoudAudio() {
        assertNull(target(twentySeconds, 5_000))
    }

    @Test
    fun theStartOfASilenceIsPlayedBeforeSkipping() {
        assertNull(target(twentySeconds, 10_000))
        assertNull(target(twentySeconds, 10_900))
    }

    @Test
    fun afterAMomentOfSilenceItJumpsToJustBeforeTheSoundReturns() {
        assertEquals(14_500, target(twentySeconds, 11_000))
        assertEquals(14_500, target(twentySeconds, 12_300))
    }

    @Test
    fun itDoesNotJumpWhenAlmostThere() {
        assertEquals(14_500, target(twentySeconds, 13_900))
        assertNull(target(twentySeconds, 14_100))
        assertNull(target(twentySeconds, 14_800))
    }

    @Test
    fun aTwoSecondPauseIsLeftAlone() {
        assertNull(target("LLLLssLLLL", 5_000))
        assertNull(target("LLLLssLLLL", 4_900))
    }

    @Test
    fun aThreeSecondPauseIsSkipped() {
        assertEquals(6_500, target("LLLLsssLLLL", 5_100))
    }

    @Test
    fun aJumpStopsAtTheLimit() {
        assertEquals(13_000, target(twentySeconds, 11_000, limitMs = 13_000))
    }

    @Test
    fun aSilenceRunningToTheEndOfTheBookIsNotSkipped() {
        assertNull(target("LLLLLsssssss", 8_000))
    }

    @Test
    fun aPositionOutsideTheWaveformIsIgnored() {
        assertNull(target(twentySeconds, 99_000))
        assertNull(target(twentySeconds, -5))
    }

    @Test
    fun anEmptyWaveformGivesNothing() {
        assertNull(SilenceSkipper.jumpTarget(Waveform(ByteArray(0)), 1_000, 10_000))
    }

    @Test
    fun theThresholdIsTheLoudestLevelStillCountedAsSilent() {
        val levels = ByteArray(12) { if (it in 3..8) SilenceSkipper.SILENT_LEVEL.toByte() else 100 }
        assertEquals(8_500, SilenceSkipper.jumpTarget(Waveform(levels), 5_000, 100_000))
        val justLouder =
            ByteArray(12) {
                if (it in
                    3..8
                ) {
                    (SilenceSkipper.SILENT_LEVEL + 1).toByte()
                } else {
                    100
                }
            }
        assertNull(SilenceSkipper.jumpTarget(Waveform(justLouder), 5_000, 100_000))
    }
}
