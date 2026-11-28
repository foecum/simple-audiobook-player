package voice.desktop.syncfile

/** Rules for the `state.lock` file guarding `state.json` writes (AGENTS.md §6). */
public object LockfilePolicy {
    public const val FILE_NAME: String = "state.lock"
    public const val STALE_AFTER_MS: Long = 60_000

    /** A lock created at [createdAtMs] may be broken once it is older than the stale limit. */
    public fun isStale(
        createdAtMs: Long,
        nowMs: Long,
    ): Boolean = nowMs - createdAtMs > STALE_AFTER_MS
}
