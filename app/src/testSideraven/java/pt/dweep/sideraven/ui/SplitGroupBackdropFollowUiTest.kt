/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import pt.dweep.sideraven.AnimationLevel
import pt.dweep.sideraven.SidebarIntent
import pt.dweep.sideraven.SidebarLook
import pt.dweep.sideraven.SidebarMode
import pt.dweep.sideraven.SidebarTab
import pt.dweep.sideraven.SidebarUiState
import pt.dweep.sideraven.SplitConnector
import pt.dweep.sideraven.theme.SideravenTheme
import kotlin.math.abs

/** Ticket 14: the split backdrop and link mark follow their rows through drag/reorder/scroll. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w1280dp-h800dp")
class SplitGroupBackdropFollowUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var tabs by mutableStateOf(emptyList<SidebarTab>())

    private fun pane(id: String, focused: Boolean = false, below: Boolean = true) =
        SidebarTab(
            id = id,
            title = "Pane ${id.uppercase()}",
            url = "https://$id.example",
            icon = null,
            isSelected = focused,
            split = true,
            splitConnector = if (below) SplitConnector.Below else SplitConnector.Above,
            splitFocused = focused,
        )

    private fun other(n: Int) =
        SidebarTab("x$n", "Other $n", "https://x$n.example", icon = null, isSelected = false)

    private fun render(
        initial: List<SidebarTab>,
        animations: AnimationLevel = AnimationLevel.Full,
    ) {
        tabs = initial
        composeRule.setContent {
            SideravenTheme {
                SidebarContent(
                    state =
                        SidebarUiState(
                            isVisible = true,
                            isPrivate = false,
                            tabs = tabs,
                            mode = SidebarMode.Persistent,
                            look = SidebarLook(animations = animations),
                        ),
                    onIntent = { intent ->
                        if (intent is SidebarIntent.MoveTab) tabs = reorderTabs(tabs, intent)
                    },
                )
            }
        }
        composeRule.waitForIdle()
    }

    /** Applies the display-order move and regathers the split rows like SidebarState does. */
    private fun reorderTabs(
        list: List<SidebarTab>,
        intent: SidebarIntent.MoveTab,
    ): List<SidebarTab> {
        val from = list.indexOfFirst { it.id == intent.tabId }
        if (from < 0 || list.indexOfFirst { it.id == intent.targetTabId } < 0) return list
        val raw = list.toMutableList()
        val dragged = raw.removeAt(from)
        val target = raw.indexOfFirst { it.id == intent.targetTabId }
        if (target < 0) return list
        raw.add(if (intent.movedDown) target + 1 else target, dragged)
        val groupIds = list.filter { it.split }.map { it.id }
        if (groupIds.size < 2) return raw
        val group = raw.filter { it.id in groupIds }
        if (group.size != groupIds.size) return raw
        val others = raw.filter { it.id !in groupIds }
        val anchorId = groupIds.first()
        val anchorIndex = raw.indexOfFirst { it.id == anchorId }
        if (anchorIndex < 0) return raw
        val before = raw.take(anchorIndex).count { it.id !in groupIds }
        return others.take(before) + group + others.drop(before)
    }

    private fun backdrop(): SplitGroupBackdropBounds? =
        composeRule
            .onAllNodesWithTag(SidebarTestTag.SPLIT_BACKDROP, useUnmergedTree = true)
            .fetchSemanticsNodes()
            .firstOrNull()
            ?.config
            ?.getOrNull(SplitGroupBackdropBoundsKey)
            ?.invoke()

    private fun linkCenters(): List<Float> =
        composeRule
            .onAllNodesWithTag(SidebarTestTag.SPLIT_LINK, useUnmergedTree = true)
            .fetchSemanticsNodes()
            .firstOrNull()
            ?.config
            ?.getOrNull(SplitGroupLinkCentersKey)
            ?.invoke()
            .orEmpty()

    private fun rowCenterY(title: String): Float =
        composeRule.onNodeWithContentDescription(title).fetchSemanticsNode().boundsInRoot.center.y

    private fun rowHeight(title: String): Float =
        composeRule.onNodeWithContentDescription(title).fetchSemanticsNode().boundsInRoot.height

    private fun startDrag(title: String, totalDy: Float) {
        composeRule.onNodeWithContentDescription(title).performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            val steps = maxOf(30, abs(totalDy).toInt() / 4)
            repeat(steps) {
                moveBy(Offset(0f, totalDy / steps))
                advanceEventTime(16)
            }
        }
    }

    private fun endDrag(title: String) {
        composeRule.onNodeWithContentDescription(title).performTouchInput { up() }
        composeRule.waitForIdle()
    }

    @Test
    fun `WHEN an unrelated tab is dragged above the group THEN the backdrop and link follow the split rows mid-drag`() {
        render(listOf(pane("a", focused = true), pane("b", below = false), other(1)))

        val before = backdrop()!!
        val beforeCenters = linkCenters()
        val beforeA = rowCenterY("Pane A")
        val beforeB = rowCenterY("Pane B")
        val rowHeight = rowHeight("Pane A")

        startDrag("Other 1", totalDy = -rowHeight * 2.4f)
        composeRule.waitForIdle()

        assertEquals(listOf("x1", "a", "b"), tabs.map { it.id })
        val after = backdrop()!!
        val afterA = rowCenterY("Pane A")
        val afterB = rowCenterY("Pane B")
        val afterLink = linkCenters().single()
        val moved = afterA - beforeA
        assertTrue("split rows should have moved down: $beforeA -> $afterA", moved > rowHeight * 0.8f)
        assertEquals(moved, after.top - before.top, 3f)
        assertEquals(afterB - beforeB, after.top - before.top, 3f)
        assertEquals(afterLink - beforeCenters.single(), after.top - before.top, 3f)
        // The unrelated tab sits outside the rectangle, not inside it.
        assertTrue("other=${rowCenterY("Other 1")} top=${after.top}", rowCenterY("Other 1") < after.top)

        endDrag("Other 1")
        assertEquals(listOf("x1", "a", "b"), tabs.map { it.id })
    }

    @Test
    fun `WHEN an unrelated tab is dragged below the group THEN the backdrop and link follow the split rows mid-drag`() {
        render(listOf(other(1), pane("a", focused = true), pane("b", below = false)))

        val before = backdrop()!!
        val beforeCenters = linkCenters()
        val beforeA = rowCenterY("Pane A")
        val rowHeight = rowHeight("Pane A")

        startDrag("Other 1", totalDy = rowHeight * 2.4f)
        composeRule.waitForIdle()

        assertEquals(listOf("a", "b", "x1"), tabs.map { it.id })
        val after = backdrop()!!
        val afterA = rowCenterY("Pane A")
        val moved = afterA - beforeA
        assertTrue("split rows should have moved up: $beforeA -> $afterA", moved < -rowHeight * 0.8f)
        assertEquals(moved, after.top - before.top, 3f)
        assertEquals(linkCenters().single() - beforeCenters.single(), after.top - before.top, 3f)
        assertTrue("other=${rowCenterY("Other 1")} bottom=${after.bottom}", rowCenterY("Other 1") > after.bottom)

        endDrag("Other 1")
        assertEquals(listOf("a", "b", "x1"), tabs.map { it.id })
    }

    @Test
    fun `WHEN the split group scrolls off view THEN the backdrop and link disappear`() {
        render(listOf(pane("a", focused = true), pane("b", below = false)) + (1..25).map(::other))

        assertTrue(backdrop() != null)
        assertEquals(1, linkCenters().size)

        composeRule.onNodeWithTag(SidebarTestTag.TAB_LIST).performScrollToIndex(25)
        composeRule.waitForIdle()
        assertNull(backdrop())
        assertTrue(linkCenters().isEmpty())
    }

    @Test
    fun `WHEN the split dissolves THEN the backdrop and link go away`() {
        render(listOf(pane("a", focused = true), pane("b", below = false)))

        assertTrue(backdrop() != null)
        tabs = tabs.map { it.copy(split = false, splitConnector = SplitConnector.None, splitFocused = false) }
        composeRule.waitForIdle()
        assertTrue(
            composeRule
                .onAllNodesWithTag(SidebarTestTag.SPLIT_BACKDROP, useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isEmpty(),
        )
    }
}
