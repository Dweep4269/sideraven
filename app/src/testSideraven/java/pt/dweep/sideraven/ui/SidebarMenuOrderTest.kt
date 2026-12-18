/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import pt.dweep.sideraven.SidebarEssential
import pt.dweep.sideraven.SidebarFolder
import pt.dweep.sideraven.SidebarIntent
import pt.dweep.sideraven.SidebarMode
import pt.dweep.sideraven.SidebarPinnedRow
import pt.dweep.sideraven.SidebarPinnedTab
import pt.dweep.sideraven.SidebarSpace
import pt.dweep.sideraven.SidebarTab
import pt.dweep.sideraven.SidebarUiState
import pt.dweep.sideraven.theme.SideravenTheme

/** Menu ordering from before menu 01 stays put outside the deliberate tab-menu change. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w1280dp-h800dp")
class SidebarMenuOrderTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val intents = mutableListOf<SidebarIntent>()

    private fun render(state: SidebarUiState) {
        composeRule.setContent { SideravenTheme { SidebarContent(state = state, onIntent = { intents += it }) } }
    }

    private fun assertTopToBottom(vararg labels: String) {
        val tops =
            labels.map { label ->
                composeRule.onNodeWithText(label).fetchSemanticsNode("$label is missing").boundsInRoot.top
            }
        assertEquals("$labels should appear top to bottom (tops=$tops)", tops.sorted(), tops)
    }

    @Test
    fun `Pinned Tab menu keeps its pre-menu-01 order`() {
        val folder = SidebarFolder("f1", "Work", "💼", depth = 0, expanded = true, count = 1)
        val mail = SidebarPinnedTab("p1", "Mail", "https://mail.example", icon = null, linkedTabId = "m", isSelected = false)
        val news = SidebarPinnedTab("p2", "News", "https://news.example", icon = null, linkedTabId = "n", isSelected = false)
        render(
            SidebarUiState(
                isVisible = true,
                isPrivate = false,
                tabs = emptyList(),
                mode = SidebarMode.Persistent,
                spaces = listOf(SidebarSpace("h", "Home", "🏠", "ember", isCurrent = true, pinnedCount = 2)),
                pinned = listOf(mail, news),
                folders = listOf(folder),
                pinnedRows = listOf(SidebarPinnedRow.FolderRow(folder), SidebarPinnedRow.PinRow(mail, 1), SidebarPinnedRow.PinRow(news, 0)),
            ),
        )

        composeRule.onNodeWithContentDescription("News").performTouchInput { longClick() }

        assertTopToBottom(
            "Reset to pinned URL",
            "Unload",
            "Unload others",
            "Close tab",
            "Rename",
            "Move to folder",
            "More",
            "Unpin",
        )
    }

    @Test
    fun `Essential menu keeps its pre-menu-01 order`() {
        render(
            SidebarUiState(
                isVisible = true,
                isPrivate = false,
                tabs = emptyList(),
                essentials =
                    listOf(
                        SidebarEssential("https://mail.example", "Mail", icon = null, linkedTabId = "m", isSelected = false),
                    ),
            ),
        )

        composeRule.onNodeWithContentDescription("Mail").performTouchInput { longClick() }

        assertTopToBottom(
            "Reset to pinned URL",
            "Unload",
            "Unload others",
            "Close tab",
            "Rename",
            "More",
            "Unpin",
        )
    }

    @Test
    fun `Folder menu keeps its pre-menu-01 order`() {
        val work = SidebarFolder("f1", "Work", "💼", depth = 0, expanded = false, count = 0)
        val personal = SidebarFolder("f2", "Personal", "📁", depth = 0, expanded = false, count = 0)
        render(
            SidebarUiState(
                isVisible = true,
                isPrivate = false,
                tabs = emptyList(),
                mode = SidebarMode.Persistent,
                spaces = listOf(SidebarSpace("h", "Home", "🏠", "ember", isCurrent = true)),
                folders = listOf(work, personal),
                pinnedRows = listOf(SidebarPinnedRow.FolderRow(work), SidebarPinnedRow.FolderRow(personal)),
            ),
        )

        composeRule.onNodeWithContentDescription("Personal").performTouchInput { longClick() }

        assertTopToBottom(
            "Edit folder",
            "Move up",
            "Move down",
            "Delete folder",
        )
    }

    @Test
    fun `Space menu keeps its pre-menu-01 order`() {
        render(
            SidebarUiState(
                isVisible = true,
                isPrivate = false,
                tabs = emptyList(),
                mode = SidebarMode.Persistent,
                spaces =
                    listOf(
                        SidebarSpace("h", "Home", "🏠", "ember", isCurrent = true, pinnedCount = 1, unpinnedCount = 2),
                    ),
            ),
        )

        composeRule.onNodeWithContentDescription("Home").performTouchInput { longClick() }

        assertTopToBottom(
            "Edit space",
            "New folder",
            "Unload space",
            "Close unpinned tabs",
            "Delete space",
        )
    }

    @Test
    fun `Tab menu puts Split with this tab before Close and Close all tabs last`() {
        render(
            SidebarUiState(
                isVisible = true,
                isPrivate = false,
                tabs =
                    listOf(
                        SidebarTab("1", "One", "https://one.example", icon = null, isSelected = true),
                        SidebarTab("2", "Two", "https://two.example", icon = null, isSelected = false),
                    ),
                spaces = listOf(SidebarSpace("h", "Home", "🏠", "ember", isCurrent = true)),
            ),
        )

        composeRule.onNodeWithContentDescription("Two").performTouchInput { longClick() }

        assertTopToBottom(
            "Duplicate tab",
            "Split with this tab",
            "Split below with this tab",
            "Close tab",
            "Close all tabs",
        )
    }

    @Test
    fun `Tab menu Split below with this tab emits a vertical SplitWithTab and Split with this tab stays horizontal`() {
        val splitTab = SidebarTab("2", "Two", "https://two.example", icon = null, isSelected = false)
        render(
            SidebarUiState(
                isVisible = true,
                isPrivate = false,
                tabs = listOf(SidebarTab("1", "One", "https://one.example", icon = null, isSelected = true), splitTab),
                spaces = listOf(SidebarSpace("h", "Home", "🏠", "ember", isCurrent = true)),
            ),
        )

        composeRule.onNodeWithContentDescription("Two").performTouchInput { longClick() }
        composeRule.onNodeWithText("Split below with this tab").performClick()
        composeRule.waitForIdle()
        assertEquals(
            listOf<SidebarIntent>(
                SidebarIntent.SplitWithTab(
                    tabId = "2",
                    orientation = pt.dweep.sideraven.SplitOrientation.Vertical,
                ),
            ),
            intents,
        )
    }
}
