package sap.desktop.sync

import sap.desktop.model.Accent
import sap.desktop.model.Theme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WireFormatTest {
    private val sample =
        ChangeSet(
            books = listOf(book("a", at = 5, title = "Dune \"Part 1\"\nand more")),
            progress = listOf(progress("a", 1_234, 6, 1.25f)),
            bookmarks = listOf(bookmark("m", "a", 99, 7, deleted = true)),
            settings =
                settingsOf(
                    "dev",
                    at = 8,
                ).copy(theme = Theme.DARK, accent = Accent.TEAL, skipSilence = true),
            deviceId = "dev",
            cursor = 42,
        )

    @Test
    fun aChangeSetSurvivesTheRoundTrip() {
        val back = WireFormat.decode(WireFormat.encode(sample))
        assertEquals(sample.books, back.books)
        assertEquals(sample.progress, back.progress)
        assertEquals(sample.bookmarks, back.bookmarks)
        assertEquals("dev", back.deviceId)
        assertEquals(42, back.cursor)
        assertEquals(Theme.DARK, back.settings?.theme)
        assertEquals(Accent.TEAL, back.settings?.accent)
        assertEquals(true, back.settings?.skipSilence)
        assertEquals(8, back.settings?.updatedAt)
    }

    @Test
    fun localSettingsFieldsAreNeverWritten() {
        val local =
            settingsOf(
                "dev",
                at = 1,
            ).copy(libraryRootPath = "/secret/library", syncPath = "/secret/sync")
        val text = WireFormat.encode(sample.copy(settings = local))
        assertFalse(text.contains("/secret"), text)
        assertFalse(
            text.contains("libraryRootPath") ||
                text.contains("syncPath") ||
                text.contains("deviceId\":\"\""),
        )
        assertFalse(text.contains("libraryView"))
    }

    @Test
    fun theFileSaysWhichFormatVersionItIs() {
        assertTrue(WireFormat.encode(sample).contains("\"version\":${WireFormat.VERSION}"))
    }

    @Test
    fun anEmptyChangeSetRoundTrips() {
        val empty = ChangeSet(emptyList(), emptyList(), emptyList(), null, "dev", 1)
        assertEquals(empty, WireFormat.decode(WireFormat.encode(empty)))
        assertNull(WireFormat.decode(WireFormat.encode(empty)).settings)
    }

    @Test
    fun unknownFieldsFromANewerWriterAreIgnored() {
        val text =
            """{"version":1,"deviceId":"d","cursor":1,"future":{"x":1},""" +
                """"books":[{"id":"a","folderPath":"f","title":"t",""" +
                """"addedAt":1,"updatedAt":2,"mood":"happy"}]}"""
        val back = WireFormat.decode(text)
        assertEquals("a", back.books.single().id)
        assertFalse(back.books.single().deleted)
    }

    @Test
    fun anUnknownThemeOrAccentFallsBackToTheDefault() {
        val text =
            """{"version":1,"deviceId":"d","cursor":1,""" +
                """"settings":{"theme":"NEON","accent":"PLAID","updatedAt":3}}"""
        val settings = WireFormat.decode(text).settings!!
        assertEquals(Theme.SYSTEM, settings.theme)
        assertEquals(Accent.PURPLE, settings.accent)
        assertEquals(3, settings.updatedAt)
    }

    @Test
    fun aFileFromANewerVersionIsRefusedWithAClearMessage() {
        val error =
            assertFailsWith<UnsupportedSyncFormatException> {
                WireFormat.decode(
                    """{"version":${WireFormat.VERSION + 1},"deviceId":"d","cursor":1}""",
                )
            }
        assertTrue(error.message!!.contains("newer version"), error.message)
        assertEquals(WireFormat.VERSION + 1, error.version)
    }

    @Test
    fun garbageIsReportedAsMalformed() {
        assertFailsWith<MalformedSyncDataException> { WireFormat.decode("not json at all") }
        assertFailsWith<MalformedSyncDataException> { WireFormat.decode("{\"deviceId\": 5}") }
        assertFailsWith<MalformedSyncDataException> { WireFormat.decode("") }
        assertFailsWith<MalformedSyncDataException> { WireFormat.decode("[1,2,3]") }
    }

    @Test
    fun aCompactedStateRoundTripsWithItsAuthors() {
        val state =
            CompactedState(
                writtenAt = 99,
                changeSets = listOf(sample, sample.copy(deviceId = "other", cursor = 5)),
            )
        val back = WireFormat.decodeState(WireFormat.encodeState(state))
        assertEquals(99, back.writtenAt)
        assertEquals(listOf("dev", "other"), back.changeSets.map { it.deviceId })
        assertEquals(sample.books, back.changeSets[1].books)
    }

    @Test
    fun aNewerStateIsRefusedToo() {
        assertFailsWith<UnsupportedSyncFormatException> {
            WireFormat.decodeState("""{"version":9,"writtenAt":1}""")
        }
        assertFailsWith<MalformedSyncDataException> { WireFormat.decodeState("nope") }
    }

    @Test
    fun specialCharactersInTitlesSurvive() {
        val tricky = book("a", title = "Ünïcödé 日本語 \\ / \" ' \t")
        val back = WireFormat.decode(WireFormat.encode(sample.copy(books = listOf(tricky))))
        assertEquals(tricky.title, back.books.single().title)
    }
}
