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
import pt.dweep.sideraven.SIDERAVEN_NOTICE_TIMEOUT_MS
import pt.dweep.sideraven.SideravenNoticeController
import pt.dweep.sideraven.theme.SideravenTheme

/** Ticket 42: the new-tab prompt in the undo prompt style. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w1280dp-h800dp")
class SideravenNoticePromptUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val controller = SideravenNoticeController()

    private fun render() {
        composeRule.setContent {
            SideravenTheme {
                SideravenNoticeHost(controller = controller)
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun `WHEN a notice shows THEN the rounded panel has its message and action button and the action consumes it`() {
        render()
        var switched = 0
        controller.show("New tab opened", "Switch") { switched++ }
        composeRule.waitForIdle()

        composeRule
            .onNodeWithTag(SidebarTestTag.NOTICE_PROMPT, useUnmergedTree = true)
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        composeRule.onNodeWithText("New tab opened").assertIsDisplayed()
        composeRule
            .onNodeWithTag(SidebarTestTag.NOTICE_ACTION, useUnmergedTree = true)
            .assertHasClickAction()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        composeRule.onNodeWithText("Switch").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        assertEquals(1, switched)
        composeRule.onAllNodesWithTag(SidebarTestTag.NOTICE_PROMPT, useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun `WHEN notices are rapid THEN one latest prompt replaces the old text and its action runs once`() {
        render()
        var first = 0
        var latest = 0
        controller.show("New tab opened", "Switch") { first++ }
        controller.show("New private tab opened", "Switch") { latest++ }
        composeRule.waitForIdle()

        composeRule.onAllNodesWithTag(SidebarTestTag.NOTICE_PROMPT, useUnmergedTree = true).assertCountEquals(1)
        composeRule.onNodeWithText("New private tab opened").assertIsDisplayed()
        composeRule.onNodeWithText("New tab opened").assertDoesNotExist()
        composeRule.onNodeWithText("Switch").performClick()
        composeRule.waitForIdle()

        assertEquals(0, first)
        assertEquals(1, latest)
        composeRule.onAllNodesWithTag(SidebarTestTag.NOTICE_PROMPT, useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun `WHEN the timeout passes without action THEN the notice dismisses on its own`() {
        render()
        composeRule.mainClock.autoAdvance = false
        var switched = 0
        controller.show("New tab opened", "Switch") { switched++ }
        Snapshot.sendApplyNotifications()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onNodeWithTag(SidebarTestTag.NOTICE_PROMPT, useUnmergedTree = true).assertIsDisplayed()

        composeRule.mainClock.advanceTimeBy(SIDERAVEN_NOTICE_TIMEOUT_MS + 100)
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.waitForIdle()

        assertEquals(0, switched)
        composeRule.onAllNodesWithTag(SidebarTestTag.NOTICE_PROMPT, useUnmergedTree = true).assertCountEquals(0)
    }
}
