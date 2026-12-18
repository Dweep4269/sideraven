/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Ticket 23/51: the divider drag controller seam captures the origin at drag start, cancels it
 * without releasing, detaches a three-pane edge pane with the pre-drag snapshot (keeping its tab
 * open), and still dissolves a two-pane split.
 */
@RunWith(AndroidJUnit4::class)
class SplitDividerDragControllerTest {
    @After
    fun tearDown() {
        TabCloseUndo.presenter = null
        SplitView.dissolve()
    }

    private fun branchFor(
        group: SplitGroup,
        path: List<Int>,
    ): SplitBranchGeometry =
        splitTreeLayout(group.tree, 0, 0, 1000, 800, 16, 44)!!
            .branches
            .first { it.path == path }

    private fun assertShares(
        expected: Map<String, Float>,
        group: SplitGroup,
    ) {
        val actual = group.areaFractions()
        assertEquals(expected.keys, actual.keys)
        expected.forEach { (id, share) -> assertEquals("pane $id share", share, actual.getValue(id), 0.001f) }
    }

    @Test
    fun `WHEN a three-pane divider is released at an edge THEN detachPane receives the origin snapshot`() {
        val origin = SplitGroup(listOf("a", "b", "c"), SplitOrientation.Horizontal, equalSplitRatios(3))
        val dragged = SplitGroup(origin.tree.replaceWeight(listOf(1), SPLIT_DIVIDER_DRAG_MIN_RATIO))
        val branch = branchFor(dragged, listOf(1))
        val closed = mutableListOf<Pair<Int, SplitGroup?>>()
        var dissolved = 0
        val controller =
            SplitDividerDragController(
                detachPane = { index, splitBefore -> closed += index to splitBefore },
                dissolve = { dissolved++ },
            )

        controller.onDragStart(origin)
        controller.onDrag(SPLIT_DIVIDER_DRAG_MIN_RATIO)
        controller.onReleaseEdge(SplitDividerEdge.Left)
        assertTrue(controller.onRelease(dragged, branch, SplitDividerRelease.Dissolve))

        assertEquals(listOf(1 to origin), closed)
        assertEquals(0, dissolved)
    }

    @Test
    fun `WHEN a fast fling reaches the edge without a final move THEN the release edge picks the detached pane`() {
        val origin = SplitGroup(listOf("a", "b", "c"), SplitOrientation.Horizontal, equalSplitRatios(3))
        // The last moved weight was 0.88 on the inner divider; releasing at the left edge detaches b.
        val dragged = SplitGroup(origin.tree.replaceWeight(listOf(1), SPLIT_DIVIDER_DRAG_MAX_RATIO))
        val branch = branchFor(dragged, listOf(1))
        val closed = mutableListOf<Pair<Int, SplitGroup?>>()
        val controller =
            SplitDividerDragController(
                detachPane = { index, splitBefore -> closed += index to splitBefore },
                dissolve = {},
            )

        controller.onDragStart(origin)
        controller.onDrag(SPLIT_DIVIDER_DRAG_MAX_RATIO)
        controller.onReleaseEdge(SplitDividerEdge.Left)
        controller.onRelease(dragged, branch, SplitDividerRelease.Dissolve)

        assertEquals(listOf(1 to origin), closed)
    }

    @Test
    fun `WHEN a two-pane divider is released at an edge THEN detachPane receives the edge pane and origin`() {
        val group = SplitGroup(listOf("a", "b"))
        val branch = branchFor(group, emptyList())
        val detached = mutableListOf<Pair<Int, SplitGroup?>>()
        var dissolved = 0
        val controller =
            SplitDividerDragController(
                detachPane = { index, splitBefore -> detached += index to splitBefore },
                dissolve = { dissolved++ },
            )

        controller.onDragStart(group)
        controller.onDrag(SPLIT_DIVIDER_DRAG_MIN_RATIO)
        controller.onReleaseEdge(SplitDividerEdge.Left)
        assertTrue(controller.onRelease(group, branch, SplitDividerRelease.Dissolve))

        assertEquals(listOf(0 to group), detached)
        assertEquals(0, dissolved)
    }

    @Test
    fun `WHEN a nested three-pane divider edge-drags THEN the controller detaches with the nested origin snapshot`() {
        val row = SplitGroup(listOf("a", "b", "c"), SplitOrientation.Horizontal, listOf(0.25f, 0.7f))
        val origin = snapTarget(SplitSnapZone.TopRight, "b", row)!!
        val dragged = SplitGroup(origin.tree.replaceWeight(listOf(1), SPLIT_DIVIDER_DRAG_MIN_RATIO))
        val branch = branchFor(dragged, listOf(1))
        val closed = mutableListOf<Pair<Int, SplitGroup?>>()
        val controller =
            SplitDividerDragController(
                detachPane = { index, splitBefore -> closed += index to splitBefore },
                dissolve = {},
            )

        controller.onDragStart(origin)
        controller.onDrag(SPLIT_DIVIDER_DRAG_MIN_RATIO)
        controller.onReleaseEdge(SplitDividerEdge.Left)
        assertTrue(controller.onRelease(dragged, branch, SplitDividerRelease.Dissolve))

        assertEquals(listOf(1 to origin), closed)
    }

    @Test
    fun `WHEN a drag is cancelled THEN its origin is cleared and the next drag captures a fresh one`() {
        val old = SplitGroup(listOf("a", "b", "c"), SplitOrientation.Horizontal, equalSplitRatios(3))
        val fresh = SplitGroup(listOf("a", "b", "c"), SplitOrientation.Horizontal, listOf(0.2f, 0.65f))
        val dragged = SplitGroup(fresh.tree.replaceWeight(listOf(1), SPLIT_DIVIDER_DRAG_MIN_RATIO))
        val branch = branchFor(dragged, listOf(1))
        val closed = mutableListOf<Pair<Int, SplitGroup?>>()
        val controller =
            SplitDividerDragController(
                detachPane = { index, splitBefore -> closed += index to splitBefore },
                dissolve = {},
            )

        controller.onDragStart(old)
        controller.onDrag(SPLIT_DIVIDER_DRAG_MIN_RATIO)
        assertEquals(old, controller.onDragCancel())
        assertNull(controller.onDragCancel())

        controller.onDragStart(fresh)
        controller.onDrag(SPLIT_DIVIDER_DRAG_MIN_RATIO)
        controller.onReleaseEdge(SplitDividerEdge.Left)
        controller.onRelease(dragged, branch, SplitDividerRelease.Dissolve)

        assertEquals(listOf(1 to fresh), closed)
        assertTrue(closed.single().second != old)
    }

    @Test
    fun `WHEN a three-pane edge drag detaches a pane THEN the tab stays open without Undo and the other two stay split`() {
        val prefs = InMemorySettingsBackend()
        SplitView.attach(SplitGroupStore(prefs))
        SplitView.start("a", "b")
        SplitView.addPane("c")
        val origin = SplitView.group.value!!
        val dragged = SplitGroup(origin.tree.replaceWeight(listOf(1), SPLIT_DIVIDER_DRAG_MIN_RATIO))
        SplitView.setTree(dragged.tree, persist = false)
        val branch = branchFor(dragged, listOf(1))
        val undo = TabCloseUndoController()
        TabCloseUndo.presenter = TabCloseUndoPresenter(undo) { group -> SplitView.replaceGroup(group) }
        var detachedTab: String? = null
        val controller =
            SplitDividerDragController(
                detachPane = { index, splitBefore ->
                    val group = SplitView.group.value!!
                    val tabId = group.paneIds[index]
                    detachedTab = tabId
                    SplitView.removePane(tabId, from = splitBefore)
                },
                dissolve = { SplitView.dissolve() },
            )

        controller.onDragStart(origin)
        controller.onDrag(SPLIT_DIVIDER_DRAG_MIN_RATIO)
        controller.onReleaseEdge(SplitDividerEdge.Left)
        controller.onRelease(dragged, branch, SplitDividerRelease.Dissolve)

        assertEquals("b", detachedTab)
        assertNull(undo.prompt)
        val survivors = SplitView.group.value!!
        assertEquals(listOf("a", "c"), survivors.paneIds)
        assertShares(mapOf("a" to 0.5f, "c" to 0.5f), survivors)
        assertShares(mapOf("a" to 0.5f, "c" to 0.5f), SplitGroupStore(prefs).group.value!!)
    }
}
