/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Stage E (ticket 16): the N-pane split layout engine. Row and column layouts for two and three
 * panes, weights/per-boundary ratios, gutters, headers, the min main-axis clamp and divider drag
 * clamps.
 */
class SplitLayoutTest {
    @Test
    fun `WHEN three panes lay out in a row THEN equal ratios share the usable width around two gutters`() {
        val layout =
            splitLayout(
                orientation = SplitOrientation.Horizontal,
                areaLeft = 0,
                areaTop = 0,
                areaWidth = 1000,
                areaHeight = 800,
                ratios = equalSplitRatios(3),
                gutterWidth = 16,
                headerHeight = 44,
            )!!

        assertEquals(3, layout.panes.size)
        assertEquals(2, layout.gutters.size)
        assertEquals(SplitPaneBounds(0, 0, 323, 800), layout.panes[0].card)
        assertEquals(SplitPaneBounds(339, 0, 322, 800), layout.panes[1].card)
        assertEquals(SplitPaneBounds(677, 0, 323, 800), layout.panes[2].card)
        assertEquals(SplitPaneBounds(323, 0, 16, 800), layout.gutters[0])
        assertEquals(SplitPaneBounds(661, 0, 16, 800), layout.gutters[1])
        layout.panes.forEach { pane ->
            assertEquals(SplitPaneBounds(pane.card.left, 0, pane.card.width, 44), pane.header)
            assertEquals(SplitPaneBounds(pane.card.left, 44, pane.card.width, 756), pane.page)
        }
        assertEquals(1000, layout.panes.last().card.left + layout.panes.last().card.width)
    }

    @Test
    fun `WHEN three panes lay out in a column THEN equal ratios share the usable height and headers sit inside each card`() {
        val layout =
            splitLayout(
                orientation = SplitOrientation.Vertical,
                areaLeft = 10,
                areaTop = 20,
                areaWidth = 800,
                areaHeight = 1000,
                ratios = equalSplitRatios(3),
                gutterWidth = 10,
                headerHeight = 30,
            )!!

        assertEquals(3, layout.panes.size)
        assertEquals(SplitPaneBounds(10, 20, 800, 327), layout.panes[0].card)
        assertEquals(SplitPaneBounds(10, 357, 800, 326), layout.panes[1].card)
        assertEquals(SplitPaneBounds(10, 693, 800, 327), layout.panes[2].card)
        assertEquals(SplitPaneBounds(10, 347, 800, 10), layout.gutters[0])
        assertEquals(SplitPaneBounds(10, 683, 800, 10), layout.gutters[1])
        layout.panes.forEach { pane ->
            assertEquals(SplitPaneBounds(10, pane.card.top, 800, 30), pane.header)
            assertEquals(SplitPaneBounds(10, pane.card.top + 30, 800, pane.card.height - 30), pane.page)
        }
        assertEquals(1020, layout.panes.last().card.top + layout.panes.last().card.height)
    }

    @Test
    fun `GIVEN unequal ratios WHEN two panes lay out THEN each pane gets its weighted share`() {
        val layout =
            splitLayout(
                orientation = SplitOrientation.Horizontal,
                areaLeft = 10,
                areaTop = 20,
                areaWidth = 1016,
                areaHeight = 600,
                ratios = listOf(0.6f),
                gutterWidth = 16,
                headerHeight = 44,
            )!!

        assertEquals(SplitPaneBounds(10, 20, 600, 600), layout.panes[0].card)
        assertEquals(SplitPaneBounds(610, 20, 16, 600), layout.gutters.single())
        assertEquals(SplitPaneBounds(626, 20, 400, 600), layout.panes[1].card)
        assertEquals(SplitPaneBounds(10, 64, 600, 556), layout.panes[0].page)
        assertEquals(SplitPaneBounds(626, 64, 400, 556), layout.panes[1].page)
    }

    @Test
    fun `WHEN headers are hidden THEN every card fills its area and headers have zero height`() {
        val layout =
            splitLayout(
                orientation = SplitOrientation.Vertical,
                areaLeft = 0,
                areaTop = 40,
                areaWidth = 800,
                areaHeight = 1000,
                ratios = listOf(0.5f),
                gutterWidth = 16,
                headerHeight = 0,
            )!!

        assertEquals(SplitPaneBounds(0, 40, 800, 492), layout.panes[0].card)
        assertEquals(SplitPaneBounds(0, 548, 800, 492), layout.panes[1].card)
        assertEquals(SplitPaneBounds(0, 532, 800, 16), layout.gutters.single())
        layout.panes.forEach { pane ->
            assertEquals(0, pane.header.height)
            assertEquals(pane.card, pane.page)
        }
    }

    @Test
    fun `GIVEN a ratio below the minimum WHEN two panes lay out in a row THEN the min pane size clamps the split`() {
        val layout =
            splitLayout(
                orientation = SplitOrientation.Horizontal,
                areaLeft = 0,
                areaTop = 0,
                areaWidth = 1000,
                areaHeight = 800,
                ratios = listOf(0.05f),
                gutterWidth = 16,
                headerHeight = 44,
                minPaneMainSizePx = 240,
            )!!

        assertEquals(240, layout.panes[0].card.width)
        assertEquals(744, layout.panes[1].card.width)
        assertEquals(0.2439f, layout.ratios.single(), 0.001f)
    }

    @Test
    fun `GIVEN three panes and a tiny middle ratio WHEN they lay out THEN both side panes keep the minimum and the middle takes the rest`() {
        val layout =
            splitLayout(
                orientation = SplitOrientation.Horizontal,
                areaLeft = 0,
                areaTop = 0,
                areaWidth = 1000,
                areaHeight = 800,
                ratios = listOf(0.1f, 0.9f),
                gutterWidth = 16,
                headerHeight = 44,
                minPaneMainSizePx = 220,
            )!!

        assertEquals(listOf(220, 528, 220), layout.panes.map { it.card.width })
        assertEquals(220, layout.gutters[0].left)
        assertEquals(764, layout.gutters[1].left)
    }

    @Test
    fun `GIVEN a column split and a too-small ratio THEN the min height clamps the panes`() {
        val layout =
            splitLayout(
                orientation = SplitOrientation.Vertical,
                areaLeft = 0,
                areaTop = 0,
                areaWidth = 800,
                areaHeight = 500,
                ratios = listOf(0.1f),
                gutterWidth = 10,
                headerHeight = 30,
                minPaneMainSizePx = 220,
            )!!

        assertEquals(listOf(220, 270), layout.panes.map { it.card.height })
        assertEquals(190, layout.panes[0].page.height)
        assertEquals(240, layout.panes[1].page.height)
    }

    @Test
    fun `GIVEN no room for every pane at its minimum THEN the panes still lay out without dropping any`() {
        val row =
            splitLayout(
                orientation = SplitOrientation.Horizontal,
                areaLeft = 0,
                areaTop = 0,
                areaWidth = 600,
                areaHeight = 800,
                ratios = equalSplitRatios(3),
                gutterWidth = 16,
                headerHeight = 44,
                minPaneMainSizePx = 220,
            )!!
        val column =
            splitLayout(
                orientation = SplitOrientation.Vertical,
                areaLeft = 0,
                areaTop = 0,
                areaWidth = 800,
                areaHeight = 500,
                ratios = equalSplitRatios(3),
                gutterWidth = 16,
                headerHeight = 44,
                minPaneMainSizePx = 220,
            )!!

        assertEquals(listOf(189, 190, 189), row.panes.map { it.card.width })
        assertEquals(600, row.panes.last().card.left + row.panes.last().card.width)
        assertEquals(listOf(156, 156, 156), column.panes.map { it.card.height })
        assertEquals(500, column.panes.last().card.top + column.panes.last().card.height)
        assertNull(
            splitLayout(
                orientation = SplitOrientation.Horizontal,
                areaLeft = 0,
                areaTop = 0,
                areaWidth = 0,
                areaHeight = 800,
                ratios = equalSplitRatios(2),
                gutterWidth = 16,
                headerHeight = 0,
            ),
        )
        assertNull(
            splitLayout(
                orientation = SplitOrientation.Horizontal,
                areaLeft = 0,
                areaTop = 0,
                areaWidth = 1000,
                areaHeight = 44,
                ratios = equalSplitRatios(2),
                gutterWidth = 16,
                headerHeight = 44,
            ),
        )
    }

    @Test
    fun `GIVEN three panes WHEN a divider drags to its limits THEN it clamps to the adjacent pane minimums and keeps the other boundary`() {
        val usable = 1000 - 2 * 16
        val minFraction = 200f / usable
        val ratios = equalSplitRatios(3)
        val drag0 =
            SplitDividerDrag(
                startCentreX = ratios[0] * usable + 8f,
                areaWidth = 1000,
                gutterWidth = 16,
                boundaryIndex = 0,
                boundaryCount = 2,
                ratios = ratios,
                minPaneMainSize = 200,
            )
        val drag1 =
            SplitDividerDrag(
                startCentreX = ratios[1] * usable + 16f + 8f,
                areaWidth = 1000,
                gutterWidth = 16,
                boundaryIndex = 1,
                boundaryCount = 2,
                ratios = ratios,
                minPaneMainSize = 200,
            )

        assertEquals(1f / 3f, drag0.update(ratios[0] * usable + 8f).ratio, 0.001f)
        val leftEdge = drag0.update(-500f)
        assertEquals(SPLIT_DIVIDER_DRAG_MIN_RATIO, leftEdge.ratio, 0.001f)
        assertEquals(SplitDividerEdge.Left, leftEdge.enteredEdge)
        assertEquals(SplitDividerRelease.Dissolve, drag0.release(-500f))
        assertEquals(2f / 3f - minFraction, drag0.update(1500f).ratio, 0.001f)
        assertEquals(2f / 3f, drag1.update(ratios[1] * usable + 24f).ratio, 0.001f)
        assertEquals(1f / 3f + minFraction, drag1.update(-500f).ratio, 0.001f)
        val rightEdge = drag1.update(1500f)
        assertEquals(SPLIT_DIVIDER_DRAG_MAX_RATIO, rightEdge.ratio, 0.001f)
        assertEquals(SplitDividerEdge.Right, rightEdge.enteredEdge)
        assertEquals(SplitDividerRelease.Dissolve, drag1.release(1500f))
    }

    @Test
    fun `WHEN the divider handle is on a column split THEN its grabber is a horizontal pill and its drag follows the y axis`() {
        val horizontalGutter = SplitPaneBounds(left = 0, top = 492, width = 800, height = 16)
        val grabber = splitDividerGrabberBounds(horizontalGutter, density = 2f, verticalSplit = true)

        assertTrue("a horizontal gutter gets a horizontal pill", grabber.width > grabber.height)
        assertEquals(400f, grabber.left + grabber.width / 2f, 0.5f)
        assertEquals(500f, grabber.top + grabber.height / 2f, 0.5f)
    }
}
