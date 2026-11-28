package sap.desktop.playback

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.nio.file.Files
import java.nio.file.Path

/**
 * Writes a tiny but real `.m4b`: an MP4 file with one silent QuickTime PCM audio track (8 kHz,
 * mono, 16 bit) and a Nero `chpl` chapter list. No encoder is needed, and LibVLC plays it.
 */
object M4bFixture {
    private const val RATE = 8_000
    private const val BYTES_PER_SAMPLE = 2
    private const val NERO_UNITS_PER_MS = 10_000L

    /** [chapters] are title to start time in milliseconds. */
    fun write(
        path: Path,
        seconds: Int,
        chapters: List<Pair<String, Long>>,
    ): Path {
        val samples = RATE * seconds
        val audio = ByteArray(samples * BYTES_PER_SAMPLE)
        val ftyp =
            box(
                "ftyp",
                bytes {
                    it.writeBytes("M4B ")
                    it.writeInt(0)
                    it.writeBytes("M4B mp42isom")
                },
            )

        fun moov(dataOffset: Int) =
            box(
                "moov",
                mvhd(seconds) + trak(seconds, samples, dataOffset) + udta(chapters),
            )
        val dataOffset = ftyp.size + moov(0).size + 8
        Files.createDirectories(path.parent)
        Files.write(path, ftyp + moov(dataOffset) + box("mdat", audio))
        return path
    }

    private fun mvhd(seconds: Int) =
        box(
            "mvhd",
            bytes {
                it.writeInt(0)
                it.writeInt(0)
                it.writeInt(0)
                it.writeInt(RATE)
                it.writeInt(RATE * seconds)
                it.writeInt(0x00010000)
                it.writeShort(0x0100)
                it.write(ByteArray(10))
                matrix(it)
                it.write(ByteArray(24))
                it.writeInt(2)
            },
        )

    private fun matrix(out: DataOutputStream) {
        listOf(0x00010000, 0, 0, 0, 0x00010000, 0, 0, 0, 0x40000000).forEach { out.writeInt(it) }
    }

    private fun trak(
        seconds: Int,
        samples: Int,
        dataOffset: Int,
    ): ByteArray =
        box(
            "trak",
            tkhd(seconds) + box("mdia", mdhd(samples) + hdlr() + minf(samples, dataOffset)),
        )

    private fun tkhd(seconds: Int) =
        box(
            "tkhd",
            bytes {
                it.writeInt(0x00000007)
                it.writeInt(0)
                it.writeInt(0)
                it.writeInt(1)
                it.writeInt(0)
                it.writeInt(RATE * seconds)
                it.write(ByteArray(8))
                it.writeShort(0)
                it.writeShort(0)
                it.writeShort(0x0100)
                it.writeShort(0)
                matrix(it)
                it.writeInt(0)
                it.writeInt(0)
            },
        )

    private fun mdhd(samples: Int) =
        box(
            "mdhd",
            bytes {
                it.writeInt(0)
                it.writeInt(0)
                it.writeInt(0)
                it.writeInt(RATE)
                it.writeInt(samples)
                it.writeShort(0x55C4)
                it.writeShort(0)
            },
        )

    private fun hdlr() =
        box(
            "hdlr",
            bytes {
                it.writeInt(0)
                it.writeInt(0)
                it.writeBytes("soun")
                it.write(ByteArray(12))
                it.writeByte(0)
            },
        )

    private fun minf(
        samples: Int,
        dataOffset: Int,
    ): ByteArray {
        val smhd =
            box(
                "smhd",
                bytes {
                    it.writeInt(0)
                    it.writeInt(0)
                },
            )
        val url = box("url ", bytes { it.writeInt(1) })
        val dref =
            box(
                "dref",
                bytes {
                    it.writeInt(0)
                    it.writeInt(1)
                    it.write(url)
                },
            )
        return box("minf", smhd + box("dinf", dref) + stbl(samples, dataOffset))
    }

    private fun stbl(
        samples: Int,
        dataOffset: Int,
    ): ByteArray {
        val stsd =
            box(
                "stsd",
                bytes {
                    it.writeInt(0)
                    it.writeInt(1)
                    it.write(pcmEntry())
                },
            )
        val stts =
            box(
                "stts",
                bytes {
                    it.writeInt(0)
                    it.writeInt(1)
                    it.writeInt(samples)
                    it.writeInt(1)
                },
            )
        val stsc =
            box(
                "stsc",
                bytes {
                    it.writeInt(0)
                    it.writeInt(1)
                    it.writeInt(1)
                    it.writeInt(samples)
                    it.writeInt(1)
                },
            )
        val stsz =
            box(
                "stsz",
                bytes {
                    it.writeInt(0)
                    it.writeInt(BYTES_PER_SAMPLE)
                    it.writeInt(samples)
                },
            )
        val stco =
            box(
                "stco",
                bytes {
                    it.writeInt(0)
                    it.writeInt(1)
                    it.writeInt(dataOffset)
                },
            )
        return box("stbl", stsd + stts + stsc + stsz + stco)
    }

    /** A QuickTime "sowt" sample entry: signed 16-bit little-endian PCM. */
    private fun pcmEntry() =
        box(
            "sowt",
            bytes {
                it.write(ByteArray(6))
                it.writeShort(1)
                it.writeShort(0)
                it.writeShort(0)
                it.writeInt(0)
                it.writeShort(1)
                it.writeShort(BYTES_PER_SAMPLE * 8)
                it.writeShort(0)
                it.writeShort(0)
                it.writeInt(RATE shl 16)
            },
        )

    private fun udta(chapters: List<Pair<String, Long>>) =
        box(
            "udta",
            box(
                "chpl",
                bytes {
                    it.writeInt(0x01000000)
                    it.writeInt(0)
                    it.writeByte(chapters.size)
                    chapters.forEach { (title, startMs) ->
                        it.writeLong(startMs * NERO_UNITS_PER_MS)
                        val text = title.toByteArray()
                        it.writeByte(text.size)
                        it.write(text)
                    }
                },
            ),
        )

    private fun box(
        type: String,
        body: ByteArray,
    ) = bytes {
        it.writeInt(8 + body.size)
        it.writeBytes(type)
        it.write(body)
    }

    private fun bytes(write: (DataOutputStream) -> Unit): ByteArray {
        val buffer = ByteArrayOutputStream()
        DataOutputStream(buffer).use(write)
        return buffer.toByteArray()
    }
}
