package sap.desktop.ui

import androidx.compose.ui.unit.dp
import sap.desktop.ui.main.LayoutMode
import sap.desktop.ui.main.layoutFor
import kotlin.test.Test
import kotlin.test.assertEquals

class LayoutTest {
    @Test
    fun narrowWindowsGetOnePane() {
        listOf(0, 320, 359, 360, 480, 719).forEach {
            assertEquals(LayoutMode.ONE_PANE, layoutFor(it.dp), "$it")
        }
    }

    @Test
    fun mediumWindowsGetTwoPanes() {
        listOf(
            720,
            800,
            1099,
        ).forEach { assertEquals(LayoutMode.TWO_PANE, layoutFor(it.dp), "$it") }
    }

    @Test
    fun wideWindowsGetThreePanes() {
        listOf(1100, 1200, 1920, 3840).forEach {
            assertEquals(LayoutMode.THREE_PANE, layoutFor(it.dp), "$it")
        }
    }

    @Test
    fun fractionalWidthsFallOnTheRightSideOfTheBoundary() {
        assertEquals(LayoutMode.ONE_PANE, layoutFor(719.9f.dp))
        assertEquals(LayoutMode.TWO_PANE, layoutFor(1099.9f.dp))
    }
}
