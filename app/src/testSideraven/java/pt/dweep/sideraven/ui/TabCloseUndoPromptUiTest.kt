/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui

import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import pt.dweep.sideraven.TAB_CLOSE_UNDO_TIMEOUT_MS
import pt.dweep.sideraven.TabCloseUndoController
import pt.dweep.sideraven.theme.SideravenTheme

/** Ticket 12: the one redesigned tab-close undo prompt. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w1280dp-h800dp")
class TabCloseUndoPromptUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val controller = TabCloseUndoController()

    private fun render() {
        composeRule.setContent {
            SideravenTheme {
                SideravenUndoHost(controller = controller)
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun `WHEN a tab closes THEN the rounded prompt shows with an accessible Undo button that restores`() {
        render()
        var undone = 0
        controller.show("Tab closed") { undone++ }
        composeRule.waitForIdle()

        composeRule
            .onNodeWithTag(SidebarTestTag.UNDO_PROMPT, useUnmergedTree = true)
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        composeRule.onNodeWithText("Tab closed").assertIsDisplayed()
        composeRule
            .onNodeWithTag(SidebarTestTag.UNDO_ACTION, useUnmergedTree = true)
            .assertHasClickAction()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        composeRule.onNodeWithText("Undo").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        assertEquals(1, undone)
        composeRule.onAllNodesWithTag(SidebarTestTag.UNDO_PROMPT, useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun `WHEN closes are rapid THEN one latest prompt replaces the old text and undo runs only the latest`() {
        render()
        var first = 0
        var latest = 0
        controller.show("Tab closed") { first++ }
        controller.show("Closed 2 tabs") { latest++ }
        composeRule.waitForIdle()

        composeRule.onAllNodesWithTag(SidebarTestTag.UNDO_PROMPT, useUnmergedTree = true).assertCountEquals(1)
        composeRule.onNodeWithText("Closed 2 tabs").assertIsDisplayed()
        composeRule.onNodeWithText("Tab closed").assertDoesNotExist()
        composeRule.onNodeWithText("Undo").performClick()
        composeRule.waitForIdle()

        assertEquals(0, first)
        assertEquals(1, latest)
        composeRule.onAllNodesWithTag(SidebarTestTag.UNDO_PROMPT, useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun `WHEN the timeout passes without undo THEN the prompt dismisses on its own`() {
        render()
        composeRule.mainClock.autoAdvance = false
        var undone = 0
        controller.show("Tab closed") { undone++ }
        Snapshot.sendApplyNotifications()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onNodeWithTag(SidebarTestTag.UNDO_PROMPT, useUnmergedTree = true).assertIsDisplayed()

        composeRule.mainClock.advanceTimeBy(TAB_CLOSE_UNDO_TIMEOUT_MS + 100)
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.waitForIdle()

        assertEquals(0, undone)
        composeRule.onAllNodesWithTag(SidebarTestTag.UNDO_PROMPT, useUnmergedTree = true).assertCountEquals(0)
    }
}
