/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ticket 13: recursive split trees, corner snaps, ratio carry-over, recursive layout and migration. */
class SplitTreeTest {
    private fun assertShares(
        expected: Map<String, Float>,
        group: SplitGroup,
    ) {
        val actual = group.areaFractions()
        assertEquals(expected.keys, actual.keys)
        expected.forEach { (id, share) -> assertEquals("pane $id share", share, actual.getValue(id), 0.001f) }
    }

    @Test
    fun `focus b top right in a row builds Row(a, Column(b, c)) and keeps every old fraction`() {
        val original = SplitGroup(listOf("a", "b", "c"), SplitOrientation.Horizontal, listOf(0.25f, 0.7f))

        val result = snapTarget(SplitSnapZone.TopRight, "b", original)!!

        assertShares(mapOf("a" to 0.25f, "b" to 0.45f, "c" to 0.30f), result)
        assertEquals(listOf("a", "b", "c"), result.paneIds)
        val expected =
            SplitNode.Branch(
                SplitOrientation.Horizontal,
                SplitNode.Pane("a"),
                SplitNode.Branch(
                    SplitOrientation.Vertical,
                    SplitNode.Pane("b"),
                    SplitNode.Pane("c"),
                    0.45f / 0.75f,
                ),
                0.25f,
            )
        assertEquals(expected, result.tree)
    }

    @Test
    fun `focus c bottom left in a row builds Row(Column(a, c), b) and keeps every old fraction`() {
        val original = SplitGroup(listOf("a", "b", "c"), SplitOrientation.Horizontal, listOf(0.25f, 0.7f))

        val result = snapTarget(SplitSnapZone.BottomLeft, "c", original)!!

        assertShares(mapOf("a" to 0.25f, "b" to 0.45f, "c" to 0.30f), result)
        assertEquals(listOf("a", "c", "b"), result.paneIds)
        val expected =
            SplitNode.Branch(
                SplitOrientation.Horizontal,
                SplitNode.Branch(
                    SplitOrientation.Vertical,
                    SplitNode.Pane("a"),
                    SplitNode.Pane("c"),
                    0.25f / 0.55f,
                ),
                SplitNode.Pane("b"),
                0.55f,
            )
        assertEquals(expected, result.tree)
    }

    @Test
    fun `every three-pane pane and snap target keeps the leaf shares and yields a full recursive layout`() {
        val original = SplitGroup(listOf("a", "b", "c"), SplitOrientation.Horizontal, listOf(0.2f, 0.65f))
        val expectedShares = original.areaFractions()
        val corners = listOf(SplitSnapZone.TopLeft, SplitSnapZone.TopRight, SplitSnapZone.BottomLeft, SplitSnapZone.BottomRight)

        for (dragged in original.paneIds) {
            for (zone in SplitSnapZone.entries) {
                val target = snapTarget(zone, dragged, original)
                assertNotNull("$dragged -> $zone", target)
                target!!
                if (zone != SplitSnapZone.Center) assertShares(expectedShares, target)
                assertEquals(original.paneIds.toSet(), target.paneIds.toSet())
                if (zone in corners) assertTrue("$zone should be nested", !target.tree.isFlatLinear() || target.tree.leafIds().size == 3)
                val layout = splitTreeLayout(target.tree, 0, 0, 1200, 900, 16, 40)
                assertNotNull("layout $dragged -> $zone", layout)
                assertEquals(3, layout!!.panes.size)
                assertEquals(2, layout.branches.size)
                layout.panes.forEach { pane ->
                    assertTrue(pane.card.width > 0 && pane.card.height > 0)
                    assertTrue(pane.page.height > 0)
                }
            }
        }
    }

    @Test
    fun `two panes only have edges and centre and phones accept every zone with three panes including corners`() {
        val two = SplitGroup(listOf("a", "b"))
        listOf(SplitSnapZone.TopLeft, SplitSnapZone.TopRight, SplitSnapZone.BottomLeft, SplitSnapZone.BottomRight).forEach { zone ->
            assertNull(snapTarget(zone, "a", two))
        }
        listOf(SplitSnapZone.Left, SplitSnapZone.Right, SplitSnapZone.Top, SplitSnapZone.Bottom, SplitSnapZone.Center).forEach { zone ->
            assertNotNull(snapTarget(zone, "a", two))
        }
        val phone = SplitGroup(listOf("a", "b"), SplitOrientation.Horizontal, listOf(SPLIT_PHONE_DEFAULT_LEFT_RATIO))
        listOf(
            SplitSnapZone.TopLeft,
            SplitSnapZone.TopRight,
            SplitSnapZone.BottomLeft,
            SplitSnapZone.BottomRight,
        ).forEach { zone ->
            assertNull(snapTarget(zone, "a", phone, phone = true))
        }
        listOf(SplitSnapZone.Left, SplitSnapZone.Right, SplitSnapZone.Top, SplitSnapZone.Bottom, SplitSnapZone.Center).forEach { zone ->
            assertNotNull(snapTarget(zone, "a", phone, phone = true))
        }
        val three = SplitGroup(listOf("a", "b", "c"))
        SplitSnapZone.entries.forEach { zone -> assertNotNull(snapTarget(zone, "a", three, phone = true)) }
    }

    @Test
    fun `three panes snapping to bottom keeps the other two side by side on top with their ratios`() {
        val row = SplitGroup(listOf("a", "b", "c"), SplitOrientation.Horizontal, listOf(0.25f, 0.7f))

        val result = snapTarget(SplitSnapZone.Bottom, "c", row)!!

        assertEquals(listOf("a", "b", "c"), result.paneIds)
        assertEquals(SplitOrientation.Vertical, result.orientation)
        assertShares(mapOf("a" to 0.25f, "b" to 0.45f, "c" to 0.30f), result)
        val layout = splitTreeLayout(result.tree, 0, 0, 1000, 800, 16, 0)!!
        val a = layout.panes[0].card
        val b = layout.panes[1].card
        val c = layout.panes[2].card
        assertEquals(a.top, b.top)
        assertEquals(a.height, b.height)
        assertTrue(a.left + a.width < b.left)
        assertEquals(1000, c.width)
        assertEquals(0, c.left)
        assertTrue(c.top > a.top)
        // c keeps 30% of the total height, so the top row gets the other 70% of the usable height.
        val usable = 800 - 16
        assertEquals((0.30f * usable).toInt().toFloat(), c.height.toFloat(), 1f)
        assertEquals((0.70f * usable).toInt().toFloat(), a.height.toFloat(), 1f)
        val verticalBranch = layout.branches.first { it.orientation == SplitOrientation.Vertical && it.path.isEmpty() }
        assertEquals(SplitOrientation.Vertical, verticalBranch.orientation)
        val topRowBranch = layout.branches.first { it.orientation == SplitOrientation.Horizontal }
        assertEquals(listOf(0), topRowBranch.path)
    }

    @Test
    fun `mixed nested layout places the root row and the stacked column around their own gutters`() {
        val tree =
            SplitNode.Branch(
                SplitOrientation.Horizontal,
                SplitNode.Pane("a"),
                SplitNode.Branch(
                    SplitOrientation.Vertical,
                    SplitNode.Pane("b"),
                    SplitNode.Pane("c"),
                    0.6f,
                ),
                0.25f,
            )

        val layout = splitTreeLayout(tree, 0, 0, 1000, 800, 16, 44)!!

        assertEquals(3, layout.panes.size)
        assertEquals(SplitPaneBounds(0, 0, 246, 800), layout.panes[0].card)
        assertEquals(SplitPaneBounds(262, 0, 738, 470), layout.panes[1].card)
        assertEquals(SplitPaneBounds(262, 486, 738, 314), layout.panes[2].card)
        assertEquals(SplitPaneBounds(0, 0, 246, 44), layout.panes[0].header)
        assertEquals(SplitPaneBounds(0, 44, 246, 756), layout.panes[0].page)
        assertEquals(2, layout.branches.size)
        val root = layout.branches.first { it.path.isEmpty() }
        assertEquals(SplitOrientation.Horizontal, root.orientation)
        assertEquals(SplitPaneBounds(246, 0, 16, 800), root.gutter)
        assertEquals(SplitPaneBounds(0, 0, 1000, 800), root.region)
        assertEquals(0.25f, root.weight, 0.001f)
        val column = layout.branches.first { it.path == listOf(1) }
        assertEquals(SplitOrientation.Vertical, column.orientation)
        assertEquals(SplitPaneBounds(262, 470, 738, 16), column.gutter)
        assertEquals(SplitPaneBounds(262, 0, 738, 800), column.region)
        assertEquals(0.6f, column.weight, 0.001f)
        assertEquals(0, column.localBoundaryIndex)
        assertEquals(1, column.gutterCount)
        assertTrue(root.outerStart)
        assertTrue(root.outerEnd)
        assertTrue(column.outerStart)
        assertTrue(column.outerEnd)
    }

    @Test
    fun `a flat linear tree lays out like the old linear split engine`() {
        val tree = linearSplitTree(listOf("a", "b", "c"), SplitOrientation.Horizontal, equalSplitRatios(3))

        val layout = splitTreeLayout(tree, 0, 0, 1000, 800, 16, 44)!!

        assertEquals(listOf(323, 322, 323), layout.panes.map { it.card.width })
        assertEquals(listOf(0, 339, 677), layout.panes.map { it.card.left })
        assertEquals(SplitPaneBounds(323, 0, 16, 800), layout.branches.first { it.path.isEmpty() }.gutter)
        assertEquals(SplitPaneBounds(661, 0, 16, 800), layout.branches.first { it.path == listOf(1) }.gutter)
        assertEquals(2, layout.branches.size)
        assertEquals(1f / 3f, layout.ratios[0], 0.001f)
        assertEquals(2f / 3f, layout.ratios[1], 0.001f)
    }

    @Test
    fun `min size clamps each recursive boundary while keeping all panes alive`() {
        val rootHeavy =
            SplitNode.Branch(
                SplitOrientation.Horizontal,
                SplitNode.Pane("a"),
                SplitNode.Branch(SplitOrientation.Vertical, SplitNode.Pane("b"), SplitNode.Pane("c"), 0.5f),
                0.05f,
            )
        val rootLayout = splitTreeLayout(rootHeavy, 0, 0, 1000, 800, 16, 0, minPaneMainSizePx = 220)!!
        assertEquals(220, rootLayout.panes[0].card.width)
        assertEquals(764, rootLayout.panes[1].card.width)
        assertEquals(764, rootLayout.panes[2].card.width)

        val innerHeavy =
            SplitNode.Branch(
                SplitOrientation.Horizontal,
                SplitNode.Pane("a"),
                SplitNode.Branch(SplitOrientation.Vertical, SplitNode.Pane("b"), SplitNode.Pane("c"), 0.05f),
                0.5f,
            )
        val innerLayout = splitTreeLayout(innerHeavy, 0, 0, 1000, 800, 16, 0, minPaneMainSizePx = 220)!!
        val b = innerLayout.panes[1].card
        val c = innerLayout.panes[2].card
        assertEquals(220, b.height)
        assertEquals(564, c.height)
        assertEquals(800, b.height + 16 + c.height)
    }

    @Test
    fun `nested tree persistence round trips and corrupt or legacy data migrates safely`() {
        val backend = InMemorySettingsBackend()
        val nested =
            SplitGroup(
                SplitNode.Branch(
                    SplitOrientation.Horizontal,
                    SplitNode.Pane("a"),
                    SplitNode.Branch(SplitOrientation.Vertical, SplitNode.Pane("b"), SplitNode.Pane("c"), 0.6f),
                    0.25f,
                ),
            )
        SplitGroupStore(backend).group.set(nested)
        assertEquals(nested, SplitGroupStore(backend).group.value)
        assertEquals(nested.tree, SplitGroupStore(backend).group.value?.tree)

        backend.putString("split_group", "S2:B:H:2.0:P1:aP1:b")
        assertNull(SplitGroupStore(backend).group.value)

        backend.putString("split_group", "S2:garbage")
        assertNull(SplitGroupStore(backend).group.value)

        backend.putString("split_group", "S2:B:H:0.5:P1:aP1:btrailing")
        assertNull(SplitGroupStore(backend).group.value)

        backend.putString("split_group", "S2:B:H:0.5:P1:aP1:a")
        assertNull(SplitGroupStore(backend).group.value)

        backend.putString("split_group", """{"paneIds":["a","b","c"],"orientation":"Horizontal","ratios":[0.3,0.7]}""")
        val migrated = SplitGroupStore(backend).group.value!!
        assertEquals(listOf("a", "b", "c"), migrated.paneIds)
        assertEquals(SplitGroup(listOf("a", "b", "c"), SplitOrientation.Horizontal, listOf(0.3f, 0.7f)), migrated)
        assertNotNull(splitTreeLayout(migrated.tree, 0, 0, 1000, 800, 16, 44, 220))
    }

    @Test
    fun `closing or dragging out a pane keeps the surviving nested split shape`() {
        val original = SplitGroup(listOf("a", "b", "c"), SplitOrientation.Horizontal, equalSplitRatios(3))
        val nested = snapTarget(SplitSnapZone.TopRight, "b", original)!!

        val withoutC = SplitGroup(nested.tree.withoutPane("c")!!)
        assertEquals(listOf("a", "b"), withoutC.paneIds)
        assertEquals(SplitOrientation.Horizontal, withoutC.orientation)
        assertShares(mapOf("a" to 0.5f, "b" to 0.5f), withoutC)

        val withoutA = SplitGroup(nested.tree.withoutPane("a")!!)
        assertEquals(listOf("b", "c"), withoutA.paneIds)
        assertEquals(SplitOrientation.Vertical, withoutA.orientation)
        assertShares(mapOf("b" to 0.5f, "c" to 0.5f), withoutA)
    }

    @Test
    fun `edge drag detaches the pane on that outer edge for two and three panes`() {
        val row = SplitGroup(listOf("a", "b", "c"), SplitOrientation.Horizontal, equalSplitRatios(3))
        val rowLayout = splitTreeLayout(row.tree, 0, 0, 1000, 800, 16, 44)!!
        val rootBranch = rowLayout.branches.first { it.path.isEmpty() }
        val innerBranch = rowLayout.branches.first { it.path == listOf(1) }
        assertEquals("a", splitEdgeDragPaneToDetach(row, rootBranch, SplitDividerEdge.Left))
        assertEquals("c", splitEdgeDragPaneToDetach(row, innerBranch, SplitDividerEdge.Right))
        val two = SplitGroup(listOf("a", "b"))
        val twoLayout = splitTreeLayout(two.tree, 0, 0, 1000, 800, 16, 44)!!
        val twoBranch = twoLayout.branches.first()
        assertEquals("a", splitEdgeDragPaneToDetach(two, twoBranch, SplitDividerEdge.Left))
        assertEquals("b", splitEdgeDragPaneToDetach(two, twoBranch, SplitDividerEdge.Right))
        assertNull(splitEdgeDragPaneToDetach(two, twoBranch, null))

        // Survivors use the pre-gesture shares and lose the closed pane's fraction.
        val flatSurvivors = SplitGroup(row.tree.withoutPane("b")!!)
        assertEquals(listOf("a", "c"), flatSurvivors.paneIds)
        assertEquals(SplitOrientation.Horizontal, flatSurvivors.orientation)
        val flatBranch = flatSurvivors.tree as SplitNode.Branch
        assertEquals(SplitNode.Pane("a"), flatBranch.first)
        assertEquals(SplitNode.Pane("c"), flatBranch.second)
        assertEquals(0.5f, flatBranch.weight, 0.001f)
        assertShares(mapOf("a" to 0.5f, "c" to 0.5f), flatSurvivors)

        val nested = snapTarget(SplitSnapZone.TopRight, "b", row)!!
        val nestedLayout = splitTreeLayout(nested.tree, 0, 0, 1000, 800, 16, 44)!!
        val nestedRoot = nestedLayout.branches.first { it.path.isEmpty() }
        val nestedColumn = nestedLayout.branches.first { it.path == listOf(1) }
        assertEquals("a", splitEdgeDragPaneToDetach(nested, nestedRoot, SplitDividerEdge.Left))
        assertEquals("b", splitEdgeDragPaneToDetach(nested, nestedRoot, SplitDividerEdge.Right))
        assertEquals("b", splitEdgeDragPaneToDetach(nested, nestedColumn, SplitDividerEdge.Left))
        assertEquals("c", splitEdgeDragPaneToDetach(nested, nestedColumn, SplitDividerEdge.Right))
        // The two survivors keep the nested shape and persist as a valid two-pane split.
        val survivors = SplitGroup(nested.tree.withoutPane("a")!!)
        assertEquals(listOf("b", "c"), survivors.paneIds)
        assertEquals(SplitOrientation.Vertical, survivors.orientation)
        assertNotNull(splitTreeLayout(survivors.tree, 0, 0, 1000, 800, 16, 44, 220))
    }

    @Test
    fun `edge detach keeps the larger surviving pane in view`() {
        val three = SplitGroup(listOf("a", "b", "c"), SplitOrientation.Horizontal, listOf(0.2f, 0.7f))
        // Shares: a 20%, b 56%, c 24%.
        assertEquals("b", detachFocusPane(three, "a"))
        assertEquals("c", detachFocusPane(three, "b"))
        assertEquals("b", detachFocusPane(three, "c"))

        val two = SplitGroup(listOf("a", "b"))
        assertEquals("b", detachFocusPane(two, "a"))
        assertEquals("a", detachFocusPane(two, "b"))
        assertNull(detachFocusPane(two, "missing"))
    }

    @Test
    fun `edge-close survivor fractions and weights come from the pre-drag tree and persist`() {
        val prefs = InMemorySettingsBackend()
        SplitView.attach(SplitGroupStore(prefs))
        try {
            SplitView.start("a", "b")
            SplitView.addPane("c")
            val origin = SplitView.group.value!!
            // A live drag moved the inner divider all the way left before the pane was closed.
            val dragged = SplitGroup(origin.tree.replaceWeight(listOf(1), SPLIT_DIVIDER_DRAG_MIN_RATIO))
            SplitView.setTree(dragged.tree, persist = false)
            val branch =
                splitTreeLayout(dragged.tree, 0, 0, 1000, 800, 16, 44)!!
                    .branches
                    .first { it.path == listOf(1) }
            assertEquals("b", splitEdgeDragPaneToDetach(dragged, branch, SplitDividerEdge.Left))
            // Removing against the live dragged tree would leave unequal survivors.
            val draggedShares = SplitGroup(dragged.tree.withoutPane("b")!!).areaFractions()
            assertTrue(draggedShares.getValue("a") < 0.4f)
            assertTrue(draggedShares.getValue("c") > 0.6f)
            assertTrue(SplitView.removePane("b", from = origin))
            val persisted = SplitGroupStore(prefs).group.value!!
            assertEquals(listOf("a", "c"), persisted.paneIds)
            val persistedBranch = persisted.tree as SplitNode.Branch
            assertEquals(SplitOrientation.Horizontal, persistedBranch.orientation)
            assertEquals(SplitNode.Pane("a"), persistedBranch.first)
            assertEquals(SplitNode.Pane("c"), persistedBranch.second)
            assertEquals(0.5f, persistedBranch.weight, 0.001f)
            assertShares(mapOf("a" to 0.5f, "c" to 0.5f), persisted)
        } finally {
            SplitView.dissolve()
        }
    }

    @Test
    fun `nested edge-close survivor fractions keep the nested shape and their pre-drag weights`() {
        val row = SplitGroup(listOf("a", "b", "c"), SplitOrientation.Horizontal, listOf(0.2f, 0.65f))
        val nested = snapTarget(SplitSnapZone.TopRight, "b", row)!!
        assertShares(mapOf("a" to 0.2f, "b" to 0.45f, "c" to 0.35f), nested)
        val nestedLayout = splitTreeLayout(nested.tree, 0, 0, 1000, 800, 16, 44)!!
        val nestedRoot = nestedLayout.branches.first { it.path.isEmpty() }
        val nestedColumn = nestedLayout.branches.first { it.path == listOf(1) }

        // Closing the root's left edge pane leaves the nested column with its original share.
        assertEquals("a", splitEdgeDragPaneToDetach(nested, nestedRoot, SplitDividerEdge.Left))
        val survivors = SplitGroup(nested.tree.withoutPane("a")!!)
        assertEquals(listOf("b", "c"), survivors.paneIds)
        val survivorsBranch = survivors.tree as SplitNode.Branch
        assertEquals(SplitOrientation.Vertical, survivorsBranch.orientation)
        assertEquals(SplitNode.Pane("b"), survivorsBranch.first)
        assertEquals(SplitNode.Pane("c"), survivorsBranch.second)
        assertEquals(0.5625f, survivorsBranch.weight, 0.001f)
        assertShares(mapOf("b" to 0.5625f, "c" to 0.4375f), survivors)

        // Closing inside the nested column renormalises the two survivors from origin weights.
        val draggedColumn = SplitGroup(nested.tree.replaceWeight(listOf(1), SPLIT_DIVIDER_DRAG_MIN_RATIO))
        val draggedColumnLayout = splitTreeLayout(draggedColumn.tree, 0, 0, 1000, 800, 16, 44)!!
        val columnBranch = draggedColumnLayout.branches.first { it.path == listOf(1) }
        assertEquals("b", splitEdgeDragPaneToDetach(draggedColumn, columnBranch, SplitDividerEdge.Left))
        val flattened = SplitGroup(nested.tree.withoutPane("b")!!)
        assertEquals(listOf("a", "c"), flattened.paneIds)
        assertShares(mapOf("a" to 0.2f / 0.55f, "c" to 0.35f / 0.55f), flattened)
        assertEquals(0.2f / 0.55f, (flattened.tree as SplitNode.Branch).weight, 0.001f)
        // The dragged live weights would have distorted the survivors, so origin removal is required.
        val draggedSurvivors = SplitGroup(draggedColumn.tree.withoutPane("b")!!)
        assertTrue(draggedSurvivors.areaFractions().getValue("c") > 0.7f)
    }

    @Test
    fun `a fast-fling edge release uses the release ratio instead of the last dragged weight`() {
        val row = SplitGroup(listOf("a", "b", "c"), SplitOrientation.Horizontal, equalSplitRatios(3))
        // The last moved weight (0.88) would guess right; the release ratio is at the left edge.
        val dragged = SplitGroup(row.tree.replaceWeight(listOf(1), SPLIT_DIVIDER_DRAG_MAX_RATIO))
        val branch =
            splitTreeLayout(dragged.tree, 0, 0, 1000, 800, 16, 44)!!
                .branches
                .first { it.path == listOf(1) }

        assertEquals("b", splitEdgeDragPaneToDetach(dragged, branch, null, releaseRatio = SPLIT_DIVIDER_DRAG_MIN_RATIO))
        assertEquals("c", splitEdgeDragPaneToDetach(dragged, branch, null, releaseRatio = SPLIT_DIVIDER_DRAG_MAX_RATIO))
        assertNull(splitEdgeDragPaneToDetach(dragged, branch, null))
    }

    @Test
    fun `nested tree swap and copy preserve shape and weights while changing pane ids`() {
        val row = SplitGroup(listOf("a", "b", "c"), SplitOrientation.Horizontal, listOf(0.25f, 0.7f))
        val nested = snapTarget(SplitSnapZone.TopRight, "b", row)!!
        val nestedTree =
            SplitNode.Branch(
                SplitOrientation.Horizontal,
                SplitNode.Pane("a"),
                SplitNode.Branch(SplitOrientation.Vertical, SplitNode.Pane("b"), SplitNode.Pane("c"), 0.45f / 0.75f),
                0.25f,
            )
        val expectedTree =
            SplitNode.Branch(
                SplitOrientation.Horizontal,
                SplitNode.Pane("c"),
                SplitNode.Branch(SplitOrientation.Vertical, SplitNode.Pane("b"), SplitNode.Pane("a"), 0.45f / 0.75f),
                0.25f,
            )
        assertEquals(nestedTree, nested.tree)
        val copied = nested.copy(paneIds = nested.paneIds.reversed())
        assertEquals(listOf("c", "b", "a"), copied.paneIds)
        assertEquals(expectedTree, copied.tree)
        assertShares(mapOf("c" to 0.25f, "b" to 0.45f, "a" to 0.30f), copied)

        val prefs = InMemorySettingsBackend()
        SplitView.attach(SplitGroupStore(prefs))
        try {
            SplitView.start("a", "b")
            SplitView.addPane("c")
            SplitView.setRatios(listOf(0.25f, 0.7f))
            assertTrue(SplitView.applySnapTarget(SplitSnapZone.TopRight, "b"))
            assertEquals(nestedTree, SplitView.group.value!!.tree)
            SplitView.swapPanes()
            val swapped = SplitView.group.value!!
            assertEquals(listOf("c", "b", "a"), swapped.paneIds)
            assertEquals(expectedTree, swapped.tree)
            assertEquals(swapped, SplitGroupStore(prefs).group.value)
        } finally {
            SplitView.dissolve()
        }
    }

    @Test
    fun `adding a third pane keeps equal thirds even when the pair has an uneven ratio`() {
        val pair = SplitGroup(listOf("a", "b"), SplitOrientation.Vertical, 0.25f)
        val added = SplitGroup(addSplitPane(pair, "c")!!)
        assertEquals(listOf("a", "b", "c"), added.paneIds)
        assertEquals(SplitOrientation.Vertical, added.orientation)
        assertEquals(equalSplitRatios(3), added.ratios)
        assertTrue(added.tree.isFlatLinear())
    }

    @Test
    fun `tree layout ratios report effective cumulative leaf areas after clamping`() {
        val tree = linearSplitTree(listOf("a", "b", "c"), SplitOrientation.Horizontal, listOf(0.05f, 0.95f))
        val layout = splitTreeLayout(tree, 0, 0, 1000, 800, 16, 0, minPaneMainSizePx = 220)!!
        val usable = 1000 - 2 * 16
        val widths = layout.panes.map { it.card.width }
        assertEquals(220, widths[0])
        assertEquals(widths[0].toFloat() / usable, layout.ratios[0], 0.001f)
        assertEquals((widths[0] + widths[1]).toFloat() / usable, layout.ratios[1], 0.001f)

        val row = SplitGroup(listOf("a", "b", "c"), SplitOrientation.Horizontal, listOf(0.05f, 0.95f))
        val nested = snapTarget(SplitSnapZone.TopRight, "b", row)!!
        val nestedLayout = splitTreeLayout(nested.tree, 0, 0, 1000, 800, 16, 0, minPaneMainSizePx = 220)!!
        val totalArea = nestedLayout.panes.sumOf { (it.card.width.toLong() * it.card.height.toLong()).toDouble() }
        var cumulative = 0L
        nestedLayout.panes.dropLast(1).forEachIndexed { index, pane ->
            cumulative += pane.card.width.toLong() * pane.card.height.toLong()
            assertEquals((cumulative / totalArea).toFloat(), nestedLayout.ratios[index], 0.001f)
        }
    }

    @Test
    fun `sidebar gathering follows the tree pane order and focus stays on the pane tab`() {
        val original = SplitGroup(listOf("a", "b", "c"), SplitOrientation.Horizontal, listOf(0.25f, 0.7f))
        val target = snapTarget(SplitSnapZone.BottomLeft, "c", original)!!
        assertEquals(listOf("a", "c", "b"), target.paneIds)
        assertEquals(listOf("x", "a", "c", "b"), gatherSplitGroup(listOf("x", "a", "b", "c"), target.paneIds) { it })
        assertEquals(1, focusedPaneIndex(target.paneIds, "c"))
        assertEquals(0, focusedPaneIndex(target.paneIds, "a"))
    }
}
