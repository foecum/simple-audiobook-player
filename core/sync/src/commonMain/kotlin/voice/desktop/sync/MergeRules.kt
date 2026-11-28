package voice.desktop.sync

/** Pure conflict-resolution helpers (AGENTS.md §6). */
public object MergeRules {
    /** Progress from two devices both this recent is merged by max position. */
    public const val PROGRESS_WINDOW_MS: Long = 60_000

    /**
     * Last-write-wins on [aUpdatedAt] vs [bUpdatedAt]. On an exact tie the lexicographically
     * smaller device id wins. Returns true when side A wins.
     */
    public fun aWins(
        aUpdatedAt: Long,
        aDeviceId: String,
        bUpdatedAt: Long,
        bDeviceId: String,
    ): Boolean =
        when {
            aUpdatedAt != bUpdatedAt -> aUpdatedAt > bUpdatedAt
            else -> aDeviceId < bDeviceId
        }

    /** True when both progress timestamps are within [PROGRESS_WINDOW_MS] of each other. */
    public fun progressWithinWindow(
        aUpdatedAt: Long,
        bUpdatedAt: Long,
    ): Boolean = kotlin.math.abs(aUpdatedAt - bUpdatedAt) <= PROGRESS_WINDOW_MS
}
