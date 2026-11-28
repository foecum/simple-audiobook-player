package voice.desktop.model

/** Listening position of one book. */
public data class Progress(
    val bookId: String,
    val positionMs: Long,
    val speed: Float,
    val updatedAt: Long,
)
