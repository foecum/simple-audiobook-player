package sap.desktop.ui

import sap.desktop.ui.waveform.playedBars
import kotlin.test.Test
import kotlin.test.assertEquals

class WaveformViewTest {
    @Test
    fun noneOfTheBarsAreHeardAtTheStart() {
        assertEquals(0, playedBars(100, 0f))
    }

    @Test
    fun allOfThemAtTheEnd() {
        assertEquals(100, playedBars(100, 1f))
    }

    @Test
    fun aProportionInBetween() {
        assertEquals(43, playedBars(100, 0.43f))
        assertEquals(51, playedBars(101, 0.5f))
    }

    @Test
    fun outOfRangeProgressIsClamped() {
        assertEquals(0, playedBars(100, -1f))
        assertEquals(100, playedBars(100, 7f))
    }

    @Test
    fun noBarsMeansNoneHeard() {
        assertEquals(0, playedBars(0, 0.5f))
    }
}
