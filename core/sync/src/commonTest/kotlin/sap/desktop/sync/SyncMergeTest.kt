package sap.desktop.sync

import sap.desktop.model.Accent
import sap.desktop.model.Theme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SyncMergeTest {
    // ---- books ----

    @Test
    fun aBookWeDoNotHaveIsTaken() {
        assertEquals(book("a"), SyncMerge.book(null, book("a"), "me", "other"))
    }

    @Test
    fun theNewerBookWins() {
        assertEquals(
            book("a", at = 200, title = "new"),
            SyncMerge.book(book("a", at = 100), book("a", at = 200, title = "new"), "me", "other"),
        )
        assertNull(
            SyncMerge.book(book("a", at = 200), book("a", at = 100, title = "old"), "me", "other"),
        )
    }

    @Test
    fun anExactTieGoesToTheSmallerDeviceId() {
        val mine = book("a", at = 100, title = "mine")
        val theirs = book("a", at = 100, title = "theirs")
        assertEquals(
            theirs,
            SyncMerge.book(mine, theirs, localDevice = "zeta", remoteDevice = "alpha"),
        )
        assertNull(SyncMerge.book(mine, theirs, localDevice = "alpha", remoteDevice = "zeta"))
    }

    @Test
    fun aNewerDeleteBeatsAnOlderEdit() {
        val deleted = book("a", at = 300, deleted = true)
        assertEquals(
            deleted,
            SyncMerge.book(book("a", at = 200, title = "edited"), deleted, "me", "other"),
        )
    }

    @Test
    fun aNewerEditBeatsAnOlderDelete() {
        val edited = book("a", at = 300, title = "edited")
        assertEquals(
            edited,
            SyncMerge.book(book("a", at = 200, deleted = true), edited, "me", "other"),
        )
        assertNull(
            SyncMerge.book(
                book("a", at = 300, title = "edited"),
                book("a", at = 200, deleted = true),
                "me",
                "other",
            ),
        )
    }

    @Test
    fun anIdenticalCopyChangesNothing() {
        assertNull(SyncMerge.book(book("a"), book("a"), "me", "other"))
        assertNull(SyncMerge.book(book("a"), book("a"), "other", "me"))
    }

    // ---- bookmarks ----

    @Test
    fun bookmarksFollowTheSameRule() {
        val newer = bookmark("m", "a", pos = 50, at = 200)
        assertEquals(newer, SyncMerge.bookmark(bookmark("m", "a", at = 100), newer, "me", "other"))
        assertNull(SyncMerge.bookmark(newer, bookmark("m", "a", at = 100), "me", "other"))
    }

    @Test
    fun aNewerBookmarkDeleteWinsAndAnOlderOneLoses() {
        val deleted = bookmark("m", "a", at = 300, deleted = true)
        assertEquals(
            deleted,
            SyncMerge.bookmark(bookmark("m", "a", at = 200), deleted, "me", "other"),
        )
        assertNull(SyncMerge.bookmark(bookmark("m", "a", at = 400), deleted, "me", "other"))
    }

    @Test
    fun bookmarkTiesGoToTheSmallerDevice() {
        val mine = bookmark("m", "a", pos = 1, at = 100)
        val theirs = bookmark("m", "a", pos = 2, at = 100)
        assertEquals(theirs, SyncMerge.bookmark(mine, theirs, "b", "a"))
        assertNull(SyncMerge.bookmark(mine, theirs, "a", "b"))
    }

    // ---- progress ----

    @Test
    fun withinTheWindowTheFurtherPositionWinsEvenFromAnOlderWrite() {
        val local = progress("a", 5_000, at = 100_000)
        val staleButFurther = progress("a", 9_000, at = 70_000)
        val result = SyncMerge.progress(local, staleButFurther, "me", "other")
        assertEquals(progress("a", 9_000, at = 100_000), result)
    }

    @Test
    fun withinTheWindowAStaleDeviceNeverRewindsYou() {
        val local = progress("a", 9_000, at = 100_000)
        val staleBehind = progress("a", 5_000, at = 70_000)
        assertNull(SyncMerge.progress(local, staleBehind, "me", "other"))
    }

    @Test
    fun withinTheWindowTheNewerSidesSpeedAndTimeAreKept() {
        val local = progress("a", 5_000, at = 100_000, speed = 1.0f)
        val remote = progress("a", 4_000, at = 130_000, speed = 1.5f)
        assertEquals(
            progress("a", 5_000, at = 130_000, speed = 1.5f),
            SyncMerge.progress(local, remote, "me", "other"),
        )
    }

    @Test
    fun theWindowIsSixtySecondsInclusive() {
        val local = progress("a", 9_000, at = 100_000)
        assertNull(
            SyncMerge.progress(local, progress("a", 1_000, at = 40_000), "me", "other"),
            "60 s apart is within",
        )
        assertEquals(
            progress("a", 1_000, at = 200_000),
            SyncMerge.progress(local, progress("a", 1_000, at = 200_000), "me", "other"),
            "far apart: last write wins, even backwards",
        )
    }

    @Test
    fun outsideTheWindowTheNewerWriteWinsEvenIfItIsBehind() {
        val old = progress("a", 9_000, at = 100_000)
        val newer = progress("a", 2_000, at = 500_000)
        assertEquals(newer, SyncMerge.progress(old, newer, "me", "other"))
        assertNull(SyncMerge.progress(newer, old, "me", "other"))
    }

    @Test
    fun progressWeDoNotHaveIsTaken() {
        assertEquals(
            progress("a", 1, 1),
            SyncMerge.progress(null, progress("a", 1, 1), "me", "other"),
        )
    }

    @Test
    fun twoDevicesMergingEachOthersProgressEndUpWithTheSameRow() {
        val a = progress("x", 9_000, at = 100_000, speed = 1f)
        val b = progress("x", 4_000, at = 120_000, speed = 2f)
        val onA = SyncMerge.progress(a, b, "devA", "devB") ?: a
        val onB = SyncMerge.progress(b, a, "devB", "devA") ?: b
        assertEquals(onA, onB)
        assertEquals(progress("x", 9_000, at = 120_000, speed = 2f), onA)
    }

    @Test
    fun anExactProgressTieAlsoConverges() {
        val a = progress("x", 100, at = 5_000, speed = 1f)
        val b = progress("x", 200, at = 5_000, speed = 2f)
        val onA = SyncMerge.progress(a, b, "devA", "devB") ?: a
        val onB = SyncMerge.progress(b, a, "devB", "devA") ?: b
        assertEquals(onA, onB)
    }

    // ---- settings ----

    @Test
    fun aNewerRemoteSettingsTakesOnlyTheSyncedFields() {
        val local =
            settingsOf(
                "me",
                at = 100,
            ).copy(libraryRootPath = "/mine", syncPath = "/sync", theme = Theme.LIGHT)
        val remote =
            settingsOf(
                "other",
                at = 200,
            ).copy(
                libraryRootPath = "D:\\theirs",
                syncPath = "/theirs",
                theme = Theme.DARK,
                accent = Accent.TEAL,
                playbackSpeed = 1.5f,
            )
        val merged = SyncMerge.settings(local, remote, "me", "other")!!
        assertEquals(Theme.DARK, merged.theme)
        assertEquals(Accent.TEAL, merged.accent)
        assertEquals(1.5f, merged.playbackSpeed)
        assertEquals(200, merged.updatedAt)
        assertEquals("/mine", merged.libraryRootPath, "the library folder is never synced")
        assertEquals("/sync", merged.syncPath)
        assertEquals("me", merged.deviceId)
    }

    @Test
    fun anOlderRemoteSettingsChangesNothing() {
        assertNull(
            SyncMerge.settings(
                settingsOf("me", at = 200),
                settingsOf("other", at = 100).copy(theme = Theme.DARK),
                "me",
                "other",
            ),
        )
    }

    @Test
    fun settingsTiesGoToTheSmallerDevice() {
        val local = settingsOf("zeta", at = 100)
        val remote = settingsOf("alpha", at = 100).copy(theme = Theme.DARK)
        assertEquals(Theme.DARK, SyncMerge.settings(local, remote, "zeta", "alpha")!!.theme)
        assertNull(
            SyncMerge.settings(
                local.copy(theme = Theme.DARK),
                remote.copy(theme = Theme.LIGHT),
                "alpha",
                "zeta",
            ),
        )
    }

    @Test
    fun everySyncedFieldIsCopiedAndNoLocalOne() {
        val remote =
            settingsOf("other", at = 9).copy(
                theme = Theme.DARK,
                playbackSpeed = 1.25f,
                autoRewindMs = 1,
                autoRewindThresholdMs = 2,
                skipSilence = true,
                volumeBoostDb = 3f,
                stopAtChapterEnd = true,
                accent = Accent.CORAL,
                ambientBackground = true,
                libraryRootPath = "/x",
                syncPath = "/y",
                deviceId = "other",
            )
        val local = settingsOf("me", at = 1).copy(libraryRootPath = "/me", syncPath = "/mine")
        val merged = SyncMerge.withSyncedFields(local, remote)
        assertEquals(
            remote.copy(
                libraryRootPath = "/me",
                syncPath = "/mine",
                deviceId = "me",
                libraryView = local.libraryView,
                syncBackend = local.syncBackend,
            ),
            merged,
        )
    }
}
