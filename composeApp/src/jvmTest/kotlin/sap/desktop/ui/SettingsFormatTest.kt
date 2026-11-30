package sap.desktop.ui

import sap.desktop.ui.player.snapSpeed
import sap.desktop.ui.settings.boostLabel
import sap.desktop.ui.settings.formatSpan
import sap.desktop.ui.settings.rewindLabel
import sap.desktop.ui.settings.thresholdLabel
import kotlin.test.Test
import kotlin.test.assertEquals

class SettingsFormatTest {
    @Test
    fun spansReadNaturally() {
        assertEquals("0 s", formatSpan(0))
        assertEquals("15 s", formatSpan(15_000))
        assertEquals("2 min", formatSpan(120_000))
        assertEquals("1 min 30 s", formatSpan(90_000))
        assertEquals("0 s", formatSpan(-5))
    }

    @Test
    fun zeroMeansOffOrAnyPause() {
        assertEquals("Off", rewindLabel(0))
        assertEquals("15 s", rewindLabel(15_000))
        assertEquals("Any pause", thresholdLabel(0))
        assertEquals("5 min", thresholdLabel(300_000))
    }

    @Test
    fun boostShowsDecibels() {
        assertEquals("Off", boostLabel(0f))
        assertEquals("+3 dB", boostLabel(3f))
        assertEquals("+3.5 dB", boostLabel(3.5f))
    }

    @Test
    fun speedsSnapToStepsAndStayInRange() {
        assertEquals(1.25f, snapSpeed(1.26f))
        assertEquals(0.5f, snapSpeed(0.1f))
        assertEquals(3.0f, snapSpeed(9f))
    }
}
