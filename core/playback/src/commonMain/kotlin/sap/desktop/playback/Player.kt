package sap.desktop.playback

import kotlinx.coroutines.flow.StateFlow
import sap.desktop.model.Book
import sap.desktop.model.Chapter

/** What the player is doing right now. */
public data class PlayerState(
    val state: PlaybackState = PlaybackState.IDLE,
    /** The loaded book, or null while nothing is loaded. */
    val bookId: String? = null,
    val positionMs: Long = 0,
    /** Null when the book's length is unknown. */
    val durationMs: Long? = null,
    /** Playback speed, 1.0 being normal. */
    val speed: Float = 1.0f,
    /** Why the book cannot be played, or null. Shown to the user as is. */
    val error: String? = null,
)

/**
 * Plays one book at a time. Implementations follow the state machine in AGENTS.md §7 and
 * publish every change through [state]; callers never poll.
 */
public interface Player : AutoCloseable {
    public val state: StateFlow<PlayerState>

    /**
     * The loaded book's chapters in book-wide milliseconds, in order. Empty until loaded. May be
     * republished a little after loading once chapters embedded in a file have been read.
     */
    public val chapters: StateFlow<List<Chapter>>

    /** Loads [book] paused at [startMs], replacing whatever was loaded. Does not start playing. */
    public suspend fun load(
        book: Book,
        startMs: Long = 0,
    )

    /** Starts or resumes playback. Does nothing while no book is loaded. */
    public fun play()

    /** Pauses playback. Does nothing unless playing. */
    public fun pause()

    /**
     * Fades the volume to silence over [durationMs], then pauses (the sleep timer's ending).
     * The state is `FADING` meanwhile; the position keeps moving and is not changed by the fade.
     * Pausing or playing during the fade ends it. Does nothing unless playing.
     */
    public fun fadeOutAndPause(durationMs: Long = DEFAULT_FADE_MS)

    /** Sets the playback speed, clamped to [MIN_SPEED]..[MAX_SPEED]. Positions are book time. */
    public fun setSpeed(speed: Float)

    /** Amplifies the audio by [db] decibels, from 0 up to [MAX_BOOST_DB]. */
    public fun setVolumeBoost(db: Float)

    /** Moves to [positionMs], clamped to the book. Keeps the current play/pause state. */
    public fun seekTo(positionMs: Long)

    /**
     * The loaded book now goes by [to] instead of [from] (sync found the same book on another
     * device under a smaller id). Playback carries on untouched. Does nothing for another book.
     */
    public fun renameBook(
        from: String,
        to: String,
    )
}

/** Length of the sleep timer's fade-out (AGENTS.md §7). */
public const val DEFAULT_FADE_MS: Long = 5_000
