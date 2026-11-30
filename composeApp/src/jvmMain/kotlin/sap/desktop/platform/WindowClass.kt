package sap.desktop.platform

import io.github.aakira.napier.Napier
import java.awt.Toolkit
import java.lang.reflect.InaccessibleObjectException

/**
 * Gives the window the X11 class `simple-audiobook-player`, which the desktop entry names in
 * `StartupWMClass`; without it the dock cannot tie the window to its icon (Java would call it
 * `java-lang-Thread`). Needs `--add-opens java.desktop/sun.awt.X11=ALL-UNNAMED`, set in the
 * Gradle build. Anywhere else (other toolkits, a missing option) the app runs as before.
 */
internal object WindowClass {
    const val NAME = "simple-audiobook-player"
    private const val FIELD = "awtAppClassName"

    fun set(name: String = NAME) {
        val toolkit = Toolkit.getDefaultToolkit()
        if (toolkit.javaClass.name != "sun.awt.X11.XToolkit") return
        try {
            toolkit.javaClass.getDeclaredField(FIELD).apply {
                isAccessible = true
                set(toolkit, name)
            }
        } catch (e: ReflectiveOperationException) {
            Napier.w("Could not set the window class: ${e.message}", e)
        } catch (e: InaccessibleObjectException) {
            Napier.w("Could not set the window class: ${e.message}", e)
        }
    }
}
