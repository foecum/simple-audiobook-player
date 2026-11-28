package sap.desktop.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import sap.desktop.model.Accent
import sap.desktop.model.Theme
import sap.desktop.ui.theme.colorSchemeFor
import sap.desktop.ui.theme.darkAccent
import sap.desktop.ui.theme.isDark
import sap.desktop.ui.theme.lightAccent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class ThemeTest {
    private fun contrast(
        a: Color,
        b: Color,
    ): Float {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + 0.05f) / (lo + 0.05f)
    }

    @Test
    fun everyAccentIsReadableInLightAndDark() {
        Accent.entries.forEach { accent ->
            val modes = listOf("light" to lightAccent(accent), "dark" to darkAccent(accent))
            modes.forEach { (mode, c) ->
                assertTrue(contrast(c.primary, c.onPrimary) >= 4.5f, "$accent $mode primary")
                assertTrue(contrast(c.container, c.onContainer) >= 4.5f, "$accent $mode container")
            }
        }
    }

    @Test
    fun themeFollowsTheModeAndTheSystemOnlyWhenAsked() {
        assertTrue(isDark(Theme.DARK, Accent.PURPLE, systemDark = false))
        assertFalse(isDark(Theme.LIGHT, Accent.PURPLE, systemDark = true))
        assertTrue(isDark(Theme.SYSTEM, Accent.PURPLE, systemDark = true))
        assertFalse(isDark(Theme.SYSTEM, Accent.PURPLE, systemDark = false))
    }

    @Test
    fun glassIsAlwaysDark() {
        Theme.entries.forEach { assertTrue(isDark(it, Accent.GLASS, systemDark = false)) }
    }

    @Test
    fun darkAndLightSchemesDiffer() {
        Accent.entries.filter { it != Accent.GLASS }.forEach {
            assertNotEquals(
                colorSchemeFor(it, true).primary,
                colorSchemeFor(it, false).primary,
                "$it",
            )
            assertTrue(
                colorSchemeFor(it, true).background.luminance() <
                    colorSchemeFor(it, false).background.luminance(),
            )
        }
    }

    @Test
    fun accentsAreVisiblyDifferent() {
        val primaries = Accent.entries.map { colorSchemeFor(it, false).primary }
        assertEquals(primaries.size, primaries.toSet().size)
    }

    @Test
    fun glassPanelsAreLighterThanItsBackground() {
        val glass = colorSchemeFor(Accent.GLASS, true)
        assertTrue(glass.surfaceContainerLow.luminance() > glass.background.luminance())
    }
}
