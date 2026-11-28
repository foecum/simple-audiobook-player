package voice.desktop.sync

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MergeRulesTest {
    @Test
    fun newerWrites() {
        assertTrue(MergeRules.aWins(2, "b", 1, "a"))
        assertFalse(MergeRules.aWins(1, "a", 2, "b"))
    }

    @Test
    fun tieGoesToSmallerDeviceId() {
        assertTrue(MergeRules.aWins(5, "a", 5, "b"))
        assertFalse(MergeRules.aWins(5, "b", 5, "a"))
    }

    @Test
    fun progressWindowIsInclusiveAtSixtySeconds() {
        assertTrue(MergeRules.progressWithinWindow(0, 60_000))
        assertFalse(MergeRules.progressWithinWindow(0, 60_001))
    }
}
