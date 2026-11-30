package sap.desktop.library

import sap.desktop.model.Book
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LibraryReconcilerTest {
    private var counter = 0
    private val reconciler = LibraryReconciler { "id-${counter++}" }

    private fun scanned(
        path: String,
        title: String = "T",
    ) = ScannedBook(path, title, "A", "cover.jpg", 1000, listOf("1.mp3"))

    private fun stored(
        id: String,
        path: String,
        title: String = "T",
        deleted: Boolean = false,
    ) = Book(id, path, title, "A", "cover.jpg", 1000, 5, true, 9, deleted)

    @Test
    fun newFolderGetsFreshIdAndAddedAt() {
        val plan = reconciler.plan(listOf(scanned("x")), emptyList(), nowMs = 77)
        val added = plan.added.single()
        assertEquals("id-0", added.id)
        assertEquals(77, added.addedAt)
        assertEquals(false, added.completed)
    }

    @Test
    fun unchangedLibraryProducesEmptyPlan() {
        val plan = reconciler.plan(listOf(scanned("x")), listOf(stored("id", "x")), 1)
        assertTrue(plan.isEmpty)
    }

    @Test
    fun changedMetadataKeepsIdAndCompletion() {
        val plan = reconciler.plan(listOf(scanned("x", "New")), listOf(stored("id", "x")), 1)
        val updated = plan.updated.single()
        assertEquals("id", updated.id)
        assertEquals("New", updated.title)
        assertEquals(true, updated.completed)
        assertEquals(5, updated.addedAt)
    }

    @Test
    fun missingFolderIsRemovedAndAlreadyDeletedIsNot() {
        val existing = listOf(stored("a", "gone"), stored("b", "also-gone", deleted = true))
        val plan = reconciler.plan(emptyList(), existing, 1, seen = setOf("a", "b"))
        assertEquals(listOf("a"), plan.removedIds)
    }

    @Test
    fun reappearingFolderRevivesTheSameRow() {
        val plan =
            reconciler.plan(
                listOf(scanned("x")),
                listOf(stored("id", "x", deleted = true)),
                1,
            )
        assertEquals("id", plan.updated.single().id)
        assertEquals(false, plan.updated.single().deleted)
    }

    @Test
    fun aBookNeverSeenHereIsNotRemovedWhenItsFolderIsMissing() {
        val existing = listOf(stored("local", "a"), stored("remote", "b"))
        val plan = reconciler.plan(listOf(scanned("a")), existing, 1, seen = setOf("local"))
        assertTrue(plan.removedIds.isEmpty())
        assertEquals(setOf("local"), plan.seen)
    }

    @Test
    fun aBookSeenHereIsRemovedWhenItsFolderGoes() {
        val existing = listOf(stored("local", "a"), stored("gone", "b"))
        val plan = reconciler.plan(listOf(scanned("a")), existing, 1, seen = setOf("local", "gone"))
        assertEquals(listOf("gone"), plan.removedIds)
        assertEquals(setOf("local"), plan.seen)
    }

    @Test
    fun aBookThatAppearsOnDiskBecomesSeen() {
        val existing = listOf(stored("remote", "b"))
        val plan =
            reconciler.plan(
                listOf(scanned("b"), scanned("c")),
                existing,
                1,
                seen = emptySet(),
            )
        assertEquals(setOf("remote", "id-0"), plan.seen)
    }

    @Test
    fun withoutAHistoryNothingIsRemovedAndWhatIsOnDiskBecomesSeen() {
        val existing = listOf(stored("synced", "elsewhere"), stored("here", "a"))
        val plan = reconciler.plan(listOf(scanned("a")), existing, 1, seen = null)
        assertTrue(plan.removedIds.isEmpty(), "a book that came through sync is not deleted")
        assertEquals(setOf("here"), plan.seen)
    }
}
