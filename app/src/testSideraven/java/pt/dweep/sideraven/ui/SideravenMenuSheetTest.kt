/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import pt.dweep.sideraven.SidebarWidth
import pt.dweep.sideraven.theme.SideravenTheme
import pt.dweep.sideraven.ui.menu.SideravenMenuAnchor
import pt.dweep.sideraven.ui.menu.SideravenMenuDivider
import pt.dweep.sideraven.ui.menu.SideravenMenuForm
import pt.dweep.sideraven.ui.menu.SideravenMenuHeader
import pt.dweep.sideraven.ui.menu.SideravenMenuItem
import pt.dweep.sideraven.ui.menu.SideravenMenuPanel
import pt.dweep.sideraven.ui.menu.SideravenMenuSheet
import kotlin.math.roundToInt

/** Tap fall-through, constraints and screen-anchor conversion for the Sideraven menu sheet (menu 06). */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w1280dp-h800dp")
class SideravenMenuSheetTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `taps on panel padding divider and disabled row keep the menu open and outside tap dismisses`() {
        var dismissed = 0
        var enabledClicks = 0
        composeRule.setContent {
            SideravenTheme(darkTheme = true) {
                SideravenMenuSheet(
                    form = SideravenMenuForm.Tablet,
                    sidebarWidth = SidebarWidth.Compact,
                    anchor = null,
                    onDismissRequest = { dismissed++ },
                ) {
                    SideravenMenuPanel(
                        form = SideravenMenuForm.Tablet,
                        modifier = Modifier.testTag("menu.panel"),
                    ) {
                        SideravenMenuHeader("Section")
                        SideravenMenuItem(
                            text = "Enabled row",
                            onClick = { enabledClicks++ },
                            testTag = "menu.enabled",
                        )
                        SideravenMenuItem(
                            text = "Disabled row",
                            onClick = { error("disabled row clicked") },
                            enabled = false,
                            testTag = "menu.disabled",
                        )
                        Box(Modifier.testTag("menu.divider")) {
                            SideravenMenuDivider()
                        }
                    }
                }
            }
        }

        composeRule.onNodeWithTag("menu.panel").performTouchInput { click(Offset(8f, 8f)) }
        composeRule.waitForIdle()
        assertEquals(0, dismissed)

        composeRule.onNodeWithTag("menu.divider").performTouchInput { click() }
        composeRule.waitForIdle()
        assertEquals(0, dismissed)

        composeRule.onNodeWithTag("menu.disabled").performTouchInput { click() }
        composeRule.waitForIdle()
        assertEquals(0, dismissed)

        composeRule.onNodeWithTag("menu.enabled").performTouchInput { click() }
        composeRule.waitForIdle()
        assertEquals(1, enabledClicks)
        assertEquals(0, dismissed)

        composeRule.onRoot().performTouchInput { click(Offset(4f, height - 4f)) }
        composeRule.waitForIdle()
        assertEquals(1, dismissed)
    }

    @Test
    fun `sheet converts a screen anchor into its own window coordinates`() {
        composeRule.setContent {
            SideravenTheme(darkTheme = true) {
                val density = LocalDensity.current.density
                val origin =
                    IntOffset(
                        (120f * density).roundToInt(),
                        (60f * density).roundToInt(),
                    )
                val screenAnchor =
                    SideravenMenuAnchor(
                        left = origin.x + (20f * density).roundToInt(),
                        top = origin.y + (60f * density).roundToInt(),
                        right = origin.x + (100f * density).roundToInt(),
                        bottom = origin.y + (140f * density).roundToInt(),
                    )
                Box(Modifier.size(600.dp, 700.dp)) {
                    SideravenMenuSheet(
                        form = SideravenMenuForm.Tablet,
                        sidebarWidth = SidebarWidth.Compact,
                        anchor = screenAnchor,
                        windowOrigin = origin,
                        onDismissRequest = {},
                    ) {
                        SideravenMenuPanel(
                            form = SideravenMenuForm.Tablet,
                            modifier = Modifier.testTag("menu.panel"),
                        ) {
                            SideravenMenuHeader("Section")
                        }
                    }
                }
            }
        }

        val panel = composeRule.onNodeWithTag("menu.panel").getUnclippedBoundsInRoot()
        assertEquals(20f, panel.left.value, 2f)
        assertEquals(148f, panel.top.value, 2f)
    }

    @Test
    fun `sheet width and height stay inside narrower window constraints`() {
        composeRule.setContent {
            SideravenTheme(darkTheme = true) {
                Box(Modifier.size(280.dp, 520.dp).testTag("menu.window")) {
                    SideravenMenuSheet(
                        form = SideravenMenuForm.Tablet,
                        sidebarWidth = SidebarWidth.Wide,
                        anchor = null,
                        onDismissRequest = {},
                    ) {
                        SideravenMenuPanel(
                            form = SideravenMenuForm.Tablet,
                            modifier = Modifier.testTag("menu.panel"),
                        ) {
                            SideravenMenuHeader("Section")
                            SideravenMenuItem(text = "Row", onClick = {})
                        }
                    }
                }
            }
        }

        val window = composeRule.onNodeWithTag("menu.window").getUnclippedBoundsInRoot()
        val panel = composeRule.onNodeWithTag("menu.panel").getUnclippedBoundsInRoot()
        // 280dp window minus 2 x 12dp tablet margin; the 340dp Wide sidebar width is clamped.
        assertEquals(256f, (panel.right - panel.left).value, 2f)
        assertTrue(panel.left >= window.left)
        assertTrue(panel.right <= window.right)
        assertTrue(panel.top >= window.top)
        assertTrue(panel.bottom <= window.bottom)
        assertTrue((window.right - window.left).value <= 281f)
    }
}
