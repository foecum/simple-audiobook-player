package sap.desktop.playback

/**
 * Finds long silences in a book's [Waveform] so playback can jump over them. Best effort: the
 * waveform has one level per second, so only pauses of [MIN_RUN_SECONDS] or more are recognised,
 * and a jump never lands later than half a second before the sound resumes.
 */
internal object SilenceSkipper {
    /** A level at or below this counts as silence (about −65 dBFS). */
    const val SILENT_LEVEL = 6

    /** Shorter pauses are left alone. */
    const val MIN_RUN_SECONDS = 3

    /** How much of a silence is still played before skipping begins. */
    const val KEEP_BEFORE_MS = 1_000L

    /** How long before the sound resumes a skip lands. */
    const val KEEP_AFTER_MS = 500L

    /** Jumps shorter than this are not worth making. */
    const val MIN_GAIN_MS = 500L

    private const val MS_PER_SECOND = 1_000L
    private const val BYTE_MASK = 0xFF

    /**
     * Where to jump to from [positionMs] if it is inside a long silence, otherwise null. A jump
     * stops at [limitMs] (the next chapter, say) and is never made over a silence that runs to the
     * end of the book.
     */
    fun jumpTarget(
        waveform: Waveform,
        positionMs: Long,
        limitMs: Long,
    ): Long? {
        val levels = waveform.levels
        val second = (positionMs / MS_PER_SECOND).toInt()
        if (second !in levels.indices || !silent(levels, second)) return null
        var start = second
        while (start > 0 && silent(levels, start - 1)) start--
        var end = second
        while (end < levels.size && silent(levels, end)) end++
        val longEnough = end - start >= MIN_RUN_SECONDS && end < levels.size
        val skipping = positionMs >= start * MS_PER_SECOND + KEEP_BEFORE_MS
        val target = minOf(end * MS_PER_SECOND - KEEP_AFTER_MS, limitMs)
        return target.takeIf { longEnough && skipping && it - positionMs >= MIN_GAIN_MS }
    }

    private fun silent(
        levels: ByteArray,
        index: Int,
    ): Boolean = (levels[index].toInt() and BYTE_MASK) <= SILENT_LEVEL
}
