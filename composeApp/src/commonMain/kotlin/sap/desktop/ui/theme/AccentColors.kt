@file:Suppress("MagicNumber") // Colour values.

package sap.desktop.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import sap.desktop.model.Accent

/** The four colours an accent adds to the neutral Material scheme. */
internal data class AccentColors(
    val primary: Color,
    val onPrimary: Color,
    val container: Color,
    val onContainer: Color,
)

internal fun lightAccent(accent: Accent): AccentColors =
    when (accent) {
        Accent.PURPLE ->
            AccentColors(
                Color(0xFF534AB7),
                Color.White,
                Color(0xFFEEEDFE),
                Color(0xFF3C3489),
            )
        Accent.TEAL ->
            AccentColors(
                Color(0xFF0F6E56),
                Color.White,
                Color(0xFFE1F5EE),
                Color(0xFF085041),
            )
        Accent.CORAL ->
            AccentColors(
                Color(0xFF993C1D),
                Color.White,
                Color(0xFFFAECE7),
                Color(0xFF712B13),
            )
        Accent.BLUE ->
            AccentColors(
                Color(0xFF185FA5),
                Color.White,
                Color(0xFFE6F1FB),
                Color(0xFF0C447C),
            )
        Accent.GREEN ->
            AccentColors(
                Color(0xFF3B6D11),
                Color.White,
                Color(0xFFEAF3DE),
                Color(0xFF27500A),
            )
        Accent.GLASS -> darkAccent(Accent.GLASS)
    }

internal fun darkAccent(accent: Accent): AccentColors =
    when (accent) {
        Accent.PURPLE ->
            AccentColors(
                Color(0xFFAFA9EC),
                Color(0xFF26215C),
                Color(0xFF3C3489),
                Color(0xFFCECBF6),
            )
        Accent.TEAL ->
            AccentColors(
                Color(0xFF5DCAA5),
                Color(0xFF04342C),
                Color(0xFF085041),
                Color(0xFF9FE1CB),
            )
        Accent.CORAL ->
            AccentColors(
                Color(0xFFF0997B),
                Color(0xFF4A1B0C),
                Color(0xFF712B13),
                Color(0xFFF5C4B3),
            )
        Accent.BLUE ->
            AccentColors(
                Color(0xFF85B7EB),
                Color(0xFF042C53),
                Color(0xFF0C447C),
                Color(0xFFB5D4F4),
            )
        Accent.GREEN ->
            AccentColors(
                Color(0xFF97C459),
                Color(0xFF173404),
                Color(0xFF27500A),
                Color(0xFFC0DD97),
            )
        Accent.GLASS ->
            AccentColors(
                Color(0xFF3DDBB0),
                Color(0xFF06332B),
                Color(0xFF1F5A55),
                Color(0xFFD4F3EC),
            )
    }

/** The Material colour scheme for an accent in light or dark. Glass is always dark. */
internal fun colorSchemeFor(
    accent: Accent,
    dark: Boolean,
): ColorScheme =
    when {
        accent == Accent.GLASS -> glassScheme()
        dark ->
            darkAccent(accent).let { c ->
                darkColorScheme(
                    primary = c.primary,
                    onPrimary = c.onPrimary,
                    primaryContainer = c.container,
                    onPrimaryContainer = c.onContainer,
                    secondaryContainer = c.container,
                    onSecondaryContainer = c.onContainer,
                )
            }
        else ->
            lightAccent(accent).let { c ->
                lightColorScheme(
                    primary = c.primary,
                    onPrimary = c.onPrimary,
                    primaryContainer = c.container,
                    onPrimaryContainer = c.onContainer,
                    secondaryContainer = c.container,
                    onSecondaryContainer = c.onContainer,
                )
            }
    }

/** Dark teal with slightly lighter panels, after the frosted-glass reference design. */
private fun glassScheme(): ColorScheme {
    val c = darkAccent(Accent.GLASS)
    return darkColorScheme(
        primary = c.primary,
        onPrimary = c.onPrimary,
        primaryContainer = c.container,
        onPrimaryContainer = c.onContainer,
        secondaryContainer = Color(0xFF245C58),
        onSecondaryContainer = c.onContainer,
        background = Color(0xFF17383F),
        onBackground = Color(0xFFE6F1F0),
        surface = Color(0xFF17383F),
        onSurface = Color(0xFFE6F1F0),
        surfaceVariant = Color(0xFF24505A),
        onSurfaceVariant = Color(0xFF9FBDBD),
        surfaceContainerLow = Color(0xFF1E4750),
        surfaceContainer = Color(0xFF24505A),
        surfaceContainerHigh = Color(0xFF2B5B65),
        outline = Color(0xFF4F7A7C),
        outlineVariant = Color(0xFF35646C),
    )
}
