package sap.desktop.library

/**
 * Audio files that make up one book. A folder book is identified by its folder; a
 * single-file book (an `.m4b`, or any file at the library root) by the file itself.
 */
public data class BookGroup(
    val files: List<String>,
    val isSingleFile: Boolean,
)

/** Decides which audio files in one directory form which books. */
public object BookGrouping {
    private const val SINGLE_FILE_FORMAT = "m4b"

    /**
     * - A non-root directory with exactly one audio file is one folder book.
     * - Otherwise every `.m4b` is its own book, and the remaining files form one folder book.
     * - At the library root nothing can be a folder book, so every file is its own book.
     */
    public fun group(
        audioFiles: List<String>,
        isRoot: Boolean,
    ): List<BookGroup> {
        val sorted = audioFiles.sortedWith(NaturalOrder)
        if (sorted.isEmpty()) return emptyList()
        if (!isRoot && sorted.size == 1) return listOf(BookGroup(sorted, isSingleFile = false))

        val (single, rest) =
            sorted.partition {
                isRoot || AudioFormats.extensionOf(it) == SINGLE_FILE_FORMAT
            }
        val singles = single.map { BookGroup(listOf(it), isSingleFile = true) }
        return if (rest.isEmpty()) singles else singles + BookGroup(rest, isSingleFile = false)
    }
}
