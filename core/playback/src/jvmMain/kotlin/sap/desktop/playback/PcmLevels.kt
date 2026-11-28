package sap.desktop.playback

import java.io.InputStream
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Turns raw 16-bit little-endian mono PCM into one loudness level per second. */
internal object PcmLevels {
    private const val FULL_SCALE = 32_768.0
    private const val LEVEL_MAX = 255.0
    private const val BUFFER = 64 * 1024
    private const val BYTE_MASK = 0xFF
    private const val BITS_PER_BYTE = 8

    /** Level for a loudness from 0 (silence) to 1 (full scale): `sqrt(rms) * 255`. */
    fun level(rms: Double): Byte = (sqrt(rms.coerceIn(0.0, 1.0)) * LEVEL_MAX).roundToInt().toByte()

    /**
     * One level per [samplesPerSecond] samples of [input], plus one for a final part-second.
     * Reads to the end of the stream.
     */
    fun fromStream(
        input: InputStream,
        samplesPerSecond: Int,
    ): ByteArray {
        val levels = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(BUFFER)
        var sumSquares = 0.0
        var counted = 0
        var carry = -1
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            for (i in 0 until read) {
                val byte = buffer[i].toInt()
                if (carry < 0) {
                    carry = byte and BYTE_MASK
                    continue
                }
                val sample = ((byte shl BITS_PER_BYTE) or carry).toShort().toDouble() / FULL_SCALE
                carry = -1
                sumSquares += sample * sample
                counted++
                if (counted == samplesPerSecond) {
                    levels.write(level(sqrt(sumSquares / counted)).toInt())
                    sumSquares = 0.0
                    counted = 0
                }
            }
        }
        if (counted > 0) levels.write(level(sqrt(sumSquares / counted)).toInt())
        return levels.toByteArray()
    }

    /** [levels] cut or padded with silence to exactly [length] entries. */
    fun fit(
        levels: ByteArray,
        length: Int,
    ): ByteArray = levels.copyOf(length)
}
