package sap.desktop.playback

import kotlin.math.max
import kotlin.math.min

/**
 * How loud a book is, one level per second of its timeline. A level is `sqrt(rms) * 255`, where
 * rms is the loudness of that second from 0 to 1; the square root spreads quiet speech over more
 * steps than a straight scale would.
 */
public class Waveform(
    public val levels: ByteArray,
) {
    public val seconds: Int get() = levels.size

    /**
     * [count] bar heights from 0 to 1 covering the whole book: each bar is the loudest second it
     * spans, and the heights are stretched so the loud parts reach near the top whatever the
     * book's overall volume. Silence still gets a thin bar so the shape reads as a wave.
     */
    public fun bars(count: Int): FloatArray {
        if (count <= 0) return FloatArray(0)
        if (levels.isEmpty()) return FloatArray(count) { MIN_HEIGHT }
        val raw = FloatArray(count) { i -> barLevel(i, count) }
        val loud = percentile(raw, LOUD_PERCENTILE).coerceAtLeast(MIN_LOUD)
        return FloatArray(count) { i -> max(MIN_HEIGHT, min(1f, raw[i] / loud * HEADROOM)) }
    }

    private fun barLevel(
        index: Int,
        count: Int,
    ): Float {
        val from = (index.toLong() * levels.size / count).toInt()
        val to = max(from + 1, ((index + 1).toLong() * levels.size / count).toInt())
        var peak = 0
        for (i in from until min(to, levels.size)) peak = max(peak, levels[i].toInt() and BYTE_MASK)
        return peak / LEVEL_MAX
    }

    private fun percentile(
        values: FloatArray,
        fraction: Float,
    ): Float = values.sorted()[((values.size - 1) * fraction).toInt()]

    override fun equals(other: Any?): Boolean =
        other is Waveform && levels.contentEquals(other.levels)

    override fun hashCode(): Int = levels.contentHashCode()

    public companion object {
        /** The least a bar shows, so silence is a thin line, not a gap. */
        public const val MIN_HEIGHT: Float = 0.06f
        private const val LEVEL_MAX = 255f
        private const val BYTE_MASK = 0xFF
        private const val LOUD_PERCENTILE = 0.98f
        private const val MIN_LOUD = 0.05f
        private const val HEADROOM = 0.95f
    }
}
