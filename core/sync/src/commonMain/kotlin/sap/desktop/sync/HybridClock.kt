package sap.desktop.sync

import sap.desktop.database.Clock
import kotlin.jvm.Synchronized

/**
 * The clock every write stamps `updatedAt` with. It never reads less than the system clock, and
 * never less than anything it has been told about with [observe] (the stamps of rows taken from
 * other devices) plus one. So a local write is always newer than the row it replaces and than
 * everything this device has already pushed, even when this device's own clock runs behind
 * another's. Without that, an edit could be stamped older than the push position and never be
 * sent, and two devices would stay different forever.
 */
public class HybridClock(
    private val system: Clock = Clock.System,
) : Clock {
    private var last = 0L

    @Synchronized
    override fun nowMs(): Long {
        last = maxOf(system.nowMs(), last + 1)
        return last
    }

    /** Never read less than [stampMs] + 1 from now on. */
    @Synchronized
    public fun observe(stampMs: Long) {
        last = maxOf(last, stampMs)
    }
}
