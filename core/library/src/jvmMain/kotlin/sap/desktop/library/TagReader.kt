package sap.desktop.library

import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.Tag
import java.nio.file.Path
import java.util.logging.Level
import java.util.logging.Logger

/** Tags and duration of one audio file. */
internal data class TagInfo(
    val album: String?,
    val title: String?,
    val artist: String?,
    val albumArtist: String?,
    val durationMs: Long,
)

/** The file could not be parsed as audio. */
internal class UnreadableAudioException(
    path: Path,
    cause: Throwable,
) : Exception("Cannot read audio file $path: ${cause.message}", cause)

/** Thin wrapper over jaudiotagger so the rest of the code never touches it. */
internal object TagReader {
    init {
        // jaudiotagger logs every oddity at INFO; failures are reported through our own API.
        Logger.getLogger("org.jaudiotagger").level = Level.OFF
    }

    // jaudiotagger throws many checked and unchecked types on malformed files; none is fatal.
    @Suppress("TooGenericExceptionCaught")
    fun read(path: Path): TagInfo {
        try {
            val file = AudioFileIO.read(path.toFile())
            val tag: Tag? = file.tag
            return TagInfo(
                album = tag.first(FieldKey.ALBUM),
                title = tag.first(FieldKey.TITLE),
                artist = tag.first(FieldKey.ARTIST),
                albumArtist = tag.first(FieldKey.ALBUM_ARTIST),
                durationMs = (file.audioHeader.preciseTrackLength * MS_PER_SECOND).toLong(),
            )
        } catch (e: Exception) {
            throw UnreadableAudioException(path, e)
        }
    }

    private fun Tag?.first(key: FieldKey): String? =
        this?.getFirst(key)?.trim()?.takeIf { it.isNotEmpty() }

    private const val MS_PER_SECOND = 1000.0
}
