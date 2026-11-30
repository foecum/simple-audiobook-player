package sap.desktop.logo

import sap.desktop.ui.settings.APP_VERSION
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class VersionTest {
    @Test
    fun theVersionShownInAboutIsTheVersionThatGetsPackaged() {
        val build = File("build.gradle.kts").readText()
        val packaged =
            assertNotNull(
                Regex("packageVersion = \"([^\"]+)\"").find(build),
            ).groupValues[1]
        assertEquals(packaged, APP_VERSION)
    }
}
