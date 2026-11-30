package sap.desktop.playback

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class VolumeBoostTest {
    @Test
    fun noBoostIsNormalVolume() {
        assertEquals(100, volumeForBoost(0f))
    }

    @Test
    fun threeDecibelsIsAboutFortyOnePercentLouder() {
        assertEquals(141, volumeForBoost(3f))
    }

    @Test
    fun sixDecibelsDoublesTheVolume() {
        assertEquals(200, volumeForBoost(6f))
    }

    @Test
    fun boostIsNeverBeyondTheMaximumOrBelowNormal() {
        assertEquals(200, volumeForBoost(20f))
        assertEquals(100, volumeForBoost(-5f))
    }

    @Test
    fun eachStepIsLouderThanTheLast() {
        val steps = (0..6).map { volumeForBoost(it.toFloat()) }
        assertEquals(steps.sorted(), steps)
        assertTrue(steps.toSet().size == steps.size)
    }
}
