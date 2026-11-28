package voice.desktop.syncfile

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LockfilePolicyTest {
    @Test
    fun freshLockIsNotStale() {
        assertFalse(LockfilePolicy.isStale(createdAtMs = 0, nowMs = 60_000))
    }

    @Test
    fun oldLockIsStale() {
        assertTrue(LockfilePolicy.isStale(createdAtMs = 0, nowMs = 60_001))
    }
}
