package sap.desktop.playback

import kotlinx.coroutines.flow.StateFlow
import sap.desktop.model.Book

/** What the player is doing right now. */
public data class PlayerState(
    val state: PlaybackState = PlaybackState.IDLE,
    /** The loaded book, or null while nothing is loaded. */
    val bookId: String? = null,
    val positionMs: Long = 0,
    /** Null when the book's length is unknown. */
    val durationMs: Long? = null,
    /** Why the book cannot be played, or null. Shown to the user as is. */
    val error: String? = null,
)

/**
 * Plays one book at a time. Implementations follow the state machine in AGENTS.md §7 and
 * publish every change through [state]; callers never poll.
 */
public interface Player : AutoCloseable {
    public val state: StateFlow<PlayerState>

    /** Loads [book] paused at [startMs], replacing whatever was loaded. Does not start playing. */
    public suspend fun load(
        book: Book,
        startMs: Long = 0,
    )

    /** Starts or resumes playback. Does nothing while no book is loaded. */
    public fun play()

    /** Pauses playback. Does nothing unless playing. */
    public fun pause()

    /** Moves to [positionMs], clamped to the book. Keeps the current play/pause state. */
    public fun seekTo(positionMs: Long)
}
