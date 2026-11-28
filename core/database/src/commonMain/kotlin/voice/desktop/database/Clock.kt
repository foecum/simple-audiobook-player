package voice.desktop.database

import kotlin.time.Clock as KotlinClock

/** Source of "now" in unix epoch milliseconds. Injected so tests control `updated_at`. */
public fun interface Clock {
    public fun nowMs(): Long

    public companion object {
        public val System: Clock = Clock { KotlinClock.System.now().toEpochMilliseconds() }
    }
}
