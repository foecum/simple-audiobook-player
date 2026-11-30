package sap.desktop.sync

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import sap.desktop.model.Theme
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

/** Two devices making random edits and syncing in random orders must end up identical. */
@OptIn(ExperimentalCoroutinesApi::class)
class ConvergenceTest {
    /**
     * The app's clock is hybrid-logical: "now" is never behind anything this device has seen, so
     * a write is always newer than the row it replaces and than everything pushed before it.
     */
    private fun Device.tick(): Long {
        val seen =
            listOf(
                store.books.values.maxOfOrNull { it.updatedAt },
                store.progressRows.values.maxOfOrNull { it.updatedAt },
                store.bookmarks.values.maxOfOrNull { it.updatedAt },
                settings.value.updatedAt,
            ).filterNotNull().max()
        clock = maxOf(clock, seen) + 1
        return clock
    }

    private fun edit(
        device: Device,
        random: Random,
        books: List<String>,
    ) {
        device.clock += random.nextLong(1, 40_000)
        val now = device.tick()
        val id = books.random(random)
        val store = device.store
        when (random.nextInt(6)) {
            0, 5 ->
                store.books[id]?.let { old ->
                    val at = now
                    store.books[id] =
                        if (random.nextBoolean()) {
                            old.copy(title = "t$at", updatedAt = at)
                        } else {
                            old.copy(completed = !old.completed, updatedAt = at)
                        }
                }
            1 ->
                store.progressRows[id] =
                    store.progressRows[id].let { old ->
                        val position = (old?.positionMs ?: 0) + random.nextLong(0, 5_000)
                        progress(
                            id,
                            position,
                            now,
                            1f + random.nextInt(3) / 4f,
                        )
                    }
            2 -> {
                val key = "m-$id-${random.nextInt(3)}"
                val at = now
                store.bookmarks[key] = bookmark(key, id, random.nextLong(0, 9_000), at)
            }
            3 ->
                store.bookmarks.keys.randomOrNull(random)?.let { key ->
                    val old = store.bookmarks.getValue(key)
                    store.bookmarks[key] =
                        old.copy(deleted = true, updatedAt = now)
                }
            else ->
                device.settings.value =
                    device.settings.value.copy(
                        theme = Theme.entries.random(random),
                        updatedAt = now,
                    )
        }
    }

    @Test
    fun manyRandomRunsConverge() =
        runTest(UnconfinedTestDispatcher()) {
            repeat(60) { seed ->
                val random = Random(seed)
                val backend = FakeBackend()
                val a = Device("devA", backend, clock = 10_000)
                val b = Device("devB", backend, clock = 10_000)
                val ids = listOf("x", "y", "z")
                // Both start with the same three books (same ids) so books exist on both sides.
                ids.forEach { id ->
                    listOf(a, b).forEach {
                        it.store.books[id] =
                            book(id, folder = "f-$id", at = 1_000)
                    }
                }
                repeat(40) {
                    val device = if (random.nextBoolean()) a else b
                    if (random.nextInt(3) == 0) device.sync() else edit(device, random, ids)
                }
                repeat(3) {
                    a.sync()
                    b.sync()
                }
                assertEquals(a.store.snapshot(), b.store.snapshot(), "stores differ for seed $seed")
                assertEquals(
                    a.settings.value.theme,
                    b.settings.value.theme,
                    "theme differs for seed $seed",
                )
                assertEquals(
                    a.settings.value.updatedAt,
                    b.settings.value.updatedAt,
                    "settings time differs for seed $seed",
                )
            }
        }

    @Test
    fun theOrderOfSyncingDoesNotMatter() =
        runTest(UnconfinedTestDispatcher()) {
            fun build(): Pair<Device, Device> {
                val backend = FakeBackend()
                val a = Device("devA", backend, clock = 10_000)
                val b = Device("devB", backend, clock = 10_000)
                a.store.books["x"] = book("x", at = 100)
                b.store.books["x"] = book("x", at = 100)
                a.store.progressRows["x"] = progress("x", 9_000, at = 50_000)
                b.store.progressRows["x"] = progress("x", 4_000, at = 80_000)
                return a to b
            }
            val (a1, b1) = build()
            a1.sync()
            b1.sync()
            a1.sync()
            val (a2, b2) = build()
            b2.sync()
            a2.sync()
            b2.sync()
            assertEquals(a1.store.progressRows["x"], b1.store.progressRows["x"])
            assertEquals(a2.store.progressRows["x"], b2.store.progressRows["x"])
            assertEquals(a1.store.progressRows["x"], a2.store.progressRows["x"])
            assertEquals(9_000, a1.store.progressRows["x"]?.positionMs)
        }
}
