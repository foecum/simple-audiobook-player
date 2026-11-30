package sap.desktop.library

/**
 * The ids of books found on this device's disk. It is device-local and never synced: it is what
 * tells a book that was deleted here from one that merely arrived from another device.
 */
public interface SeenBooks {
    /** The saved ids, or null if nothing was saved yet (a first run). */
    public suspend fun load(): Set<String>?

    public suspend fun save(ids: Set<String>)
}

/** Keeps the ids in memory only. */
public class MemorySeenBooks : SeenBooks {
    private var ids: Set<String>? = null

    override suspend fun load(): Set<String>? = ids

    override suspend fun save(ids: Set<String>) {
        this.ids = ids
    }
}
