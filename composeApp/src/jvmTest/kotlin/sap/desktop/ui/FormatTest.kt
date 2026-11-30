package sap.desktop.ui

import kotlin.test.Test
import kotlin.test.assertEquals

class FormatTest {
    @Test
    fun formatsMinutesAndSeconds() {
        assertEquals("0:00", formatTime(0))
        assertEquals("1:05", formatTime(65_900))
        assertEquals("59:59", formatTime(3_599_000))
    }

    @Test
    fun formatsHoursFromOneHour() {
        assertEquals("1:00:00", formatTime(3_600_000))
        assertEquals("10:02:03", formatTime(36_123_000))
    }

    @Test
    fun negativeIsZero() {
        assertEquals("0:00", formatTime(-5))
    }
}

class SpeedFormatTest {
    @Test
    fun wholeSpeedsHaveNoDecimals() {
        assertEquals("1×", formatSpeed(1.0f))
        assertEquals("2×", formatSpeed(2.0f))
        assertEquals("3×", formatSpeed(3.0f))
    }

    @Test
    fun otherSpeedsShowTheirDecimals() {
        assertEquals("1.5×", formatSpeed(1.5f))
        assertEquals("1.25×", formatSpeed(1.25f))
        assertEquals("0.75×", formatSpeed(0.75f))
        assertEquals("0.5×", formatSpeed(0.5f))
        assertEquals("1.05×", formatSpeed(1.05f))
    }
}
