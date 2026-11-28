package sap.desktop.library

/**
 * A book found on disk. Paths are portable: `/`-separated and relative.
 *
 * @property folderPath folder of a folder book, or the file for a single-file book,
 * relative to the library root.
 * @property coverPath image file name relative to the directory holding the book.
 */
public data class ScannedBook(
    val folderPath: String,
    val title: String,
    val author: String?,
    val coverPath: String?,
    val durationMs: Long?,
    val files: List<String>,
)

/** A file or folder the scanner could not fully read. */
public data class ScanProblem(
    val path: String,
    val message: String,
)

public data class ScanResult(
    val books: List<ScannedBook>,
    val problems: List<ScanProblem>,
)

/** The library root is missing or unreadable, e.g. an unmounted drive. */
public class LibraryRootUnavailableException(
    path: String,
    cause: Throwable? = null,
) : RuntimeException("Library folder is not available: $path", cause)
