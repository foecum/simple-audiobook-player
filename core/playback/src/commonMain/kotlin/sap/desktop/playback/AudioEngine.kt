package sap.desktop.playback

import kotlinx.coroutines.flow.Flow
import sap.desktop.model.Book

/** One playable file of a book. */
public data class AudioFile(
    val path: String,
    val durationMs: Long,
    /** The file's title tag, used as its chapter title. */
    val title: String? = null,
)

/** Finds the playable files of a book, in listening order. */
public fun interface BookSource {
    /** @throws BookUnavailableException if the book cannot be played, with a user-facing reason. */
    public suspend fun files(book: Book): List<AudioFile>
}

/** The book's files cannot be found or read. The message is shown to the user. */
public class BookUnavailableException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

/** What an [AudioEngine] reports. [id] is the value [AudioEngine.start] returned. */
public sealed interface EngineEvent {
    public val id: Long

    /** Playback reached [timeMs] within the current file. */
    public data class TimeChanged(
        override val id: Long,
        val timeMs: Long,
    ) : EngineEvent

    /** The file played to its end. */
    public data class Ended(
        override val id: Long,
    ) : EngineEvent

    public data class Failed(
        override val id: Long,
        val message: String,
    ) : EngineEvent
}

/**
 * Plays one file at a time. This is the only part of playback that touches a native library,
 * so everything above it can be tested with a fake.
 */
public interface AudioEngine : AutoCloseable {
    /** Events from the file started last. Collect it before calling [start]. */
    public val events: Flow<EngineEvent>

    /** Starts [path] at [startMs], replacing any current file. Returns the id its events carry. */
    public fun start(
        path: String,
        startMs: Long,
    ): Long

    public fun resume()

    public fun pause()

    public fun seekTo(timeMs: Long)

    /** Sets the playback speed, 1.0 being normal. Pitch is kept natural. */
    public fun setRate(rate: Float)

    /** Sets the output volume, 100 being normal (up to 200). Stays in effect across files. */
    public fun setVolume(percent: Int)

    /** Stops and forgets the current file. */
    public fun stop()
}
