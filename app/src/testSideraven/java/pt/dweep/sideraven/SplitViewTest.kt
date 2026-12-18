/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import androidx.test.ext.junit.runners.AndroidJUnit4
import mozilla.components.browser.state.state.BrowserState
import mozilla.components.browser.state.state.TabSessionState
import mozilla.components.browser.state.state.createTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Stage A's split group: a persistent pair of pane tabs, a derived displayed state, and focus that only
 * selects a pane — it never reorders the panes.
 */
@RunWith(AndroidJUnit4::class)
class SplitViewTest {
    private val tabA = createTab("https://a.example", id = "a")
    private val tabB = createTab("https://b.example", id = "b")
    private val tabC = createTab("https://c.example", id = "c")

    @Before
    fun setUp() {
        SplitView.attach(SplitGroupStore(InMemorySettingsBackend()))
    }

    private fun state(
        selected: String?,
        tabs: List<TabSessionState> = listOf(tabA, tabB, tabC),
    ) = BrowserState(tabs = tabs, selectedTabId = selected)

    @Test
    fun `WHEN a split starts THEN it creates a two-pane group with the first tab on the left`() {
        assertNull(SplitView.group.value)

        SplitView.start("a", "b")

        val group = SplitView.group.value!!
        assertEquals(listOf("a", "b"), group.paneIds)
        assertEquals(SplitOrientation.Horizontal, group.orientation)
        assertEquals(0.5f, group.ratio, 0.001f)
        assertEquals(setOf("a", "b"), SplitView.tabIds())
    }

    @Test
    fun `WHEN a split starts with the same tab twice THEN there is no group`() {
        SplitView.start("a", "a")

        assertNull(SplitView.group.value)
    }

    @Test
    fun `GIVEN a group and its tabs WHEN the selected tab is a pane tab THEN the split is displayed`() {
        SplitView.start("a", "b")

        assertTrue(SplitView.displayed(state("a")))
        assertTrue(SplitView.displayed(state("b")))
    }

    @Test
    fun `GIVEN a group WHEN the selected tab is outside or a pane tab is missing THEN the split is hidden and the group stays`() {
        SplitView.start("a", "b")

        assertFalse(SplitView.displayed(state("c")))
        assertFalse(SplitView.displayed(state(null)))
        assertFalse(SplitView.displayed(state("a", tabs = listOf(tabA, tabC))))
        assertEquals(listOf("a", "b"), SplitView.group.value?.paneIds)
    }

    @Test
    fun `WHEN selection leaves and returns to the group THEN the split hides and comes back with the same panes`() {
        SplitView.start("a", "b")

        assertFalse(SplitView.displayed(state("c")))
        assertEquals(listOf("a", "b"), SplitView.group.value?.paneIds)

        assertTrue(SplitView.displayed(state("b")))
        assertEquals(listOf("a", "b"), SplitView.group.value?.paneIds)
    }

    @Test
    fun `WHEN focus moves between the panes THEN focusedPane names the pane and the order never changes`() {
        SplitView.start("a", "b")

        assertEquals(0, SplitView.focusedPane("a"))
        assertEquals(1, SplitView.focusedPane("b"))
        assertNull(SplitView.focusedPane("c"))
        assertNull(SplitView.focusedPane(null))
        assertEquals(listOf("a", "b"), SplitView.group.value?.paneIds)
    }

    @Test
    fun `WHEN the group is dissolved THEN it is gone and selecting its tabs does not bring it back`() {
        SplitView.start("a", "b")

        SplitView.dissolve()

        assertNull(SplitView.group.value)
        assertFalse(SplitView.displayed(state("a")))
        assertTrue(SplitView.tabIds().isEmpty())
    }

    @Test
    fun `WHEN the split stops THEN the group is dissolved`() {
        SplitView.start("a", "b")

        SplitView.stop()

        assertNull(SplitView.group.value)
    }

    @Test
    fun `WHEN the ratio changes THEN the group keeps its pane order and the new ratio`() {
        SplitView.start("a", "b")

        SplitView.setRatio(0.62f)

        assertEquals(0.62f, SplitView.group.value?.ratio ?: 0f, 0.001f)
        assertEquals(listOf("a", "b"), SplitView.group.value?.paneIds)
    }

    @Test
    fun `WHEN the split starts and its ratio changes THEN both are saved to the store`() {
        val prefs = InMemorySettingsBackend()
        SplitView.attach(SplitGroupStore(prefs))

        SplitView.start("a", "b")
        SplitView.setRatio(0.62f)

        val saved = SplitGroupStore(prefs).group.value!!
        assertEquals(listOf("a", "b"), saved.paneIds)
        assertEquals(0.62f, saved.ratio, 0.001f)
    }

    @Test
    fun `WHEN the group is dissolved THEN the saved group is cleared`() {
        val prefs = InMemorySettingsBackend()
        SplitView.attach(SplitGroupStore(prefs))
        SplitView.start("a", "b")

        SplitView.dissolve()

        assertNull(SplitGroupStore(prefs).group.value)
    }

    @Test
    fun `WHEN a third pane is added THEN the group has three panes with equal ratios and ignores a fourth or duplicate`() {
        SplitView.start("a", "b")

        assertTrue(SplitView.addPane("c"))
        val group = SplitView.group.value!!
        assertEquals(listOf("a", "b", "c"), group.paneIds)
        assertEquals(equalSplitRatios(3), group.ratios)
        assertFalse(SplitView.addPane("d"))
        assertFalse(SplitView.addPane("b"))
        assertEquals(listOf("a", "b", "c"), SplitView.group.value!!.paneIds)
    }

    @Test
    fun `WHEN one pane is removed from three THEN the split keeps two panes with normalised remaining ratios`() {
        SplitView.attach(SplitGroupStore(InMemorySettingsBackend()))
        SplitView.start("a", "b")
        SplitView.addPane("c")
        SplitView.setRatios(listOf(0.25f, 0.75f))

        assertTrue(SplitView.removePane("b"))

        val group = SplitView.group.value!!
        assertEquals(listOf("a", "c"), group.paneIds)
        assertEquals(0.25f / (0.25f + 0.25f), group.ratios.single(), 0.001f)
    }

    @Test
    fun `WHEN a pane is removed from two THEN the split dissolves`() {
        SplitView.start("a", "b")

        assertTrue(SplitView.removePane("a"))

        assertNull(SplitView.group.value)
    }

    @Test
    fun `WHEN the orientation or boundary ratios change THEN they are saved to the store`() {
        val prefs = InMemorySettingsBackend()
        SplitView.attach(SplitGroupStore(prefs))
        SplitView.start("a", "b")
        SplitView.addPane("c")

        SplitView.setOrientation(SplitOrientation.Vertical)
        SplitView.setRatios(listOf(0.3f, 0.7f))
        SplitView.setBoundaryRatio(1, 0.8f)

        val saved = SplitGroupStore(prefs).group.value!!
        assertEquals(SplitOrientation.Vertical, saved.orientation)
        assertEquals(listOf(0.3f, 0.8f), saved.ratios)
    }

    @Test
    fun `WHEN removing one of three panes THEN focus picks the next remaining pane or the previous at the end`() {
        assertEquals("b", SplitView.paneToFocusAfterRemoving(listOf("a", "b", "c"), "a"))
        assertEquals("c", SplitView.paneToFocusAfterRemoving(listOf("a", "b", "c"), "b"))
        assertEquals("b", SplitView.paneToFocusAfterRemoving(listOf("a", "b", "c"), "c"))
        assertNull(SplitView.paneToFocusAfterRemoving(listOf("a", "b", "c"), "d"))
    }

    @Test
    fun `WHEN a snap target is applied THEN the group is reordered, orientation changes, shares persist`() {
        val prefs = InMemorySettingsBackend()
        SplitView.attach(SplitGroupStore(prefs))
        SplitView.start("a", "b")
        SplitView.addPane("c")
        SplitView.setRatios(listOf(0.2f, 0.8f))

        assertTrue(SplitView.applySnapTarget(SplitSnapZone.Top, "c"))

        val group = SplitView.group.value!!
        assertEquals(listOf("c", "a", "b"), group.paneIds)
        assertEquals(SplitOrientation.Vertical, group.orientation)
        val shares = group.areaFractions()
        assertEquals(0.2f, shares.getValue("c"), 0.001f)
        assertEquals(0.2f, shares.getValue("a"), 0.001f)
        assertEquals(0.6f, shares.getValue("b"), 0.001f)
        assertEquals(group, SplitGroupStore(prefs).group.value)
        assertFalse(SplitView.applySnapTarget(SplitSnapZone.Top, "c"))
    }

    @Test
    fun `WHEN a three-pane Move chooses a target THEN those two panes swap, ratios persist and invalid targets do nothing`() {
        val prefs = InMemorySettingsBackend()
        SplitView.attach(SplitGroupStore(prefs))
        SplitView.start("a", "b")
        SplitView.addPane("c")
        SplitView.setRatios(listOf(0.25f, 0.75f))

        assertTrue(SplitView.swapPaneWith("a", "c"))

        val group = SplitView.group.value!!
        assertEquals(listOf("c", "b", "a"), group.paneIds)
        assertEquals(listOf(0.25f, 0.75f), group.ratios)
        assertEquals(group, SplitGroupStore(prefs).group.value)
        assertFalse(SplitView.swapPaneWith("c", "c"))
        assertFalse(SplitView.swapPaneWith("c", "missing"))
        assertEquals(listOf("c", "b", "a"), SplitView.group.value!!.paneIds)
    }

    @Test
    fun `WHEN a flat three-pane boundary ratio changes THEN only the adjacent panes move and the other boundary stays`() {
        val prefs = InMemorySettingsBackend()
        SplitView.attach(SplitGroupStore(prefs))
        SplitView.start("a", "b")
        SplitView.addPane("c")
        SplitView.setRatios(listOf(0.25f, 0.7f))

        SplitView.setBoundaryRatio(0, 0.4f)

        val first = SplitView.group.value!!
        assertEquals(listOf(0.4f, 0.7f), first.ratios)
        val firstShares = first.areaFractions()
        assertEquals(0.4f, firstShares.getValue("a"), 0.001f)
        assertEquals(0.3f, firstShares.getValue("b"), 0.001f)
        assertEquals(0.3f, firstShares.getValue("c"), 0.001f)
        assertEquals(first, SplitGroupStore(prefs).group.value)

        SplitView.setRatios(listOf(0.25f, 0.7f))
        SplitView.setBoundaryRatio(1, 0.85f)

        val second = SplitView.group.value!!
        assertEquals(listOf(0.25f, 0.85f), second.ratios)
        val secondShares = second.areaFractions()
        assertEquals(0.25f, secondShares.getValue("a"), 0.001f)
        assertEquals(0.60f, secondShares.getValue("b"), 0.001f)
        assertEquals(0.15f, secondShares.getValue("c"), 0.001f)
    }

    @Test
    fun `WHEN the selected tab disappears on restore THEN selection falls back to a valid tab`() {
        assertEquals("a", splitSelectionAfterRestore(selectedTabId = "a", availableTabIds = listOf("a", "b")))
        assertEquals("a", splitSelectionAfterRestore(selectedTabId = "c", availableTabIds = listOf("a", "b")))
        assertEquals("a", splitSelectionAfterRestore(selectedTabId = "missing", availableTabIds = listOf("a", "b")))
        assertEquals("a", splitSelectionAfterRestore(selectedTabId = null, availableTabIds = listOf("a", "b")))
        assertNull(splitSelectionAfterRestore(selectedTabId = "missing", availableTabIds = emptyList()))
    }

    @Test
    fun `THEN ratios stay valid through add, remove, orientation and snap changes`() {
        SplitView.attach(SplitGroupStore(InMemorySettingsBackend()))
        SplitView.start("a", "b")
        SplitView.addPane("c")
        SplitView.setRatios(listOf(0.2f, 0.8f))
        SplitView.setOrientation(SplitOrientation.Vertical)
        SplitView.applySnapTarget(SplitSnapZone.Left, "c")
        SplitView.removePane("b")

        val group = SplitView.group.value!!
        assertEquals(listOf("c", "a"), group.paneIds)
        assertEquals(SplitOrientation.Horizontal, group.orientation)
        assertEquals(1, group.ratios.size)
        assertTrue(group.ratios.single() > 0f && group.ratios.single() < 1f)
    }

    @Test
    fun `GIVEN a persisted group WHEN a new process attaches the store THEN the same group and sides return`() {
        val prefs = InMemorySettingsBackend()
        SplitGroupStore(prefs).group.set(SplitGroup(listOf("a", "b"), SplitOrientation.Vertical, 0.62f))

        SplitView.attach(SplitGroupStore(prefs))

        val restored = SplitView.group.value!!
        assertEquals(listOf("a", "b"), restored.paneIds)
        assertEquals(SplitOrientation.Vertical, restored.orientation)
        assertEquals(0.62f, restored.ratio, 0.001f)
        assertTrue(SplitView.displayed(state("b")))
    }

    @Test
    fun `GIVEN a persisted three-pane group WHEN a new process attaches THEN panes, orientation and ratios return`() {
        val prefs = InMemorySettingsBackend()
        SplitGroupStore(prefs).group.set(
            SplitGroup(listOf("a", "b", "c"), SplitOrientation.Vertical, listOf(0.3f, 0.7f)),
        )

        SplitView.attach(SplitGroupStore(prefs))

        val restored = SplitView.group.value!!
        assertEquals(listOf("a", "b", "c"), restored.paneIds)
        assertEquals(SplitOrientation.Vertical, restored.orientation)
        assertEquals(listOf(0.3f, 0.7f), restored.ratios)
        assertEquals(2, SplitView.focusedPane("c"))
        assertTrue(SplitView.displayed(state("c")))
    }
}
