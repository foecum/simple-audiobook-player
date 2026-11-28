package voice.desktop.model

/** An audiobook. [folderPath] and [coverPath] are relative so they sync across devices. */
public data class Book(
    /** Stable UUID, survives moves across devices. */
    val id: String,
    /** Relative to the device's library root. */
    val folderPath: String,
    val title: String,
    val author: String?,
    /** Relative to the book folder. */
    val coverPath: String?,
    val durationMs: Long?,
    /** Unix epoch ms. */
    val addedAt: Long,
    val completed: Boolean,
    /** Unix epoch ms; the sync conflict key. */
    val updatedAt: Long,
    /** Soft delete: a tombstone that tells other devices to remove the record. */
    val deleted: Boolean = false,
)
