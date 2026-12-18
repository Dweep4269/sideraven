/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import mozilla.components.compose.menu.data.MenuItem
import mozilla.components.compose.menu.store.MenuEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import pt.dweep.sideraven.InMemoryTipSeenStore
import pt.dweep.sideraven.SidebarWidth
import pt.dweep.sideraven.SideravenTip
import pt.dweep.sideraven.SideravenTips
import pt.dweep.sideraven.SideravenTipsController
import pt.dweep.sideraven.TIP_AUTO_DISMISS_MS
import pt.dweep.sideraven.TipAnchor
import pt.dweep.sideraven.TipRequest
import pt.dweep.sideraven.TipSurface
import pt.dweep.sideraven.theme.SideravenTheme
import pt.dweep.sideraven.ui.menu.SideravenMenuForm
import pt.dweep.sideraven.ui.menu.SideravenMenuPanel
import pt.dweep.sideraven.ui.menu.SideravenMenuSheet
import pt.dweep.sideraven.ui.menu.SideravenMenuTileGrid

/** Ticket 35: the shared anchored coach-mark bubble, its accessibility and tap pass-through. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w1280dp-h800dp")
class SideravenTipUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `WHEN a tip shows THEN it is a live region with a single Got it button that dismisses it`() {
        var dismissed = 0
        composeRule.setContent {
            SideravenTheme {
                SideravenCoachMarkOverlay(
                    request = TipRequest(SideravenTip.TabScrub, TipAnchor(560, 300, 620, 360), TipSurface.Main),
                    message = "Hold the edge pill, then slide to scrub through tabs. Release to select.",
                    onDismiss = { dismissed++ },
                )
            }
        }
        composeRule.waitForIdle()

        composeRule
            .onNodeWithTag(SidebarTestTag.TIP_BUBBLE, useUnmergedTree = true)
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        composeRule.onNodeWithText("Hold the edge pill, then slide to scrub through tabs. Release to select.").assertIsDisplayed()
        composeRule
            .onNodeWithTag(SidebarTestTag.TIP_DISMISS, useUnmergedTree = true)
            .assertHasClickAction()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .performClick()
        composeRule.waitForIdle()

        assertEquals(1, dismissed)
    }

    @Test
    fun `WHEN the bubble shows THEN it sits near the anchor without covering it`() {
        composeRule.setContent {
            SideravenTheme {
                SideravenCoachMarkOverlay(
                    request = TipRequest(SideravenTip.SplitDivider, TipAnchor(600, 300, 680, 340), TipSurface.Main),
                    message = "Drag to resize. Hold the handle for Expand, Close, Adjust. Drag it to an edge to pull a pane out of the split without closing it.",
                    onDismiss = {},
                )
            }
        }
        composeRule.waitForIdle()

        val bubble = composeRule.onNodeWithTag(SidebarTestTag.TIP_BUBBLE).fetchSemanticsNode().boundsInRoot
        assertTrue("bubble=$bubble", bubble.top >= 340f)
        assertTrue("bubble=$bubble", bubble.left < 680f && bubble.right > 600f)
        assertTrue("bubble stays on screen", bubble.left >= 0f && bubble.right <= 1280f)
    }

    @Test
    fun `WHEN a touch lands outside the bubble THEN it reaches the control underneath`() {
        var clicks = 0
        var active by mutableStateOf<TipRequest?>(TipRequest(SideravenTip.DividerMenu, TipAnchor(700, 300, 760, 360), TipSurface.Main))
        composeRule.setContent {
            SideravenTheme {
                Box(Modifier.fillMaxSize()) {
                    Button(
                        onClick = { clicks++ },
                        modifier = Modifier.offset(40.dp, 40.dp).size(120.dp, 48.dp).testTag("under"),
                    ) {
                        Text("Under")
                    }
                    SideravenCoachMarkOverlay(
                        request = active,
                        message = "Adjust opens the 4-zone overlay to move or swap panes.",
                        onDismiss = { active = null },
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("under").performTouchInput { click() }
        composeRule.waitForIdle()
        assertEquals(1, clicks)
        composeRule.onNodeWithTag(SidebarTestTag.TIP_BUBBLE).assertIsDisplayed()

        composeRule.onNodeWithTag(SidebarTestTag.TIP_DISMISS, useUnmergedTree = true).performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag(SidebarTestTag.TIP_BUBBLE).assertCountEquals(0)
    }

    @Test
    fun `WHEN the tip is left alone THEN it auto-dismisses after the timeout`() {
        composeRule.mainClock.autoAdvance = false
        var dismissed = 0
        composeRule.setContent {
            SideravenTheme {
                SideravenCoachMarkOverlay(
                    request = TipRequest(SideravenTip.TabScrub, TipAnchor(560, 300, 620, 360), TipSurface.Main),
                    message = "Hold the edge pill, then slide to scrub through tabs. Release to select.",
                    onDismiss = { dismissed++ },
                )
            }
        }
        Snapshot.sendApplyNotifications()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onNodeWithTag(SidebarTestTag.TIP_BUBBLE, useUnmergedTree = true).assertIsDisplayed()

        composeRule.mainClock.advanceTimeBy(TIP_AUTO_DISMISS_MS + 100)
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.waitForIdle()

        assertEquals(1, dismissed)
    }

    @Test
    fun `WHEN the 3-dot menu opens THEN the pencil tile requests the menu tip and the sheet shows it`() {
        val controller =
            SideravenTipsController(
                store = InMemoryTipSeenStore(),
                scope = CoroutineScope(Dispatchers.Unconfined),
                ioDispatcher = Dispatchers.Unconfined,
            )
        SideravenTips.attach(controller)
        try {
            composeRule.setContent {
                SideravenTheme {
                    SideravenMenuSheet(
                        form = SideravenMenuForm.Tablet,
                        sidebarWidth = SidebarWidth.Standard,
                        anchor = null,
                        onDismissRequest = {},
                    ) {
                        SideravenMenuPanel(form = SideravenMenuForm.Tablet) {
                            SideravenMenuTileGrid(
                                items = emptyList<MenuItem>(),
                                columns = 4,
                                onEvent = { _: MenuEvent -> },
                                onCustomise = {},
                            )
                        }
                    }
                }
            }
            composeRule.waitForIdle()

            val active = controller.active.value
            assertNotNull(active)
            assertEquals(SideravenTip.MenuCustomise, active?.tip)
            assertEquals(TipSurface.Menu, active?.surface)
            composeRule.onNodeWithText("Tap the pencil to rearrange tiles and rows.").assertIsDisplayed()

            composeRule.onNodeWithTag(SidebarTestTag.TIP_DISMISS, useUnmergedTree = true).performClick()
            composeRule.waitForIdle()
            assertNull(controller.active.value)
        } finally {
            SideravenTips.detach(controller)
        }
    }
}
