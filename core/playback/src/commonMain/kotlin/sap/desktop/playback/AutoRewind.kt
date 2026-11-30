package sap.desktop.playback

import kotlin.time.TimeMark
import kotlin.time.TimeSource

/** After a pause longer than [thresholdMs], resuming goes back by [rewindMs]. */
public data class AutoRewind(
    val thresholdMs: Long,
    val rewindMs: Long,
) {
    public companion object {
        public val DEFAULT: AutoRewind = AutoRewind(thresholdMs = 30_000, rewindMs = 15_000)
    }
}

/**
 * Decides how far to rewind when playback resumes. A pause arms it; resuming consumes it. An
 * explicit position (a seek, a new book) disarms it, so the user's choice is never undone.
 */
internal class AutoRewindPolicy(
    private val timeSource: TimeSource,
    private val settings: () -> AutoRewind,
) {
    private var pausedAt: TimeMark? = null

    fun onPaused() {
        pausedAt = timeSource.markNow()
    }

    fun disarm() {
        pausedAt = null
    }

    /** Milliseconds to go back on resume; zero if the pause was short or nothing is armed. */
    fun takeRewindMs(): Long {
        val mark = pausedAt ?: return 0
        pausedAt = null
        val rule = settings()
        return if (mark.elapsedNow().inWholeMilliseconds > rule.thresholdMs) rule.rewindMs else 0
    }
}

/** The user settings the player consults while playing. Read fresh each time they matter. */
public class PlaybackSettings(
    public val autoRewind: () -> AutoRewind = { AutoRewind.DEFAULT },
    public val stopAtChapterEnd: () -> Boolean = { false },
    /** Whether long silences are skipped. */
    public val skipSilence: () -> Boolean = { false },
    /** The waveform of the loaded book, used to find silences, or null if not known yet. */
    public val waveform: () -> Waveform? = { null },
)
