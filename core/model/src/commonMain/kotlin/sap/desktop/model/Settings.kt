package sap.desktop.model

/**
 * User settings. Fields marked NOT synced are device-local and must be excluded from
 * every sync payload.
 */
public data class Settings(
    /** Absolute path of the library root. NOT synced. */
    val libraryRootPath: String?,
    /** SYNCED. */
    val theme: Theme,
    /** SYNCED. */
    val playbackSpeed: Float,
    /** SYNCED. */
    val autoRewindMs: Long,
    /** SYNCED. */
    val autoRewindThresholdMs: Long,
    /** SYNCED. */
    val skipSilence: Boolean,
    /** SYNCED. */
    val volumeBoostDb: Float,
    /** SYNCED. */
    val stopAtChapterEnd: Boolean,
    /** NOT synced. */
    val syncBackend: SyncBackendType,
    /** NOT synced. */
    val syncPath: String?,
    /** NOT synced, generated once per device. */
    val deviceId: String,
    /** SYNCED. */
    val updatedAt: Long,
    /** SYNCED. */
    val accent: Accent = Accent.PURPLE,
    /** SYNCED. Tints the window background with the playing book's art. */
    val ambientBackground: Boolean = false,
    /** NOT synced. */
    val libraryView: LibraryView = LibraryView.THUMBNAILS,
) {
    public companion object {
        public const val DEFAULT_AUTO_REWIND_MS: Long = 15_000
        public const val DEFAULT_AUTO_REWIND_THRESHOLD_MS: Long = 30_000

        /** Settings for a first launch on a device. */
        public fun default(
            deviceId: String,
            nowMs: Long,
        ): Settings =
            Settings(
                libraryRootPath = null,
                theme = Theme.SYSTEM,
                playbackSpeed = 1.0f,
                autoRewindMs = DEFAULT_AUTO_REWIND_MS,
                autoRewindThresholdMs = DEFAULT_AUTO_REWIND_THRESHOLD_MS,
                skipSilence = false,
                volumeBoostDb = 0.0f,
                stopAtChapterEnd = false,
                syncBackend = SyncBackendType.NONE,
                syncPath = null,
                deviceId = deviceId,
                updatedAt = nowMs,
            )
    }
}
