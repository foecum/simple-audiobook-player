package sap.desktop.sync

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BookIdentityTest {
    @Test
    fun noOverlapNeedsNoChange() {
        val plan = BookIdentity.plan(listOf(book("a", "X")), listOf(book("b", "Y")))
        assertTrue(plan.isEmpty)
    }

    @Test
    fun theSameBookWithTheSameIdNeedsNoChange() {
        assertTrue(BookIdentity.plan(listOf(book("a", "X")), listOf(book("a", "X"))).isEmpty)
    }

    @Test
    fun theSameFolderWithDifferentIdsKeepsTheSmallerId() {
        val plan =
            BookIdentity.plan(
                listOf(book("b-local", "Dune")),
                listOf(book("a-remote", "Dune")),
            )
        assertEquals(
            mapOf("b-local" to "a-remote"),
            plan.rekeyLocal,
            "the local book is renamed to the smaller id",
        )
        assertEquals(emptyMap(), plan.remap)
    }

    @Test
    fun whenTheLocalIdIsTheSmallerTheIncomingOneIsReadAsIt() {
        val plan =
            BookIdentity.plan(
                listOf(book("a-local", "Dune")),
                listOf(book("b-remote", "Dune")),
            )
        assertEquals(emptyMap(), plan.rekeyLocal)
        assertEquals(mapOf("b-remote" to "a-local"), plan.remap)
        assertEquals("a-local", plan.canonical("b-remote"))
        assertEquals("other", plan.canonical("other"))
    }

    @Test
    fun bothDevicesPickTheSameIdWhicheverSideTheyAreOn() {
        val a = book("id-1", "Dune")
        val b = book("id-2", "Dune")
        val onA = BookIdentity.plan(listOf(a), listOf(b))
        val onB = BookIdentity.plan(listOf(b), listOf(a))
        val canonicalOnA =
            onA.rekeyLocal["id-1"] ?: onA.canonical("id-2").takeIf { it != "id-2" } ?: "id-1"
        val canonicalOnB =
            onB.rekeyLocal["id-2"] ?: onB.canonical("id-1").takeIf { it != "id-1" } ?: "id-2"
        assertEquals("id-1", canonicalOnA)
        assertEquals("id-1", canonicalOnB)
    }

    @Test
    fun threeDevicesWithThreeIdsAllSettleOnTheSmallest() {
        val plan =
            BookIdentity.plan(
                local = listOf(book("m", "Dune")),
                remote = listOf(book("c", "Dune"), book("z", "Dune")),
            )
        assertEquals(mapOf("m" to "c"), plan.rekeyLocal)
        assertEquals(mapOf("z" to "c"), plan.remap)
    }

    @Test
    fun deletedBooksDoNotTakePart() {
        val plan =
            BookIdentity.plan(
                listOf(book("local", "Dune", deleted = true)),
                listOf(book("remote", "Dune")),
            )
        assertTrue(plan.isEmpty)
        assertTrue(
            BookIdentity
                .plan(
                    listOf(book("local", "Dune")),
                    listOf(book("remote", "Dune", deleted = true)),
                ).isEmpty,
        )
    }

    @Test
    fun differentFoldersAreDifferentBooksEvenWithTheSameTitle() {
        assertTrue(
            BookIdentity
                .plan(
                    listOf(book("a", "X", title = "Same")),
                    listOf(book("b", "Y", title = "Same")),
                ).isEmpty,
        )
    }

    @Test
    fun anIdKnownBothWaysIsMappedForIncomingEntities() {
        val plan =
            BookIdentity.plan(
                listOf(book("b", "Dune"), book("a", "Other")),
                listOf(book("a0", "Dune"), book("b", "Dune")),
            )
        assertEquals("a0", plan.canonical("b"))
    }
}
