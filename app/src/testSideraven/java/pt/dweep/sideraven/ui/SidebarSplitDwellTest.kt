/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.Assert.assertFalse
import pt.dweep.sideraven.SidebarIntent
import pt.dweep.sideraven.SidebarIntentHandler
import pt.dweep.sideraven.SidebarMode
import pt.dweep.sideraven.SidebarTabDragGate
import pt.dweep.sideraven.SidebarTabDragRegion
import pt.dweep.sideraven.SidebarUiState
import pt.dweep.sideraven.sidebarTabDragOverlayCoversContent
import pt.dweep.sideraven.sidebarTabDragRegion
import pt.dweep.sideraven.sidebarTabDragTucksOverlay

/** Ticket 15: drag-to-split dwell classification for tab rows and split groups. */
@RunWith(AndroidJUnit4::class)
class SidebarSplitDwellTest {
    private val rows =
        listOf(
            SidebarDropRow(tabId = "t1", inactive = false, offset = 0f, size = 48f),
            SidebarDropRow(tabId = "t2", inactive = false, offset = 50f, size = 48f),
            SidebarDropRow(tabId = "old", inactive = true, offset = 150f, size = 48f),
        )

    @Test
    fun `the dwell is about 400ms and starts only when actually over a target`() {
        assertTrue(SIDEBAR_SPLIT_DWELL_MS in 350L..450L)
        assertEquals(
            SidebarDwellTarget.RowSplit(firstTabId = "t2"),
            sidebarSplitDwellTarget("old", 70f, rows, emptyList(), selectedTabId = "t2"),
        )
        assertNull(sidebarSplitDwellTarget("old", 300f, rows, emptyList(), selectedTabId = "t2"))
        assertNull(sidebarSplitDwellTarget("old", 170f, rows, emptyList(), selectedTabId = "t2"))
        assertNull(sidebarSplitDwellTarget("t1", 20f, rows, emptyList(), selectedTabId = "t1"))
        assertEquals(
            SidebarDwellTarget.RowSplit(firstTabId = "t1", secondTabId = "t2"),
            sidebarSplitDwellTarget("t1", 70f, rows, emptyList(), selectedTabId = "t1"),
        )
    }

    @Test
    fun `active over active dwell keeps the focused tab first with the target second and follows reorder bands`() {
        assertEquals(
            SidebarDwellTarget.RowSplit(firstTabId = "t2"),
            sidebarSplitDwellTarget("t1", 70f, rows, emptyList(), selectedTabId = "t2"),
        )
        assertEquals(
            SidebarDwellTarget.RowSplit(firstTabId = "t1", secondTabId = "t2"),
            sidebarSplitDwellTarget("t1", 70f, rows, emptyList(), selectedTabId = "t1"),
        )
        val reordered =
            listOf(
                SidebarDropRow(tabId = "t2", inactive = false, offset = 0f, size = 48f),
                SidebarDropRow(tabId = "t1", inactive = false, offset = 50f, size = 48f),
            )
        assertEquals(
            SidebarDwellTarget.RowSplit(firstTabId = "t1", secondTabId = "t2"),
            sidebarSplitDwellTarget(
                draggedTabId = "t1",
                draggedY = 20f,
                rows = reordered,
                splitPaneIds = emptyList(),
                selectedTabId = "t1",
                activeTargetOverride = "t2",
            ),
        )
        // An override whose row is not under the finger (or is inactive) is ignored.
        assertNull(
            sidebarSplitDwellTarget(
                draggedTabId = "t1",
                draggedY = 20f,
                rows = rows,
                splitPaneIds = emptyList(),
                selectedTabId = "t1",
                activeTargetOverride = "t2",
            ),
        )
        assertNull(sidebarSplitDwellTarget("t1", 170f, rows, emptyList(), selectedTabId = "t1", activeTargetOverride = "t2"))
    }

    @Test
    fun `X region gating separates panel, content and overlay drags without overlap`() {
        assertEquals(SidebarTabDragRegion.Panel, sidebarTabDragRegion(100f, 0f, 280f, overlayCoversContent = false))
        assertEquals(SidebarTabDragRegion.Content, sidebarTabDragRegion(320f, 0f, 280f, overlayCoversContent = false))
        assertEquals(SidebarTabDragRegion.Panel, sidebarTabDragRegion(1100f, 1000f, 1280f, overlayCoversContent = false))
        assertEquals(SidebarTabDragRegion.Content, sidebarTabDragRegion(900f, 1000f, 1280f, overlayCoversContent = false))
        assertEquals(SidebarTabDragRegion.Blocked, sidebarTabDragRegion(600f, 0f, 280f, overlayCoversContent = true))
        assertEquals(SidebarTabDragRegion.Panel, sidebarTabDragRegion(100f, 0f, 280f, overlayCoversContent = true))
        assertEquals(SidebarTabDragRegion.Blocked, sidebarTabDragRegion(600f, 0f, 0f, overlayCoversContent = true))

        assertTrue(sidebarTabDragOverlayCoversContent(SidebarMode.AutoHide, isVisible = true, isRevealed = true))
        assertTrue(sidebarTabDragOverlayCoversContent(SidebarMode.Collapsed, isVisible = true, isRevealed = true))
        assertFalse(sidebarTabDragOverlayCoversContent(SidebarMode.Persistent, isVisible = true, isRevealed = true))
        assertFalse(sidebarTabDragOverlayCoversContent(SidebarMode.AutoHide, isVisible = true, isRevealed = false))
        assertFalse(sidebarTabDragOverlayCoversContent(SidebarMode.AutoHide, isVisible = false, isRevealed = true))

        SidebarTabDragGate.updatePanel(left = 0f, right = 280f, overlay = false)
        assertEquals(SidebarTabDragRegion.Panel, SidebarTabDragGate.regionAtWindowX(100f))
        assertEquals(SidebarTabDragRegion.Content, SidebarTabDragGate.regionAtWindowX(600f))
        SidebarTabDragGate.updatePanel(left = 0f, right = 280f, overlay = true)
        assertEquals(SidebarTabDragRegion.Blocked, SidebarTabDragGate.regionAtWindowX(600f))
        SidebarTabDragGate.clear()
        assertEquals(SidebarTabDragRegion.Content, SidebarTabDragGate.regionAtWindowX(600f))
    }

    @Test
    fun `a latched phone content drag keeps resolving content inside the old panel until it ends (ticket 52)`() {
        SidebarTabDragGate.updatePanel(left = 0f, right = 280f, overlay = true)
        assertEquals(SidebarTabDragRegion.Panel, SidebarTabDragGate.regionAtWindowX(100f))
        assertEquals(SidebarTabDragRegion.Blocked, SidebarTabDragGate.regionAtWindowX(320f))

        SidebarTabDragGate.updateContentLatched(true)
        assertEquals(SidebarTabDragRegion.Content, SidebarTabDragGate.regionAtWindowX(100f))
        assertEquals(SidebarTabDragRegion.Content, SidebarTabDragGate.regionAtWindowX(320f))
        assertTrue(sidebarTabDragTucksOverlay(100f, 0f, 280f, overlayCoversContent = true, alreadyTucked = true))
        assertEquals(
            SidebarTabDragRegion.Content,
            sidebarTabDragRegion(100f, 0f, 280f, overlayCoversContent = true, contentLatched = true),
        )

        SidebarTabDragGate.updateContentLatched(false)
        assertEquals(SidebarTabDragRegion.Panel, SidebarTabDragGate.regionAtWindowX(100f))
        SidebarTabDragGate.clear()
        assertEquals(SidebarTabDragRegion.Content, SidebarTabDragGate.regionAtWindowX(100f))
    }

    @Test
    fun `a tab dragged out of a revealed overlay tucks it and resolves content instead of blocked (ticket 45)`() {
        assertTrue(sidebarTabDragTucksOverlay(320f, 0f, 280f, overlayCoversContent = true))
        assertTrue(
            sidebarTabDragTucksOverlay(
                320f,
                0f,
                280f,
                overlayCoversContent =
                    sidebarTabDragOverlayCoversContent(
                        SidebarMode.Collapsed,
                        isVisible = true,
                        isRevealed = true,
                    ),
            ),
        )
        assertFalse(sidebarTabDragTucksOverlay(100f, 0f, 280f, overlayCoversContent = true))
        assertFalse(sidebarTabDragTucksOverlay(320f, 0f, 280f, overlayCoversContent = false))
        // Tucked: the same pointer resolves Content rather than Blocked; inside stays Panel.
        val overlay = sidebarTabDragOverlayCoversContent(SidebarMode.AutoHide, isVisible = true, isRevealed = true)
        val tucked = sidebarTabDragTucksOverlay(320f, 0f, 280f, overlay)
        assertEquals(SidebarTabDragRegion.Content, sidebarTabDragRegion(320f, 0f, 280f, overlay && !tucked))
        assertEquals(SidebarTabDragRegion.Panel, sidebarTabDragRegion(100f, 0f, 280f, overlay && !tucked))
        // Docked Persistent/Collapsed have no overlay to tuck.
        assertEquals(SidebarTabDragRegion.Content, sidebarTabDragRegion(320f, 0f, 56f, overlayCoversContent = false))
    }

    @Test
    fun `dwelling over the two-pane split group rows adds a third pane on phone and tablet unless it is a pane`() {
        val groupRows =
            listOf(
                SidebarDropRow(tabId = "a", inactive = false, offset = 0f, size = 48f),
                SidebarDropRow(tabId = "b", inactive = false, offset = 50f, size = 48f),
                SidebarDropRow(tabId = "c", inactive = false, offset = 100f, size = 48f),
            )
        assertEquals(
            SidebarDwellTarget.AddPane(listOf("a", "b")),
            sidebarSplitDwellTarget("c", 70f, groupRows, listOf("a", "b"), selectedTabId = "c"),
        )
        assertEquals(
            SidebarDwellTarget.AddPane(listOf("a", "b")),
            sidebarSplitDwellTarget(
                "c",
                70f,
                groupRows,
                listOf("a", "b"),
                selectedTabId = "c",
                phone = true,
            ),
        )
        assertNull(sidebarSplitDwellTarget("c", 170f, groupRows, listOf("a", "b"), selectedTabId = "c"))
        // Already a pane: its own rows are not a row-split target, and a full three-pane group
        // cannot take a fourth.
        assertNull(sidebarSplitDwellTarget("a", 20f, groupRows, listOf("a", "b"), selectedTabId = "a"))
        assertNull(sidebarSplitDwellTarget("c", 70f, groupRows, listOf("a", "b", "c"), selectedTabId = "c"))
        assertNull(sidebarSplitDwellTarget("c", 70f, groupRows, listOf("a", "b", "c"), selectedTabId = "c", phone = true))
    }

    @Test
    fun `the AddSplitPane intent forwards the dragged tab to the host`() {
        var added: String? = null
        val handler =
            SidebarIntentHandler(
                selectTab = {},
                openNewTab = {},
                splitAddPane = { added = it },
            )

        handler.handle(SidebarIntent.AddSplitPane("c"), SidebarUiState.Hidden)

        assertEquals("c", added)
    }
}
