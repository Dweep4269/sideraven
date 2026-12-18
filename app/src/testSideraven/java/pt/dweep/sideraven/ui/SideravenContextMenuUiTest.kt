/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import pt.dweep.sideraven.SideravenContextMenuEntry
import pt.dweep.sideraven.theme.SideravenTheme
import pt.dweep.sideraven.ui.menu.SideravenContextMenuContent
import pt.dweep.sideraven.ui.menu.SideravenContextMenuTestTag
import pt.dweep.sideraven.ui.menu.sideravenMenuColors
import kotlin.math.max
import kotlin.math.min

/** Ticket 41: the Sideraven-styled link/image long-press menu. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w1280dp-h800dp")
class SideravenContextMenuUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val entries =
        listOf(
            SideravenContextMenuEntry("mozac.feature.contextmenu.open_in_new_tab", "Open link in new tab"),
            SideravenContextMenuEntry("mozac.feature.contextmenu.copy_link", "Copy link"),
        )

    @Test
    fun `WHEN a link menu shows THEN the title and action rows appear and selecting a row returns its id`() {
        var selected: String? = null
        composeRule.setContent {
            SideravenTheme {
                SideravenContextMenuContent(
                    title = "https://example.com/article",
                    entries = entries,
                    onSelect = { selected = it },
                    onDismiss = {},
                )
            }
        }

        composeRule.onNodeWithText("https://example.com/article").assertIsDisplayed()
        composeRule.onNodeWithTag(SideravenContextMenuTestTag.PANEL, useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Open link in new tab").assertIsDisplayed()
        composeRule
            .onNodeWithTag(SideravenContextMenuTestTag.item("mozac.feature.contextmenu.copy_link"))
            .assertHasClickAction()
            .performClick()

        assertEquals("mozac.feature.contextmenu.copy_link", selected)
    }

    @Test
    fun `WHEN the outside area is tapped THEN the menu dismisses but taps inside the panel do not`() {
        var dismissed = 0
        composeRule.setContent {
            SideravenTheme {
                SideravenContextMenuContent(
                    title = "https://example.com/article",
                    entries = entries,
                    onSelect = {},
                    onDismiss = { dismissed++ },
                )
            }
        }

        composeRule
            .onNodeWithTag(SideravenContextMenuTestTag.PANEL, useUnmergedTree = true)
            .performTouchInput { click(Offset(5f, 5f)) }
        assertEquals(0, dismissed)

        composeRule
            .onNodeWithTag(SideravenContextMenuTestTag.SCRIM)
            .performTouchInput { click(Offset(5f, 5f)) }
        assertEquals(1, dismissed)
    }

    @Test
    fun `THEN the panel keeps readable contrast on light dark Private Darkest and Space accents`() {
        val captured = mutableListOf<pt.dweep.sideraven.ui.menu.SideravenMenuColors>()
        composeRule.setContent {
            Column {
                SideravenTheme(darkTheme = false) { captured += sideravenMenuColors() }
                SideravenTheme(darkTheme = true) { captured += sideravenMenuColors() }
                SideravenTheme(darkTheme = true, isPrivate = true) { captured += sideravenMenuColors() }
                SideravenTheme(darkTheme = true, pureBlack = true) { captured += sideravenMenuColors() }
                SideravenTheme(darkTheme = true, spaceAccent = "purple") { captured += sideravenMenuColors() }
            }
        }
        composeRule.waitForIdle()
        assertEquals(5, captured.size)
        captured.forEach { colors ->
            assertTrue("panel text must meet 4.5:1", contrast(colors.text, colors.panel) >= 4.5f)
            assertTrue("supporting text must meet 4.5:1", contrast(colors.supportingText, colors.panel) >= 4.5f)
        }
    }

    private fun contrast(
        a: Color,
        b: Color,
    ): Float {
        val l1 = a.luminance() + 0.05f
        val l2 = b.luminance() + 0.05f
        return max(l1, l2) / min(l1, l2)
    }
}
