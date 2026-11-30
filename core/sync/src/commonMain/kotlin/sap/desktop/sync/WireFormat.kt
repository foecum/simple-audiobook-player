package sap.desktop.sync

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import sap.desktop.model.Accent
import sap.desktop.model.Book
import sap.desktop.model.Bookmark
import sap.desktop.model.Progress
import sap.desktop.model.Settings
import sap.desktop.model.Theme

/** The data cannot be read as sync data (damaged, or not a sync file at all). */
public class MalformedSyncDataException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

/** The data was written by a newer version of the app than this one. */
public class UnsupportedSyncFormatException(
    public val version: Int,
) : Exception("Written by a newer version of the app (sync format $version); update this device")

/** A compacted state: the winning entities of every device, grouped by who wrote them. */
public data class CompactedState(
    val writtenAt: Long,
    val changeSets: List<ChangeSet>,
)

/** The JSON that devices exchange (SYNC.md). Unknown fields are ignored, so old readers cope. */
public object WireFormat {
    /** The newest format this version reads and writes. */
    public const val VERSION: Int = 1

    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            coerceInputValues = true
        }

    public fun encode(changes: ChangeSet): String = json.encodeToString(WireChangeSet.from(changes))

    /** @throws MalformedSyncDataException @throws UnsupportedSyncFormatException */
    public fun decode(text: String): ChangeSet {
        val wire = parse<WireChangeSet>(text)
        requireSupported(wire.version)
        return wire.toModel()
    }

    public fun encodeState(state: CompactedState): String =
        json.encodeToString(WireState.from(state))

    /** @throws MalformedSyncDataException @throws UnsupportedSyncFormatException */
    public fun decodeState(text: String): CompactedState {
        val wire = parse<WireState>(text)
        requireSupported(wire.version)
        return wire.toModel()
    }

    private fun requireSupported(version: Int) {
        if (version > VERSION) throw UnsupportedSyncFormatException(version)
    }

    private inline fun <reified T> parse(text: String): T =
        try {
            json.decodeFromString<T>(text)
        } catch (e: SerializationException) {
            throw MalformedSyncDataException("Not valid sync data: ${e.message}", e)
        } catch (e: IllegalArgumentException) {
            throw MalformedSyncDataException("Not valid sync data: ${e.message}", e)
        }
}

@Serializable
private data class WireBook(
    val id: String,
    val folderPath: String,
    val title: String,
    val author: String? = null,
    val coverPath: String? = null,
    val durationMs: Long? = null,
    val addedAt: Long,
    val completed: Boolean = false,
    val updatedAt: Long,
    val deleted: Boolean = false,
) {
    fun toModel() =
        Book(
            id,
            folderPath,
            title,
            author,
            coverPath,
            durationMs,
            addedAt,
            completed,
            updatedAt,
            deleted,
        )

    companion object {
        fun from(b: Book) =
            WireBook(
                b.id,
                b.folderPath,
                b.title,
                b.author,
                b.coverPath,
                b.durationMs,
                b.addedAt,
                b.completed,
                b.updatedAt,
                b.deleted,
            )
    }
}

@Serializable
private data class WireProgress(
    val bookId: String,
    val positionMs: Long,
    val speed: Float = 1.0f,
    val updatedAt: Long,
) {
    fun toModel() = Progress(bookId, positionMs, speed, updatedAt)

    companion object {
        fun from(p: Progress) = WireProgress(p.bookId, p.positionMs, p.speed, p.updatedAt)
    }
}

@Serializable
private data class WireBookmark(
    val id: String,
    val bookId: String,
    val positionMs: Long,
    val label: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val deleted: Boolean = false,
) {
    fun toModel() = Bookmark(id, bookId, positionMs, label, createdAt, updatedAt, deleted)

    companion object {
        fun from(b: Bookmark) =
            WireBookmark(b.id, b.bookId, b.positionMs, b.label, b.createdAt, b.updatedAt, b.deleted)
    }
}

/** Only the synced fields exist here, so local ones cannot be sent by accident. */
@Serializable
private data class WireSettings(
    val theme: String = Theme.SYSTEM.name,
    val accent: String = Accent.PURPLE.name,
    val ambientBackground: Boolean = false,
    val playbackSpeed: Float = 1.0f,
    val autoRewindMs: Long = Settings.DEFAULT_AUTO_REWIND_MS,
    val autoRewindThresholdMs: Long = Settings.DEFAULT_AUTO_REWIND_THRESHOLD_MS,
    val skipSilence: Boolean = false,
    val volumeBoostDb: Float = 0f,
    val stopAtChapterEnd: Boolean = false,
    val updatedAt: Long,
) {
    /** A [Settings] whose local fields are placeholders; only the synced ones mean anything. */
    fun toModel(): Settings =
        Settings.default(deviceId = "", nowMs = updatedAt).copy(
            theme = Theme.entries.firstOrNull { it.name == theme } ?: Theme.SYSTEM,
            accent = Accent.entries.firstOrNull { it.name == accent } ?: Accent.PURPLE,
            ambientBackground = ambientBackground,
            playbackSpeed = playbackSpeed,
            autoRewindMs = autoRewindMs,
            autoRewindThresholdMs = autoRewindThresholdMs,
            skipSilence = skipSilence,
            volumeBoostDb = volumeBoostDb,
            stopAtChapterEnd = stopAtChapterEnd,
        )

    companion object {
        fun from(s: Settings) =
            WireSettings(
                s.theme.name,
                s.accent.name,
                s.ambientBackground,
                s.playbackSpeed,
                s.autoRewindMs,
                s.autoRewindThresholdMs,
                s.skipSilence,
                s.volumeBoostDb,
                s.stopAtChapterEnd,
                s.updatedAt,
            )
    }
}

@Serializable
private data class WireChangeSet(
    val version: Int = WireFormat.VERSION,
    val deviceId: String,
    val cursor: Long,
    val books: List<WireBook> = emptyList(),
    val progress: List<WireProgress> = emptyList(),
    val bookmarks: List<WireBookmark> = emptyList(),
    val settings: WireSettings? = null,
) {
    fun toModel() =
        ChangeSet(
            books.map { it.toModel() },
            progress.map { it.toModel() },
            bookmarks.map { it.toModel() },
            settings?.toModel(),
            deviceId,
            cursor,
        )

    companion object {
        fun from(c: ChangeSet) =
            WireChangeSet(
                deviceId = c.deviceId,
                cursor = c.cursor,
                books = c.books.map(WireBook::from),
                progress = c.progress.map(WireProgress::from),
                bookmarks = c.bookmarks.map(WireBookmark::from),
                settings = c.settings?.let(WireSettings::from),
            )
    }
}

@Serializable
private data class WireState(
    val version: Int = WireFormat.VERSION,
    val writtenAt: Long,
    val changeSets: List<WireChangeSet> = emptyList(),
) {
    fun toModel() = CompactedState(writtenAt, changeSets.map { it.toModel() })

    companion object {
        fun from(s: CompactedState) =
            WireState(writtenAt = s.writtenAt, changeSets = s.changeSets.map(WireChangeSet::from))
    }
}
