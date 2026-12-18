/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import pt.dweep.sideraven.SidebarInactiveSection
import pt.dweep.sideraven.SidebarIntent
import pt.dweep.sideraven.SidebarMode
import pt.dweep.sideraven.SidebarTab
import pt.dweep.sideraven.SidebarTabDragGate
import pt.dweep.sideraven.SidebarTabDragRegion
import pt.dweep.sideraven.SidebarUiState
import pt.dweep.sideraven.SplitGroup
import pt.dweep.sideraven.SplitPaneListener
import pt.dweep.sideraven.SplitPanes
import pt.dweep.sideraven.theme.SideravenTheme

/** Ticket 27: tab-drag X regions and content-drag drop state. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w1280dp-h800dp")
class SidebarTabDragGateUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @After
    fun tearDown() {
        SplitPanes.active = null
        SidebarTabDragGate.clear()
    }

    private class FakeSplitListener(
        var dragResult: Boolean = true,
        var dropResult: Boolean = false,
    ) : SplitPaneListener {
        val dragCalls = mutableListOf<Pair<Float, Float>>()
        val dropCalls = mutableListOf<Pair<Float, Float>>()
        var dragEnds = 0

        override fun pinPanes(group: SplitGroup) = Unit

        override fun unpinPanes() = Unit

        override fun onTabsLeaving(tabIds: Collection<String>) = Unit

        override fun onActionApplied() = Unit

        override fun onSidebarTabDrag(
            tabId: String,
            windowX: Float,
            windowY: Float,
        ): Boolean {
            dragCalls += windowX to windowY
            return dragResult
        }

        override fun onSidebarTabDrop(
            tabId: String,
            windowX: Float,
            windowY: Float,
        ): Boolean {
            dropCalls += windowX to windowY
            return dropResult
        }

        override fun onSidebarTabDragEnd() {
            dragEnds++
        }
    }

    private val state =
        SidebarUiState(
            isVisible = true,
            isPrivate = false,
            tabs =
                listOf(
                    SidebarTab("t1", "Tab one", "https://1.example", icon = null, isSelected = true),
                    SidebarTab("t2", "Tab two", "https://2.example", icon = null, isSelected = false),
                ),
            inactive =
                SidebarInactiveSection(
                    tabs = listOf(SidebarTab("old", "Old tab", "https://old.example", icon = null, isSelected = false)),
                    expanded = true,
                ),
        )

    private fun render(
        intents: MutableList<SidebarIntent>,
        sidebarState: SidebarUiState = state,
        captures: MutableList<Boolean> = mutableListOf(),
    ) {
        composeRule.setContent {
            SideravenTheme {
                Box(Modifier.fillMaxSize()) {
                    SidebarContent(
                        state = sidebarState,
                        onIntent = { intents += it },
                        onDragCaptureChanged = { captures += it },
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun `a tab dragged out of a revealed Auto-Hide overlay resolves content instead of being blocked (ticket 45)`() {
        val listener = FakeSplitListener()
        SplitPanes.active = listener
        val intents = mutableListOf<SidebarIntent>()
        val captures = mutableListOf<Boolean>()
        render(intents, state.copy(mode = SidebarMode.AutoHide, isRevealed = true), captures)

        composeRule.onNodeWithContentDescription("Old tab").performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            moveBy(Offset(-20f, -10f))
            advanceEventTime(16)
            repeat(16) {
                moveBy(Offset(30f, 0f))
                advanceEventTime(16)
            }
        }
        composeRule.waitForIdle()
        assertTrue("leaving the revealed panel should resolve content targets", listener.dragCalls.isNotEmpty())
        assertTrue(listener.dragCalls.all { it.first > 280f })
        assertEquals(listOf(true), captures)
        composeRule.onNodeWithTag(SidebarTestTag.DRAG_GHOST).assertExists()

        composeRule.onNodeWithContentDescription("Old tab").performTouchInput { up() }
        composeRule.waitForIdle()
        assertEquals(listOf(true, false), captures)
        assertTrue(
            "dropping outside a revealed overlay dismisses it",
            intents.contains(SidebarIntent.Dismiss),
        )
    }

    @Test
    fun `a tab dragged out of a revealed overlay and back inside keeps the Sidebar open (ticket 45)`() {
        val listener = FakeSplitListener()
        SplitPanes.active = listener
        val intents = mutableListOf<SidebarIntent>()
        val captures = mutableListOf<Boolean>()
        render(intents, state.copy(mode = SidebarMode.AutoHide, isRevealed = true), captures)

        composeRule.onNodeWithContentDescription("Old tab").performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            moveBy(Offset(-20f, -10f))
            advanceEventTime(16)
            repeat(16) {
                moveBy(Offset(30f, 0f))
                advanceEventTime(16)
            }
        }
        composeRule.waitForIdle()
        assertTrue(listener.dragCalls.isNotEmpty())

        composeRule.onNodeWithContentDescription("Old tab").performTouchInput {
            repeat(16) {
                moveBy(Offset(-30f, 0f))
                advanceEventTime(16)
            }
        }
        composeRule.waitForIdle()
        assertTrue("returning inside the panel ends content targeting", listener.dragEnds > 0)

        composeRule.onNodeWithContentDescription("Old tab").performTouchInput { up() }
        composeRule.waitForIdle()
        assertEquals(listOf(true, false), captures)
        assertFalse(intents.contains(SidebarIntent.Dismiss))
    }

    @Test
    fun `a docked Collapsed Sidebar tab drag resolves content past the 56dp strip (ticket 45)`() {
        val listener = FakeSplitListener()
        SplitPanes.active = listener
        val intents = mutableListOf<SidebarIntent>()
        val captures = mutableListOf<Boolean>()
        render(intents, state.copy(mode = SidebarMode.Collapsed, isRevealed = false), captures)

        composeRule.onNodeWithContentDescription("Tab two").performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            moveBy(Offset(-5f, -10f))
            advanceEventTime(16)
            repeat(16) {
                moveBy(Offset(30f, 0f))
                advanceEventTime(16)
            }
        }
        composeRule.waitForIdle()
        assertTrue("dragging past the Collapsed strip should resolve content", listener.dragCalls.isNotEmpty())
        assertTrue(listener.dragCalls.all { it.first > 56f })
        assertEquals(listOf(true), captures)

        composeRule.onNodeWithContentDescription("Tab two").performTouchInput { up() }
        composeRule.waitForIdle()
        assertEquals(listOf(true, false), captures)
        assertFalse(intents.contains(SidebarIntent.Dismiss))
    }

    @Test
    fun `content drag resolves only after leaving the sidebar panel for content`() {
        val listener = FakeSplitListener()
        SplitPanes.active = listener
        val intents = mutableListOf<SidebarIntent>()
        render(intents)

        composeRule.onNodeWithContentDescription("Old tab").performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            moveBy(Offset(-20f, -10f))
            advanceEventTime(16)
        }
        composeRule.waitForIdle()
        assertTrue("panel drags must not resolve content targets", listener.dragCalls.isEmpty())

        composeRule.onNodeWithContentDescription("Old tab").performTouchInput {
            repeat(14) {
                moveBy(Offset(30f, 0f))
                advanceEventTime(16)
            }
        }
        composeRule.waitForIdle()
        assertTrue("dragging outside the panel should resolve content", listener.dragCalls.isNotEmpty())
        assertTrue(listener.dragCalls.all { it.first > 280f })

        composeRule.onNodeWithContentDescription("Old tab").performTouchInput { up() }
        composeRule.waitForIdle()
        assertTrue(listener.dragEnds > 0)
    }

    @Test
    @Config(qualifiers = "w360dp-h800dp")
    fun `a phone tab drag ghost and content target follow the thumb while the overlay tucks (ticket 52)`() {
        val listener = FakeSplitListener(dropResult = true)
        SplitPanes.active = listener
        val intents = mutableListOf<SidebarIntent>()
        val captures = mutableListOf<Boolean>()
        render(intents, state.copy(mode = SidebarMode.AutoHide, isRevealed = true), captures)
        val row = composeRule.onNodeWithContentDescription("Old tab").fetchSemanticsNode().boundsInRoot
        val downX = row.width - 30f
        val downY = row.height / 2f
        val expected = Offset(row.left + downX - 10f + 80f + 24f, row.top + downY - 4f)

        composeRule.onNodeWithContentDescription("Old tab").performTouchInput {
            down(Offset(downX, downY))
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            moveBy(Offset(-10f, -4f))
            advanceEventTime(16)
            moveBy(Offset(80f, 0f))
            advanceEventTime(16)
            repeat(12) {
                moveBy(Offset(2f, 0f))
                advanceEventTime(16)
            }
        }
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(300)

        assertTrue("dragging outside the panel resolves content targets", listener.dragCalls.isNotEmpty())
        assertEquals("content targeting stays on while the overlay tucks", 0, listener.dragEnds)
        val lastDrag = listener.dragCalls.last()
        assertEquals("snap target follows the thumb", expected.x, lastDrag.first, 2f)
        assertEquals(expected.y, lastDrag.second, 2f)
        val ghost = composeRule.onNodeWithTag(SidebarTestTag.DRAG_GHOST).fetchSemanticsNode().boundsInRoot
        assertEquals("ghost centre follows the thumb", expected.x, ghost.center.x, 4f)
        assertEquals(expected.y, ghost.center.y, 4f)
        assertEquals(listOf(true), captures)

        composeRule.onNodeWithContentDescription("Old tab").performTouchInput { up() }
        composeRule.waitForIdle()
        assertEquals(expected.x, listener.dropCalls.last().first, 2f)
        assertEquals(listOf(true, false), captures)
        assertTrue("dropping outside dismisses the overlay", intents.contains(SidebarIntent.Dismiss))
    }

    @Test
    @Config(qualifiers = "w360dp-h800dp")
    fun `a phone tab drag stays tucked and resolves content targets back over the old panel area (ticket 52)`() {
        val listener = FakeSplitListener(dropResult = true)
        SplitPanes.active = listener
        val intents = mutableListOf<SidebarIntent>()
        val captures = mutableListOf<Boolean>()
        render(intents, state.copy(mode = SidebarMode.AutoHide, isRevealed = true), captures)
        val row = composeRule.onNodeWithContentDescription("Old tab").fetchSemanticsNode().boundsInRoot
        val start = Offset(row.left + row.width / 2f, row.top + row.height / 2f)

        composeRule.onNodeWithContentDescription("Old tab").performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            moveBy(Offset(20f, 0f))
            advanceEventTime(16)
            moveBy(Offset(180f, 0f))
            advanceEventTime(16)
        }
        composeRule.waitForIdle()
        val outX = listener.dragCalls.last().first
        assertEquals(start.x + 200f, outX, 2f)
        assertTrue("leaving the 280dp panel resolves content", outX > 280f)
        assertEquals(0, listener.dragEnds)

        composeRule.onNodeWithContentDescription("Old tab").performTouchInput {
            repeat(24) {
                moveBy(Offset(-10f, 0f))
                advanceEventTime(16)
            }
        }
        composeRule.waitForIdle()
        val backX = listener.dragCalls.last().first
        assertEquals("content targeting follows the thumb back over the old panel", start.x - 40f, backX, 2f)
        assertEquals("the overlay stays tucked for the rest of the drag", 0, listener.dragEnds)
        assertEquals(SidebarTabDragRegion.Content, SidebarTabDragGate.regionAtWindowX(backX))
        val ghost = composeRule.onNodeWithTag(SidebarTestTag.DRAG_GHOST).fetchSemanticsNode().boundsInRoot
        assertEquals(backX, ghost.center.x, 4f)
        assertTrue(listener.dropCalls.isEmpty())

        composeRule.onNodeWithContentDescription("Old tab").performTouchInput { up() }
        composeRule.waitForIdle()
        assertEquals(start.x - 40f, listener.dropCalls.last().first, 2f)
        assertEquals(listOf(true, false), captures)
        assertTrue("dropping outside dismisses the overlay", intents.contains(SidebarIntent.Dismiss))
    }

    @Test
    @Config(qualifiers = "w360dp-h800dp")
    fun `cancelling a phone tab drag outside restores the overlay without dismissing it (ticket 52)`() {
        val listener = FakeSplitListener()
        SplitPanes.active = listener
        val intents = mutableListOf<SidebarIntent>()
        val captures = mutableListOf<Boolean>()
        render(intents, state.copy(mode = SidebarMode.AutoHide, isRevealed = true), captures)

        composeRule.onNodeWithContentDescription("Old tab").performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            moveBy(Offset(20f, 0f))
            advanceEventTime(16)
            moveBy(Offset(180f, 0f))
            advanceEventTime(16)
        }
        composeRule.waitForIdle()
        assertTrue(listener.dragCalls.isNotEmpty())

        composeRule.onNodeWithContentDescription("Old tab").performTouchInput { cancel() }
        composeRule.waitForIdle()
        assertEquals(listOf(true, false), captures)
        assertFalse(intents.contains(SidebarIntent.Dismiss))
        assertTrue(listener.dragEnds > 0)
    }

    @Test
    fun `a drop off the content target resets content drag and keeps the normal sidebar drop`() {
        val listener = FakeSplitListener(dragResult = true, dropResult = false)
        SplitPanes.active = listener
        val intents = mutableListOf<SidebarIntent>()
        render(intents)

        composeRule.onNodeWithContentDescription("Old tab").performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            val steps = 24
            repeat(steps) {
                moveBy(Offset(300f / steps, -120f / steps))
                advanceEventTime(16)
            }
        }
        composeRule.waitForIdle()
        assertTrue(listener.dragCalls.isNotEmpty())
        composeRule.onNodeWithContentDescription("Old tab").performTouchInput { up() }
        composeRule.waitForIdle()

        assertTrue(listener.dropCalls.isNotEmpty())
        assertEquals(
            listOf<SidebarIntent>(SidebarIntent.ReactivateTab("old")),
            intents,
        )
    }
}
