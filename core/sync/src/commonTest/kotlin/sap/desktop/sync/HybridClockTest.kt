package sap.desktop.sync

import sap.desktop.database.Clock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HybridClockTest {
    private var system = 1_000L
    private val clock = HybridClock(Clock { system })

    @Test
    fun followsTheSystemClockWhenItMoves() {
        assertEquals(1_000, clock.nowMs())
        system = 5_000
        assertEquals(5_000, clock.nowMs())
    }

    @Test
    fun neverReadsTwiceTheSameOrGoesBackwards() {
        val readings = List(5) { clock.nowMs() }
        assertEquals(readings.sorted().distinct(), readings)
        system = 10
        assertTrue(clock.nowMs() > readings.last())
    }

    @Test
    fun staysAheadOfStampsSeenFromOtherDevices() {
        clock.observe(90_000)
        assertEquals(90_001, clock.nowMs())
    }

    @Test
    fun observingSomethingOlderChangesNothing() {
        system = 50_000
        clock.nowMs()
        clock.observe(10)
        assertEquals(50_001, clock.nowMs())
    }
}
