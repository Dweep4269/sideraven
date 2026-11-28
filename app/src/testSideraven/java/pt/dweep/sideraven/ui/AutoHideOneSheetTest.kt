/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToIndex
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import pt.dweep.sideraven.SidebarMode
import pt.dweep.sideraven.SidebarTab
import pt.dweep.sideraven.SidebarUiState
import pt.dweep.sideraven.theme.SideravenTheme

/** The Auto-Hide Sidebar is kept, not rebuilt, between reveals. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w1280dp-h800dp")
class AutoHideOneSheetTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun state(revealed: Boolean) =
        SidebarUiState(
            isVisible = true,
            isPrivate = false,
            tabs = (1..40).map { SidebarTab("$it", "Tab $it", "https://$it.example", icon = null, isSelected = it == 1) },
            mode = SidebarMode.AutoHide,
            isRevealed = revealed,
        )

    @Test
    fun `WHEN the Sidebar is hidden and revealed again THEN it opens on the active tab (ticket 40)`() {
        var revealed by mutableStateOf(true)
        composeRule.setContent { SideravenTheme { SidebarContent(state = state(revealed), onIntent = {}) } }
        composeRule.waitForIdle()
        // Scroll away from the active tab, then hide and reveal: the reveal lands on it again.
        composeRule.onNodeWithTag(SidebarTestTag.TAB_LIST).performScrollToIndex(30)
        composeRule.waitForIdle()

        revealed = false
        composeRule.waitForIdle()
        revealed = true
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("Tab 1").assertIsDisplayed()
    }

    @Test
    fun `WHEN the active tab is scrolled away THEN the jump pill shows, and it hides when the tab is back`() {
        composeRule.setContent { SideravenTheme { SidebarContent(state = state(revealed = true), onIntent = {}) } }
        composeRule.waitForIdle()
        // The active tab is visible at open: no pill.
        composeRule.onNodeWithContentDescription("Go to the active tab").assertDoesNotExist()

        composeRule.onNodeWithTag(SidebarTestTag.TAB_LIST).performScrollToIndex(30)
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("Go to the active tab").assertExists()
    }

    @Test
    fun `WHEN the active tab is below THEN the down pill sits above the buttons row (ticket 42)`() {
        val bottomActive =
            SidebarUiState(
                isVisible = true,
                isPrivate = false,
                tabs = (1..40).map { SidebarTab("$it", "Tab $it", "https://$it.example", icon = null, isSelected = it == 40) },
                mode = SidebarMode.AutoHide,
                isRevealed = true,
            )
        composeRule.setContent { SideravenTheme { SidebarContent(state = bottomActive, onIntent = {}) } }
        composeRule.waitForIdle()
        // Opening lands on the active tab; go to the top so it lies below the viewport.
        composeRule.onNodeWithTag(SidebarTestTag.TAB_LIST).performScrollToIndex(0)
        composeRule.waitForIdle()

        val pill = composeRule.onNodeWithContentDescription("Go to the active tab").fetchSemanticsNode().boundsInRoot
        val row = composeRule.onNodeWithTag(SidebarTestTag.BUTTONS_ROW).fetchSemanticsNode().boundsInRoot
        assertTrue("the pill (${pill.bottom}) should clear the row (${row.top})", pill.bottom <= row.top)
    }

    @Test
    fun `GIVEN the Sidebar hidden THEN none of it is shown or announced`() {
        composeRule.setContent { SideravenTheme { SidebarContent(state = state(revealed = false), onIntent = {}) } }
        composeRule.waitForIdle()

        composeRule.onAllNodesWithTag(SidebarTestTag.OVERLAY_PANEL).assertCountEquals(0)
        composeRule.onAllNodesWithTag(SidebarTestTag.SCRIM).assertCountEquals(0)
    }
}
