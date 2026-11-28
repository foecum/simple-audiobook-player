package voice.desktop.model

public data class Bookmark(
    val id: String,
    val bookId: String,
    val positionMs: Long,
    val label: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val deleted: Boolean = false,
)
