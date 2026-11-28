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
