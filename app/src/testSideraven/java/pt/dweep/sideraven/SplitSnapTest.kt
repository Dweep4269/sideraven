/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Ticket 17: pure snap-rearrange mapping (four edges, centre swap, three-pane nearest target,
 * ratio/focus rules), overlay zone geometry and hit testing, and the header rearrange gesture
 * state machine (tap vs long press, drag, cancel).
 */
class SplitSnapTest {
    private fun group(
        ids: List<String> = listOf("a", "b"),
        orientation: SplitOrientation = SplitOrientation.Horizontal,
        ratios: List<Float> = if (ids.size == 2) listOf(0.6f) else listOf(0.25f, 0.7f),
    ) = SplitGroup(ids, orientation, ratios)

    private fun assertFractions(
        expected: Map<String, Float>,
        actual: Map<String, Float>,
    ) {
        assertEquals(expected.keys, actual.keys)
        expected.forEach { (id, share) -> assertEquals("pane $id share", share, actual.getValue(id), 0.001f) }
    }

    @Test
    fun `WHEN a two-pane horizontal group snaps either pane to an edge THEN the dragged pane goes to that end and keeps its share`() {
        val original = group()
        val shares = mapOf("a" to 0.6f, "b" to 0.4f)

        val left = snapTarget(SplitSnapZone.Left, "b", original)!!
        val right = snapTarget(SplitSnapZone.Right, "a", original)!!
        val top = snapTarget(SplitSnapZone.Top, "b", original)!!
        val bottom = snapTarget(SplitSnapZone.Bottom, "a", original)!!

        assertEquals(listOf("b", "a"), left.paneIds)
        assertEquals(SplitOrientation.Horizontal, left.orientation)
        assertFractions(shares, left.areaFractions())
        assertEquals(0.4f, left.ratios.single(), 0.001f)
        assertEquals(listOf("b", "a"), right.paneIds)
        assertEquals(SplitOrientation.Horizontal, right.orientation)
        assertFractions(shares, right.areaFractions())
        assertEquals(0.4f, right.ratios.single(), 0.001f)
        assertEquals(listOf("b", "a"), top.paneIds)
        assertEquals(SplitOrientation.Vertical, top.orientation)
        assertFractions(shares, top.areaFractions())
        assertEquals(listOf("b", "a"), bottom.paneIds)
        assertEquals(SplitOrientation.Vertical, bottom.orientation)
        assertFractions(shares, bottom.areaFractions())
    }

    @Test
    fun `WHEN a pane snaps to its current edge THEN the group is unchanged`() {
        val original = group()

        assertEquals(original, snapTarget(SplitSnapZone.Left, "a", original))
        assertEquals(original, snapTarget(SplitSnapZone.Right, "b", original))
    }

    @Test
    fun `WHEN three panes snap to an edge THEN the dragged pane moves to that end and every pane keeps its share`() {
        val horizontal = group(listOf("a", "b", "c"), SplitOrientation.Horizontal, listOf(0.25f, 0.7f))
        val horizontalShares = mapOf("a" to 0.25f, "b" to 0.45f, "c" to 0.30f)

        val left = snapTarget(SplitSnapZone.Left, "c", horizontal)!!
        val right = snapTarget(SplitSnapZone.Right, "a", horizontal)!!
        val top = snapTarget(SplitSnapZone.Top, "b", horizontal)!!
        val bottom = snapTarget(SplitSnapZone.Bottom, "a", horizontal)!!

        assertEquals(listOf("c", "a", "b"), left.paneIds)
        assertEquals(SplitOrientation.Horizontal, left.orientation)
        assertFractions(horizontalShares, left.areaFractions())
        assertEquals(listOf("b", "c", "a"), right.paneIds)
        assertEquals(SplitOrientation.Horizontal, right.orientation)
        assertFractions(horizontalShares, right.areaFractions())
        assertEquals(listOf("b", "a", "c"), top.paneIds)
        assertEquals(SplitOrientation.Vertical, top.orientation)
        assertFractions(horizontalShares, top.areaFractions())
        assertEquals(listOf("b", "c", "a"), bottom.paneIds)
        assertEquals(SplitOrientation.Vertical, bottom.orientation)
        assertFractions(horizontalShares, bottom.areaFractions())

        val vertical = group(listOf("a", "b", "c"), SplitOrientation.Vertical, listOf(0.2f, 0.8f))
        val leftFromVertical = snapTarget(SplitSnapZone.Left, "c", vertical)!!
        assertEquals(SplitOrientation.Horizontal, leftFromVertical.orientation)
        assertFractions(mapOf("a" to 0.2f, "b" to 0.6f, "c" to 0.2f), leftFromVertical.areaFractions())
        assertEquals(listOf("c", "a", "b"), leftFromVertical.paneIds)
    }

    @Test
    fun `WHEN centre is chosen with two panes THEN the panes swap keeping orientation and ratios`() {
        val original = group(orientation = SplitOrientation.Vertical, ratios = listOf(0.4f))

        val swappedA = snapTarget(SplitSnapZone.Center, "a", original)!!
        val swappedB = snapTarget(SplitSnapZone.Center, "b", original)!!

        assertEquals(listOf("b", "a"), swappedA.paneIds)
        assertEquals(SplitOrientation.Vertical, swappedA.orientation)
        assertEquals(listOf(0.4f), swappedA.ratios)
        assertEquals(listOf("b", "a"), swappedB.paneIds)
    }

    @Test
    fun `WHEN centre is chosen with three panes THEN the dragged pane swaps with its nearest neighbour and ties go to the earlier pane`() {
        val original = group(listOf("a", "b", "c"), SplitOrientation.Vertical, listOf(0.2f, 0.8f))

        val first = snapTarget(SplitSnapZone.Center, "a", original)!!
        val middle = snapTarget(SplitSnapZone.Center, "b", original)!!
        val last = snapTarget(SplitSnapZone.Center, "c", original)!!

        assertEquals(listOf("b", "a", "c"), first.paneIds)
        assertEquals(listOf("b", "a", "c"), middle.paneIds)
        assertEquals(listOf("a", "c", "b"), last.paneIds)
        assertEquals(SplitOrientation.Vertical, first.orientation)
        assertEquals(listOf(0.2f, 0.8f), first.ratios)
    }

    @Test
    fun `WHEN snapped THEN focus stays on the dragged pane tab at its new index`() {
        val original = group(listOf("a", "b", "c"))
        val selected = "c"

        val target = snapTarget(SplitSnapZone.Left, selected, original)!!
        val focusedBefore = focusedPaneIndex(original.paneIds, selected)
        val focusedAfter = focusedPaneIndex(target.paneIds, selected)

        assertEquals(2, focusedBefore)
        assertEquals(0, focusedAfter)
        assertEquals(selected, target.paneIds[focusedAfter!!])
    }

    @Test
    fun `GIVEN invalid drops or unknown panes WHEN snapping THEN there is no change`() {
        val original = group(listOf("a", "b", "c"))

        assertNull(snapTarget(null, "a", original))
        assertNull(snapTarget(SplitSnapZone.Left, "missing", original))
        assertNull(snapTarget(SplitSnapZone.Center, "missing", original))
    }

    @Test
    fun `WHEN swapping two chosen panes directly THEN they trade places and invalid swaps are rejected`() {
        val original = group(listOf("a", "b", "c"), SplitOrientation.Vertical, listOf(0.2f, 0.8f))

        val swapped = swapSplitPanes(original, "c", "a")!!
        val adjacent = swapSplitPanes(original, "a", "b")!!

        assertEquals(listOf("c", "b", "a"), swapped.paneIds)
        assertEquals(SplitOrientation.Vertical, swapped.orientation)
        assertEquals(listOf(0.2f, 0.8f), swapped.ratios)
        assertEquals(listOf("b", "a", "c"), adjacent.paneIds)
        assertNull(swapSplitPanes(original, "a", "a"))
        assertNull(swapSplitPanes(original, "a", "missing"))
    }

    @Test
    fun `WHEN the split area has five snap zones THEN edges and centre partition it with left and right bands full height`() {
        val area = SplitPaneBounds(left = 0, top = 0, width = 1000, height = 800)
        val zones = splitSnapZones(area)!!

        assertEquals(SplitPaneBounds(0, 0, 250, 800), zones.left)
        assertEquals(SplitPaneBounds(750, 0, 250, 800), zones.right)
        assertEquals(SplitPaneBounds(250, 0, 500, 200), zones.top)
        assertEquals(SplitPaneBounds(250, 600, 500, 200), zones.bottom)
        assertEquals(SplitPaneBounds(250, 200, 500, 400), zones.center)
    }

    @Test
    fun `WHEN a pointer is inside the split area THEN it maps to the zone under it and outside or tiny areas map to none`() {
        val area = SplitPaneBounds(left = 10, top = 20, width = 1000, height = 800)

        assertEquals(SplitSnapZone.Left, splitSnapZoneAt(100f, 400f, area))
        assertEquals(SplitSnapZone.Left, splitSnapZoneAt(100f, 30f, area))
        assertEquals(SplitSnapZone.Right, splitSnapZoneAt(900f, 400f, area))
        assertEquals(SplitSnapZone.Top, splitSnapZoneAt(510f, 100f, area))
        assertEquals(SplitSnapZone.Bottom, splitSnapZoneAt(510f, 700f, area))
        assertEquals(SplitSnapZone.Center, splitSnapZoneAt(510f, 420f, area))
        assertEquals(SplitSnapZone.Center, splitSnapZoneAt(260f, 220f, area))
        assertNull(splitSnapZoneAt(9f, 400f, area))
        assertNull(splitSnapZoneAt(1010f, 400f, area))
        assertNull(splitSnapZoneAt(500f, 19f, area))
        assertNull(splitSnapZoneAt(500f, 820f, area))
        val offsetZones = splitSnapZones(area)!!
        assertEquals(SplitPaneBounds(10, 20, 250, 800), offsetZones.left)
        assertNull(splitSnapZones(SplitPaneBounds(0, 0, 0, 100)))
    }

    @Test
    fun `WHEN three tablet panes are adjusted THEN corners partition a three by three grid around the edges and centre`() {
        val area = SplitPaneBounds(left = 0, top = 0, width = 900, height = 600)
        val zones = splitSnapZones(area, phone = false, corners = true)!!

        assertEquals(SplitPaneBounds(0, 0, 300, 200), zones.topLeft)
        assertEquals(SplitPaneBounds(300, 0, 300, 200), zones.top)
        assertEquals(SplitPaneBounds(600, 0, 300, 200), zones.topRight)
        assertEquals(SplitPaneBounds(0, 200, 300, 200), zones.left)
        assertEquals(SplitPaneBounds(300, 200, 300, 200), zones.center)
        assertEquals(SplitPaneBounds(600, 200, 300, 200), zones.right)
        assertEquals(SplitPaneBounds(0, 400, 300, 200), zones.bottomLeft)
        assertEquals(SplitPaneBounds(300, 400, 300, 200), zones.bottom)
        assertEquals(SplitPaneBounds(600, 400, 300, 200), zones.bottomRight)

        assertEquals(SplitSnapZone.TopLeft, splitSnapZoneAt(100f, 50f, area, corners = true))
        assertEquals(SplitSnapZone.Top, splitSnapZoneAt(450f, 50f, area, corners = true))
        assertEquals(SplitSnapZone.TopRight, splitSnapZoneAt(800f, 50f, area, corners = true))
        assertEquals(SplitSnapZone.Left, splitSnapZoneAt(100f, 300f, area, corners = true))
        assertEquals(SplitSnapZone.Center, splitSnapZoneAt(450f, 300f, area, corners = true))
        assertEquals(SplitSnapZone.Right, splitSnapZoneAt(800f, 300f, area, corners = true))
        assertEquals(SplitSnapZone.BottomLeft, splitSnapZoneAt(100f, 550f, area, corners = true))
        assertEquals(SplitSnapZone.Bottom, splitSnapZoneAt(450f, 550f, area, corners = true))
        assertEquals(SplitSnapZone.BottomRight, splitSnapZoneAt(800f, 550f, area, corners = true))
        assertEquals(9, splitSnapZoneOrder(phone = false, corners = true).size)
    }

    @Test
    fun `WHEN a snap zone is tapped THEN it applies to the focused pane for all zones on two and three panes`() {
        val two = group(listOf("a", "b"), SplitOrientation.Vertical, listOf(0.4f))
        val three = group(listOf("a", "b", "c"), SplitOrientation.Horizontal, listOf(0.25f, 0.7f))
        SplitSnapZone.entries.forEach { zone ->
            assertEquals(snapTarget(zone, "b", two), snapTapTarget(zone, "b", two))
            assertEquals(snapTarget(zone, "b", three), snapTapTarget(zone, "b", three))
        }
        assertNull(snapTapTarget(SplitSnapZone.Left, "outside", two))
        assertNull(snapTapTarget(SplitSnapZone.Left, null, three))
    }
}
