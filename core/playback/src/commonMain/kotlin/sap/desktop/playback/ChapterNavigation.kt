package sap.desktop.playback

import sap.desktop.model.Chapter

/** Finding your way around a list of chapters in book-wide milliseconds. */
public object ChapterNavigation {
    /** More than this far into a chapter, "previous" restarts it instead of leaving it. */
    public const val RESTART_THRESHOLD_MS: Long = 3_000

    /** Index of the chapter holding [positionMs], or -1 if there are no chapters. */
    public fun indexAt(
        chapters: List<Chapter>,
        positionMs: Long,
    ): Int =
        chapters.indexOfLast { it.startMs <= positionMs }.let {
            if (it < 0 &&
                chapters.isNotEmpty()
            ) {
                0
            } else {
                it
            }
        }

    /** Where the chapter holding [positionMs] ends: the next chapter's start, or [totalMs]. */
    public fun endOf(
        chapters: List<Chapter>,
        totalMs: Long,
        positionMs: Long,
    ): Long {
        val index = indexAt(chapters, positionMs)
        return chapters.getOrNull(index + 1)?.startMs ?: totalMs
    }

    /** The chapter after the one holding [positionMs], or null in the last chapter. */
    public fun next(
        chapters: List<Chapter>,
        positionMs: Long,
    ): Chapter? = chapters.getOrNull(indexAt(chapters, positionMs) + 1)

    /**
     * Where "previous chapter" goes: the start of the current chapter when you are more than
     * [restartThresholdMs] into it (or it is the first), otherwise the chapter before it.
     */
    public fun previous(
        chapters: List<Chapter>,
        positionMs: Long,
        restartThresholdMs: Long = RESTART_THRESHOLD_MS,
    ): Chapter? {
        val index = indexAt(chapters, positionMs)
        if (index < 0) return null
        val current = chapters[index]
        val restart = index == 0 || positionMs - current.startMs > restartThresholdMs
        return if (restart) current else chapters[index - 1]
    }

    /**
     * The chapter start passed when playback moves from [fromMs] to [toMs] (after [fromMs],
     * up to and including [toMs]), or null. The first chapter's start is never a boundary.
     */
    public fun boundaryBetween(
        chapters: List<Chapter>,
        fromMs: Long,
        toMs: Long,
    ): Long? = chapters.drop(1).firstOrNull { it.startMs > fromMs && it.startMs <= toMs }?.startMs
}
