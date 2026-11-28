package sap.desktop.database

import sap.desktop.model.Book
import sap.desktop.model.Bookmark
import sap.desktop.model.Chapter
import sap.desktop.model.Progress
import sap.desktop.db.Book as BookRow
import sap.desktop.db.Bookmark as BookmarkRow
import sap.desktop.db.Chapter as ChapterRow
import sap.desktop.db.Progress as ProgressRow

internal fun Boolean.toDb(): Long = if (this) 1L else 0L

internal fun BookRow.toModel(): Book =
    Book(
        id = id,
        folderPath = folder_path,
        title = title,
        author = author,
        coverPath = cover_path,
        durationMs = duration_ms,
        addedAt = added_at,
        completed = completed != 0L,
        updatedAt = updated_at,
        deleted = deleted != 0L,
    )

internal fun ProgressRow.toModel(): Progress =
    Progress(
        bookId = book_id,
        positionMs = position_ms,
        speed = speed.toFloat(),
        updatedAt = updated_at,
    )

internal fun BookmarkRow.toModel(): Bookmark =
    Bookmark(
        id = id,
        bookId = book_id,
        positionMs = position_ms,
        label = label,
        createdAt = created_at,
        updatedAt = updated_at,
        deleted = deleted != 0L,
    )

internal fun ChapterRow.toModel(): Chapter =
    Chapter(
        bookId = book_id,
        title = title,
        startMs = start_ms,
    )
