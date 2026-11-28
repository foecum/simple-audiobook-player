package sap.desktop.library

import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.Path

data class Tags(
    val album: String? = null,
    val title: String? = null,
    val artist: String? = null,
    val albumArtist: String? = null,
)

/** Silent audio generated on the fly, so no binary fixtures are committed. */
object AudioFixtures {
    private const val FRAME_BYTES = 417 // MPEG-1 Layer III, 128 kbit/s, 44.1 kHz
    const val FRAME_MS = 26.12

    /** About 2.6 s of silence per 100 frames, optionally tagged. */
    fun mp3(
        path: Path,
        frames: Int = 100,
        tags: Tags = Tags(),
    ): Path {
        val frame = ByteArray(FRAME_BYTES)
        frame[0] = 0xFF.toByte()
        frame[1] = 0xFB.toByte()
        frame[2] = 0x90.toByte()
        Files.createDirectories(path.parent)
        Files.write(
            path,
            ByteArrayOutputStream()
                .also { out ->
                    repeat(frames) { out.write(frame) }
                }.toByteArray(),
        )
        val fields =
            listOf(
                FieldKey.ALBUM to tags.album,
                FieldKey.TITLE to tags.title,
                FieldKey.ARTIST to tags.artist,
                FieldKey.ALBUM_ARTIST to tags.albumArtist,
            ).filter { it.second != null }
        if (fields.isNotEmpty()) {
            val file = AudioFileIO.read(path.toFile())
            val tag = file.tagOrCreateAndSetDefault
            fields.forEach { (key, value) -> tag.setField(key, value) }
            file.commit()
        }
        return path
    }

    /** One second of 8 kHz mono 8-bit silence. */
    fun wav(path: Path): Path {
        val data = ByteArray(8000) { 0x80.toByte() }
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray()).putInt(36 + data.size).put("WAVEfmt ".toByteArray())
        header
            .putInt(16)
            .putShort(1)
            .putShort(1)
            .putInt(8000)
            .putInt(8000)
            .putShort(1)
            .putShort(8)
        header.put("data".toByteArray()).putInt(data.size)
        Files.createDirectories(path.parent)
        Files.write(path, header.array() + data)
        return path
    }

    fun corrupt(path: Path): Path {
        Files.createDirectories(path.parent)
        Files.write(path, ByteArray(64) { 0x41 })
        return path
    }
}
