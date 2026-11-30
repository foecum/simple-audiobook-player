package sap.desktop.sync

import sap.desktop.model.Book

/**
 * How book ids are brought into line across devices.
 *
 * @property rekeyLocal local book id to the canonical id it must be renamed to
 * @property remap incoming book id to the canonical id its entities must be read as
 */
public data class IdentityPlan(
    val rekeyLocal: Map<String, String>,
    val remap: Map<String, String>,
) {
    public val isEmpty: Boolean get() = rekeyLocal.isEmpty() && remap.isEmpty()

    /** [id] as the canonical id, for an entity that arrived from another device. */
    public fun canonical(id: String): String = remap[id] ?: id
}

/**
 * Each device's scanner gives a folder its own UUID, so the same book would appear twice after a
 * sync. Books are matched across devices by their relative folder path, and the canonical id is the
 * lexicographically smaller one: every device picks the same, so they converge without talking.
 * Tombstones do not take part.
 */
public object BookIdentity {
    public fun plan(
        local: List<Book>,
        remote: List<Book>,
    ): IdentityPlan {
        val localIds = local.mapTo(mutableSetOf()) { it.id }
        val rekey = mutableMapOf<String, String>()
        val remap = mutableMapOf<String, String>()
        (local + remote)
            .filter { !it.deleted }
            .groupBy { it.folderPath }
            .values
            .forEach { group ->
                val ids = group.map { it.id }.toSet()
                val canonical = ids.min()
                ids.filter { it != canonical }.forEach { id ->
                    if (id in localIds) rekey[id] = canonical else remap[id] = canonical
                }
            }
        // An id that exists locally may also arrive remotely; its entities map the same way.
        remote.forEach { book -> rekey[book.id]?.let { remap[book.id] = it } }
        return IdentityPlan(rekey, remap)
    }
}
