/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Ticket 30a: the sliding canvas geometry for horizontal split branches. */
@RunWith(AndroidJUnit4::class)
class SplitCanvasTest {
    private val area = SplitPaneBounds(0, 0, 1000, 800)

    private fun canvas(
        group: SplitGroup,
        focused: String,
        horizontalCanvas: Boolean = true,
        verticalCanvas: Boolean = false,
        headerHeight: Int = 40,
    ): SplitCanvasLayout? =
        splitCanvasLayout(
            group = group,
            focusedTabId = focused,
            areaLeft = area.left,
            areaTop = area.top,
            areaWidth = area.width,
            areaHeight = area.height,
            gutterWidth = 16,
            headerHeight = headerHeight,
            horizontalCanvas = horizontalCanvas,
            verticalCanvas = verticalCanvas,
        )

    @Test
    fun `THEN Canvas split mode is always on for phones and a tablet setting that defaults off`() {
        assertFalse(splitCanvasEnabled(phone = false, setting = false))
        assertTrue(splitCanvasEnabled(phone = false, setting = true))
        assertTrue(splitCanvasEnabled(phone = true, setting = false))
        assertTrue(splitCanvasEnabled(phone = true, setting = true))
        assertFalse(InMemorySidebarModeStore().canvasSplitMode.value)
    }

    @Test
    fun `THEN vertical Dynamic canvas split is independent of the horizontal Canvas split mode and defaults off`() {
        assertFalse(dynamicCanvasSplitEnabled(setting = false))
        assertTrue(dynamicCanvasSplitEnabled(setting = true))
        assertFalse(InMemorySidebarModeStore().dynamicCanvasSplit.value)
        assertFalse(splitCanvasEnabled(phone = false, setting = false))
    }

    @Test
    fun `GIVEN horizontal canvas off and Dynamic canvas on THEN only vertical branches use the sliding canvas`() {
        val horizontalOnly = SplitGroup(listOf("a", "b"), SplitOrientation.Horizontal)
        assertNull(canvas(horizontalOnly, "a", horizontalCanvas = false, verticalCanvas = true))

        val verticalOnly = SplitGroup(listOf("a", "b"), SplitOrientation.Vertical)
        assertNotNull(canvas(verticalOnly, "a", horizontalCanvas = false, verticalCanvas = true))

        val tree =
            SplitNode.Branch(
                SplitOrientation.Horizontal,
                SplitNode.Pane("a"),
                SplitNode.Branch(SplitOrientation.Vertical, SplitNode.Pane("b"), SplitNode.Pane("c"), 0.5f),
                0.5f,
            )
        val result = canvas(SplitGroup(tree), "b", horizontalCanvas = false, verticalCanvas = true)!!
        assertFalse(result.layout.branches.first { it.orientation == SplitOrientation.Horizontal }.canvas)
        assertTrue(result.layout.branches.first { it.orientation == SplitOrientation.Vertical }.canvas)
        val sliver = result.slivers.single()
        assertEquals(SplitCanvasSliverEdge.Bottom, sliver.edge)
        assertEquals("c", sliver.targetTabId)
    }

    @Test
    fun `GIVEN three stacked panes in a vertical canvas THEN the focused middle pane is 90 percent with 5 percent slivers top and bottom`() {
        val group = SplitGroup(listOf("a", "b", "c"), SplitOrientation.Vertical)
        val result = canvas(group, "b", horizontalCanvas = true, verticalCanvas = true)!!

        val panes = result.layout.panes
        assertEquals(SplitPaneBounds(0, -680, 1000, 720), panes[0].card)
        assertEquals(SplitPaneBounds(0, 40, 1000, 720), panes[1].card)
        assertEquals(SplitPaneBounds(0, 760, 1000, 720), panes[2].card)
        assertEquals(SplitCanvasTranslation(0f, -680f), result.translations.getValue("b"))
        assertEquals(
            listOf(
                Triple(SplitCanvasSliverEdge.Top, "a", SplitPaneBounds(0, 0, 1000, 40)),
                Triple(SplitCanvasSliverEdge.Bottom, "c", SplitPaneBounds(0, 760, 1000, 40)),
            ),
            result.slivers.map { Triple(it.edge, it.targetTabId, it.bounds) },
        )
    }

    @Test
    fun `GIVEN a mixed dynamic tree WHEN focus moves to the lower nested pane THEN both strips translate without resizing pages`() {
        val tree =
            SplitNode.Branch(
                SplitOrientation.Horizontal,
                SplitNode.Pane("a"),
                SplitNode.Branch(SplitOrientation.Vertical, SplitNode.Pane("b"), SplitNode.Pane("c"), 0.5f),
                0.5f,
            )
        val group = SplitGroup(tree)
        val onB = canvas(group, "b", horizontalCanvas = true, verticalCanvas = true)!!
        val onC = canvas(group, "c", horizontalCanvas = true, verticalCanvas = true)!!

        assertEquals(SplitPaneBounds(80, 64, 920, 736), onC.layout.panes[2].card)
        assertEquals(SplitPaneBounds(80, -672, 920, 736), onC.layout.panes[1].card)
        assertEquals(SplitCanvasTranslation(-840f, -672f), onC.translations.getValue("c"))
        assertEquals(
            setOf(
                Triple(SplitCanvasSliverEdge.Left, "a", SplitPaneBounds(0, 0, 80, 800)),
                Triple(SplitCanvasSliverEdge.Top, "b", SplitPaneBounds(80, 0, 920, 64)),
            ),
            onC.slivers.map { Triple(it.edge, it.targetTabId, it.bounds) }.toSet(),
        )
        assertEquals(onB.basePanes.map { it.page.width to it.page.height }, onC.basePanes.map { it.page.width to it.page.height })
    }

    @Test
    fun `GIVEN a canvas group on a narrow window THEN rotating lays the same focused pane out at the new width and height`() {
        val group = SplitGroup(listOf("a", "b"), SplitOrientation.Horizontal)
        val portrait =
            splitCanvasLayout(
                group = group,
                focusedTabId = "b",
                areaLeft = 0,
                areaTop = 0,
                areaWidth = 800,
                areaHeight = 1200,
                gutterWidth = 16,
                headerHeight = 40,
                horizontalCanvas = true,
            )!!

        assertEquals(736, portrait.layout.panes[1].card.width)
        assertEquals(1160, portrait.layout.panes[1].page.height)
        assertEquals(64, portrait.layout.panes[1].card.left)
        assertEquals(SplitPaneBounds(0, 0, 64, 1200), portrait.slivers.single().bounds)
    }

    @Test
    fun `WHEN a canvas pane is edge-closed and undone THEN the pre-drag group and its canvas geometry return`() {
        val prefs = InMemorySettingsBackend()
        SplitView.attach(SplitGroupStore(prefs))
        try {
            SplitView.start("a", "b")
            SplitView.addPane("c")
            val origin = SplitView.group.value!!
            val layout = canvas(origin, "b")!!
            val edgePane = splitEdgeDragPaneToDetach(origin, layout.layout.branches[1], SplitDividerEdge.Right)!!
            assertEquals("c", edgePane)

            SplitView.removePane(edgePane)
            assertEquals(listOf("a", "b"), SplitView.group.value!!.paneIds)
            assertNotNull(canvas(SplitView.group.value!!, "b"))

            SplitView.replaceGroup(origin)
            assertEquals(listOf("a", "b", "c"), SplitView.group.value!!.paneIds)
            val restored = canvas(SplitView.group.value!!, "b")!!
            assertEquals(2, restored.slivers.size)
            assertEquals(50, restored.slivers.first { it.edge == SplitCanvasSliverEdge.Left }.bounds.width)
        } finally {
            SplitView.dissolve()
        }
    }

    @Test
    fun `WHEN a canvas split is rearranged with a corner snap THEN the mixed tree still lays out with canvas branches`() {
        val prefs = InMemorySettingsBackend()
        SplitView.attach(SplitGroupStore(prefs))
        try {
            SplitView.start("a", "b")
            SplitView.addPane("c")
            assertTrue(SplitView.applySnapTarget(SplitSnapZone.TopRight, "b"))
            val group = SplitView.group.value!!
            val horizontalOnly = canvas(group, "b", horizontalCanvas = true, verticalCanvas = false)!!
            assertEquals(3, horizontalOnly.layout.panes.size)
            assertTrue(horizontalOnly.layout.panes.all { it.page.width > 0 && it.page.height > 0 })
            assertEquals(2, horizontalOnly.layout.branches.size)
            val dynamic = canvas(group, "b", horizontalCanvas = true, verticalCanvas = true)!!
            assertEquals(3, dynamic.layout.panes.size)
            assertTrue(dynamic.layout.panes.all { it.page.width > 0 && it.page.height > 0 })
            assertTrue(dynamic.slivers.isNotEmpty())
        } finally {
            SplitView.dissolve()
        }
    }

    @Test
    fun `GIVEN a phone group THEN the three-pane limit applies while canvas always applies to left-right`() {
        val prefs = InMemorySettingsBackend()
        SplitView.attach(SplitGroupStore(prefs))
        try {
            SplitView.start("a", "b")
            assertTrue(SplitView.addPane("c", phone = true))
            assertEquals(3, SplitView.group.value?.paneIds?.size)
            assertFalse(SplitView.addPane("d", phone = true))
            assertEquals(3, SplitView.group.value?.paneIds?.size)
            val phoneGroup = SplitGroup(listOf("other", "main"), SplitOrientation.Horizontal, SPLIT_PHONE_DEFAULT_LEFT_RATIO)
            val phoneCanvas =
                splitCanvasLayout(
                    group = phoneGroup,
                    focusedTabId = "main",
                    areaLeft = 0,
                    areaTop = 0,
                    areaWidth = 400,
                    areaHeight = 700,
                    gutterWidth = 16,
                    headerHeight = 24,
                    horizontalCanvas = true,
                )!!
            assertEquals(368, phoneCanvas.layout.panes[1].card.width)
            assertEquals(32, phoneCanvas.layout.panes[1].card.left)
        } finally {
            SplitView.dissolve()
        }
    }

    @Test
    fun `GIVEN a two-pane horizontal split WHEN the first pane is focused THEN it fills 92 percent and the second peeks 8 percent on the right`() {
        val group = SplitGroup(listOf("a", "b"), SplitOrientation.Horizontal)
        val result = canvas(group, "a")!!

        assertEquals(0.92f, splitCanvasFocusedFraction(2), 0.0001f)
        val a = result.layout.panes[0]
        val b = result.layout.panes[1]
        assertEquals(SplitPaneBounds(0, 0, 920, 800), a.card)
        assertEquals(SplitPaneBounds(920, 0, 920, 800), b.card)
        assertEquals(SplitPaneBounds(0, 40, 920, 760), a.page)
        assertEquals(SplitCanvasTranslation(0f, 0f), result.translations.getValue("a"))
        assertEquals(SplitCanvasTranslation(0f, 0f), result.translations.getValue("b"))

        val sliver = result.slivers.single()
        assertEquals(SplitCanvasSliverEdge.Right, sliver.edge)
        assertEquals("b", sliver.targetTabId)
        assertEquals(1, sliver.targetPaneIndex)
        assertEquals(SplitPaneBounds(920, 0, 80, 800), sliver.bounds)
    }

    @Test
    fun `GIVEN a two-pane horizontal split WHEN the second pane is focused THEN both pages keep their size and the strip slides 84 percent`() {
        val group = SplitGroup(listOf("a", "b"), SplitOrientation.Horizontal)
        val first = canvas(group, "a")!!
        val second = canvas(group, "b")!!

        // Pages never resize: the same widths and heights on both panes in both focuses.
        assertEquals(listOf(920 to 760, 920 to 760), first.basePanes.map { it.page.width to it.page.height })
        assertEquals(first.basePanes.map { it.page.width to it.page.height }, second.basePanes.map { it.page.width to it.page.height })

        val a = second.layout.panes[0]
        val b = second.layout.panes[1]
        assertEquals(-840, a.card.left)
        assertEquals(920, a.card.width)
        assertEquals(80, b.card.left)
        assertEquals(920, b.card.width)
        assertEquals(SplitCanvasTranslation(-840f, 0f), second.translations.getValue("a"))
        assertEquals(SplitCanvasTranslation(-840f, 0f), second.translations.getValue("b"))

        val sliver = second.slivers.single()
        assertEquals(SplitCanvasSliverEdge.Left, sliver.edge)
        assertEquals("a", sliver.targetTabId)
        assertEquals(0, sliver.targetPaneIndex)
        assertEquals(SplitPaneBounds(0, 0, 80, 800), sliver.bounds)
    }

    @Test
    fun `GIVEN three panes in a horizontal canvas THEN the focused pane is 90 percent with 5 percent slivers either side in the middle and 10 percent at an end`() {
        val group = SplitGroup(listOf("a", "b", "c"), SplitOrientation.Horizontal)
        val middle = canvas(group, "b")!!

        assertEquals(0.90f, splitCanvasFocusedFraction(3), 0.0001f)
        val panes = middle.layout.panes
        assertEquals(-850, panes[0].card.left)
        assertEquals(50, panes[1].card.left)
        assertEquals(950, panes[2].card.left)
        panes.forEach { assertEquals(900, it.card.width) }
        assertEquals(SplitCanvasTranslation(-850f, 0f), middle.translations.getValue("b"))
        assertEquals(
            listOf(
                Triple(SplitCanvasSliverEdge.Left, "a", SplitPaneBounds(0, 0, 50, 800)),
                Triple(SplitCanvasSliverEdge.Right, "c", SplitPaneBounds(950, 0, 50, 800)),
            ),
            middle.slivers.map { Triple(it.edge, it.targetTabId, it.bounds) },
        )

        val first = canvas(group, "a")!!
        assertEquals(0, first.layout.panes[0].card.left)
        assertEquals(SplitPaneBounds(900, 0, 100, 800), first.slivers.single().bounds)
        assertEquals("b", first.slivers.single().targetTabId)
        assertEquals(SplitCanvasSliverEdge.Right, first.slivers.single().edge)

        val last = canvas(group, "c")!!
        assertEquals(100, last.layout.panes[2].card.left)
        assertEquals(SplitPaneBounds(0, 0, 100, 800), last.slivers.single().bounds)
        assertEquals("b", last.slivers.single().targetTabId)
        assertEquals(SplitCanvasSliverEdge.Left, last.slivers.single().edge)
    }

    @Test
    fun `GIVEN a vertical split WHEN Dynamic canvas is off THEN there is no canvas layout and WHEN on THEN it slides vertically`() {
        val group = SplitGroup(listOf("a", "b"), SplitOrientation.Vertical)
        assertNull(canvas(group, "a", horizontalCanvas = true, verticalCanvas = false))

        val result = canvas(group, "b", horizontalCanvas = true, verticalCanvas = true)!!
        val a = result.layout.panes[0]
        val b = result.layout.panes[1]
        assertEquals(736, a.card.height)
        assertEquals(736, b.card.height)
        assertEquals(-672, a.card.top)
        assertEquals(64, b.card.top)
        assertEquals(0, a.card.left)
        assertEquals(1000, a.card.width)
        val sliver = result.slivers.single()
        assertEquals(SplitCanvasSliverEdge.Top, sliver.edge)
        assertEquals("a", sliver.targetTabId)
        assertEquals(SplitPaneBounds(0, 0, 1000, 64), sliver.bounds)
    }

    @Test
    fun `GIVEN a mixed horizontal and vertical tree WHEN only horizontal canvas is on THEN the row slides and the stacked pair stays a normal split`() {
        val tree =
            SplitNode.Branch(
                SplitOrientation.Horizontal,
                SplitNode.Pane("a"),
                SplitNode.Branch(SplitOrientation.Vertical, SplitNode.Pane("b"), SplitNode.Pane("c"), 0.5f),
                0.5f,
            )
        val group = SplitGroup(tree)
        val result = canvas(group, "b", horizontalCanvas = true, verticalCanvas = false)!!

        // Root horizontal canvas: a is left in a 92% item, the stacked pair is the right 92% item.
        // The pair splits its 920dp-wide region vertically: 392 + 16 + 392 = 800.
        val a = result.layout.panes[0]
        val b = result.layout.panes[1]
        val c = result.layout.panes[2]
        assertEquals(-840, a.card.left)
        assertEquals(920, a.card.width)
        assertEquals(80, b.card.left)
        assertEquals(920, b.card.width)
        assertEquals(0, b.card.top)
        assertEquals(392, b.card.height)
        assertEquals(408, c.card.top)
        assertEquals(392, c.card.height)
        assertEquals(SplitCanvasTranslation(-840f, 0f), result.translations.getValue("b"))
        assertEquals(SplitCanvasTranslation(-840f, 0f), result.translations.getValue("c"))
        // The parked horizontal item's left edge is the sliver.
        val sliver = result.slivers.single()
        assertEquals(SplitCanvasSliverEdge.Left, sliver.edge)
        assertEquals("a", sliver.targetTabId)
        assertEquals(SplitPaneBounds(0, 0, 80, 800), sliver.bounds)

        // Focus on a keeps the stacked pair parked to the right but still laid out normally.
        val onA = canvas(group, "a", horizontalCanvas = true, verticalCanvas = false)!!
        assertEquals(0, onA.layout.panes[0].card.left)
        assertEquals(920, onA.layout.panes[1].card.left)
        assertEquals(392, onA.layout.panes[1].card.height)
        assertEquals(408, onA.layout.panes[2].card.top)
        assertEquals(SplitCanvasSliverEdge.Right, onA.slivers.single().edge)
        assertEquals("b", onA.slivers.single().targetTabId)
    }

    @Test
    fun `GIVEN a mixed tree WHEN Dynamic canvas is on THEN both the row and the stacked pair slide with their slivers`() {
        val tree =
            SplitNode.Branch(
                SplitOrientation.Horizontal,
                SplitNode.Pane("a"),
                SplitNode.Branch(SplitOrientation.Vertical, SplitNode.Pane("b"), SplitNode.Pane("c"), 0.5f),
                0.5f,
            )
        val group = SplitGroup(tree)
        val result = canvas(group, "b", horizontalCanvas = true, verticalCanvas = true)!!

        // Root: stacked pair item focused (left 8% sliver of a). Inside the pair: b focused at 92% height,
        // c peeks 8% of the pair's 800dp region at the bottom.
        assertEquals(SplitPaneBounds(80, 0, 920, 736), result.layout.panes[1].card)
        assertEquals(SplitPaneBounds(80, 736, 920, 736), result.layout.panes[2].card)
        assertFalse(result.slivers.isEmpty())
        val rootSliver = result.slivers.first { it.edge == SplitCanvasSliverEdge.Left }
        assertEquals("a", rootSliver.targetTabId)
        assertEquals(SplitPaneBounds(0, 0, 80, 800), rootSliver.bounds)
        val nestedSliver = result.slivers.first { it.edge == SplitCanvasSliverEdge.Bottom }
        assertEquals("c", nestedSliver.targetTabId)
        assertEquals(SplitPaneBounds(80, 736, 920, 64), nestedSliver.bounds)
        assertEquals(SplitCanvasTranslation(-840f, 0f), result.translations.getValue("b"))
        assertEquals(SplitCanvasTranslation(-840f, 0f), result.translations.getValue("c"))
    }

    @Test
    fun `WHEN the spring runs THEN it starts at zero, overshoots slightly and settles at one and below Full motion it snaps`() {
        assertEquals(0f, splitCanvasSpringProgress(0f), 0.0001f)
        assertEquals(1f, splitCanvasSpringProgress(2f), 0.01f)
        val samples = (1..60).map { splitCanvasSpringProgress(it * 0.01f) }
        assertTrue("the spring slightly overshoots its target", samples.max() > 1.01f)
        assertTrue("and settles back without staying past it", samples.last() in 0.99f..1.01f)
        assertTrue(splitCanvasAnimates(AnimationLevel.Full))
        assertFalse(splitCanvasAnimates(AnimationLevel.Reduced))
        assertFalse(splitCanvasAnimates(AnimationLevel.Off))
    }

    @Test
    fun `WHEN a sliver is dragged toward its parked pane THEN the preview follows the finger up to the whole pane and commits past a quarter`() {
        val left = SplitCanvasSliver(SplitPaneBounds(0, 0, 80, 800), "a", 0, SplitCanvasSliverEdge.Left)
        val right = SplitCanvasSliver(SplitPaneBounds(920, 0, 80, 800), "b", 1, SplitCanvasSliverEdge.Right)

        assertEquals(0f, splitCanvasPreviewFraction(left, -30f, 920f), 0.0001f)
        assertEquals(0.5f, splitCanvasPreviewFraction(left, 460f, 920f), 0.0001f)
        assertEquals(1f, splitCanvasPreviewFraction(left, 2000f, 920f), 0.0001f)
        assertEquals(0.5f, splitCanvasPreviewFraction(right, -460f, 920f), 0.0001f)
        assertEquals(0f, splitCanvasPreviewFraction(right, 460f, 920f), 0.0001f)

        assertFalse(splitCanvasDragCommits(0.24f))
        assertTrue(splitCanvasDragCommits(0.25f))
        assertTrue(splitCanvasDragCommits(1f))
    }

    @Test
    fun `WHEN translations are interpolated THEN each pane lerps from its start to its target`() {
        val from = mapOf("a" to SplitCanvasTranslation(0f, 0f), "b" to SplitCanvasTranslation(0f, 0f))
        val to = mapOf("a" to SplitCanvasTranslation(-920f, 0f), "b" to SplitCanvasTranslation(-920f, 0f))

        val half = splitCanvasLerpTranslations(from, to, 0.5f)

        assertEquals(SplitCanvasTranslation(-460f, 0f), half.getValue("a"))
        assertEquals(SplitCanvasTranslation(-460f, 0f), half.getValue("b"))
        assertEquals(to, splitCanvasLerpTranslations(from, to, 1f))
        assertEquals(from, splitCanvasLerpTranslations(from, to, 0f))
    }

    private fun canvasDrag(geometry: SplitDividerDragGeometry): SplitDividerDrag =
        SplitDividerDrag(
            startCentreX = geometry.centreX,
            areaWidth = geometry.areaWidth,
            gutterWidth = geometry.gutterWidth,
            areaStart = geometry.areaStart,
            boundaryIndex = geometry.boundaryIndex,
            boundaryCount = geometry.boundaryCount,
            ratios = geometry.ratios,
            minPaneMainSize = geometry.minPaneMainSize,
            customLowFraction = geometry.customLowFraction,
            customHighFraction = geometry.customHighFraction,
            outerStartAllowed = geometry.outerStartAllowed,
            outerEndAllowed = geometry.outerEndAllowed,
            canvasEdge = geometry.canvasEdge,
            canvasEdgeDistancePx = geometry.canvasEdgeDistancePx,
            canvasBaseRatio = geometry.canvasBaseRatio,
            canvasResizeSpanPx = geometry.canvasResizeSpanPx,
        )

    @Test
    fun `GIVEN a canvas branch WHEN the divider seam geometry is read THEN the handle sits on the focused pane edge and edge drags dissolve or close`() {
        val two = SplitGroup(listOf("a", "b"), SplitOrientation.Horizontal)
        val first = canvas(two, "a")!!
        val geometryFirst = splitDividerDragGeometryFor(two, first.layout, 0, dividerThickness = 16, minSizePx = 220)!!
        assertEquals(920f, geometryFirst.centreX, 0.5f)
        assertEquals(SplitDividerEdge.Right, geometryFirst.canvasEdge)
        assertEquals(80f, geometryFirst.canvasEdgeDistancePx, 0.5f)
        val outward = canvasDrag(geometryFirst)
        val partial = outward.update(geometryFirst.centreX + 20f)
        assertNull(partial.enteredEdge)
        assertEquals(0.5f, partial.ratio, 0.001f)
        val armed = outward.update(geometryFirst.centreX + 45f)
        assertEquals(SplitDividerEdge.Right, armed.enteredEdge)
        assertEquals(SplitDividerRelease.Dissolve, outward.release(geometryFirst.centreX + 45f))
        assertEquals(SplitDividerRelease.Settle(0.5f), canvasDrag(geometryFirst).release(geometryFirst.centreX + 20f))
        // Dragging inward still moves the stored ratio in the normal range with drag ticks.
        val inward = canvasDrag(geometryFirst).update(geometryFirst.centreX - 200f)
        assertEquals(0.5f - 200f / (1000f - 16f), inward.ratio, 0.002f)
        assertTrue("the inward drag ticks feedback on the fixed canvas seam", inward.tick)

        val second = canvas(two, "b")!!
        val geometrySecond = splitDividerDragGeometryFor(two, second.layout, 0, dividerThickness = 16, minSizePx = 220)!!
        assertEquals(80f, geometrySecond.centreX, 0.5f)
        assertEquals(SplitDividerEdge.Left, geometrySecond.canvasEdge)
        assertEquals(SplitDividerRelease.Dissolve, canvasDrag(geometrySecond).release(geometrySecond.centreX - 45f))
        assertEquals(SplitDividerRelease.Dissolve, canvasDrag(geometrySecond).release(geometrySecond.centreX - 400f))

        val three = SplitGroup(listOf("a", "b", "c"), SplitOrientation.Horizontal)
        val middle = canvas(three, "b")!!
        val leftGeometry = splitDividerDragGeometryFor(three, middle.layout, 0, dividerThickness = 16, minSizePx = 220)!!
        val rightGeometry = splitDividerDragGeometryFor(three, middle.layout, 1, dividerThickness = 16, minSizePx = 220)!!
        assertEquals(50f, leftGeometry.centreX, 1f)
        assertEquals(950f, rightGeometry.centreX, 1f)
        assertEquals(SplitDividerEdge.Left, leftGeometry.canvasEdge)
        assertEquals(SplitDividerEdge.Right, rightGeometry.canvasEdge)
        assertEquals(SplitDividerRelease.Dissolve, canvasDrag(leftGeometry).release(leftGeometry.centreX - 30f))
        assertEquals(SplitDividerRelease.Dissolve, canvasDrag(rightGeometry).release(rightGeometry.centreX + 30f))
        assertEquals("a", splitEdgeDragPaneToDetach(three, middle.layout.branches[0], SplitDividerEdge.Left))
        assertEquals("c", splitEdgeDragPaneToDetach(three, middle.layout.branches[1], SplitDividerEdge.Right))
    }

    @Test
    fun `GIVEN a mixed tree WHEN focus sits outside a nested canvas branch THEN the parked pane is covered by a sliver`() {
        val nestedSecond =
            SplitGroup(
                SplitNode.Branch(
                    SplitOrientation.Vertical,
                    SplitNode.Pane("a"),
                    SplitNode.Branch(SplitOrientation.Horizontal, SplitNode.Pane("b"), SplitNode.Pane("c"), 0.5f),
                    0.5f,
                ),
            )
        val onA = canvas(nestedSecond, "a", horizontalCanvas = true, verticalCanvas = false)!!
        val parkedC = onA.layout.panes[2].card
        val sliverC = onA.slivers.single()
        assertEquals(SplitCanvasSliverEdge.Right, sliverC.edge)
        assertEquals("c", sliverC.targetTabId)
        assertEquals(2, sliverC.targetPaneIndex)
        assertTrue(
            "the sliver covers the visible parked pane: ${sliverC.bounds} vs ${parkedC}",
            sliverC.bounds.left <= 920 && sliverC.bounds.left + sliverC.bounds.width == 1000 &&
                sliverC.bounds.top <= parkedC.top && sliverC.bounds.top + sliverC.bounds.height >= parkedC.top + parkedC.height,
        )

        val nestedFirst =
            SplitGroup(
                SplitNode.Branch(
                    SplitOrientation.Vertical,
                    SplitNode.Branch(SplitOrientation.Horizontal, SplitNode.Pane("a"), SplitNode.Pane("b"), 0.5f),
                    SplitNode.Pane("c"),
                    0.5f,
                ),
            )
        val onC = canvas(nestedFirst, "c", horizontalCanvas = true, verticalCanvas = false)!!
        val parkedB = onC.layout.panes[1].card
        val sliverB = onC.slivers.single()
        assertEquals(SplitCanvasSliverEdge.Right, sliverB.edge)
        assertEquals("b", sliverB.targetTabId)
        assertTrue(
            "the sliver covers the visible parked pane: ${sliverB.bounds} vs ${parkedB}",
            sliverB.bounds.left <= 920 && sliverB.bounds.left + sliverB.bounds.width == 1000 &&
                sliverB.bounds.top <= parkedB.top && sliverB.bounds.top + sliverB.bounds.height >= parkedB.top + parkedB.height,
        )
    }

    @Test
    fun `GIVEN a parked canvas item with a nested canvas branch WHEN focus is outside THEN only the parent sliver covers it`() {
        val tree =
            SplitNode.Branch(
                SplitOrientation.Horizontal,
                SplitNode.Pane("a"),
                SplitNode.Branch(SplitOrientation.Vertical, SplitNode.Pane("b"), SplitNode.Pane("c"), 0.5f),
                0.5f,
            )
        val layout = canvas(SplitGroup(tree), "a", horizontalCanvas = true, verticalCanvas = true)!!

        val sliver = layout.slivers.single()
        assertEquals(SplitCanvasSliverEdge.Right, sliver.edge)
        assertEquals("b", sliver.targetTabId)
        assertEquals(SplitPaneBounds(920, 0, 80, 800), sliver.bounds)
    }

    @Test
    fun `GIVEN a canvas focus spring or sliver preview THEN overlays follow the pane translations`() {
        val group = SplitGroup(listOf("a", "b"), SplitOrientation.Horizontal)
        val onA = canvas(group, "a")!!
        val onB = canvas(group, "b")!!
        val start = onA.translations
        val end = onB.translations
        assertEquals(SplitCanvasTranslation(840f, 0f), splitCanvasOverlayTranslation("a", start, end))
        assertEquals(SplitCanvasTranslation(840f, 0f), splitCanvasOverlayTranslation("b", start, end))
        val half = splitCanvasLerpTranslations(start, end, 0.5f)
        assertEquals(SplitCanvasTranslation(420f, 0f), splitCanvasOverlayTranslation("a", half, end))
        assertEquals(SplitCanvasTranslation(420f, 0f), splitCanvasOverlayTranslation("b", half, end))
        assertEquals(SplitCanvasTranslation.Zero, splitCanvasOverlayTranslation("a", end, end))
        assertEquals(SplitCanvasTranslation.Zero, splitCanvasOverlayTranslation(null, half, end))

        val preview = splitCanvasLerpTranslations(start, end, 0.25f)
        assertEquals(SplitCanvasTranslation(-210f, 0f), splitCanvasOverlayTranslation("b", preview, start))

        val mixed =
            SplitGroup(
                SplitNode.Branch(
                    SplitOrientation.Vertical,
                    SplitNode.Pane("a"),
                    SplitNode.Branch(SplitOrientation.Horizontal, SplitNode.Pane("b"), SplitNode.Pane("c"), 0.5f),
                    0.5f,
                ),
            )
        val onC = canvas(mixed, "c", horizontalCanvas = true, verticalCanvas = false)!!
        val onMixedA = canvas(mixed, "a", horizontalCanvas = true, verticalCanvas = false)!!
        val staticBranch = onC.layout.branches.first { !it.canvas }
        val canvasBranch = onC.layout.branches.first { it.canvas }
        assertEquals("a", staticBranch.anchorTabId)
        assertEquals("b", canvasBranch.anchorTabId)
        assertEquals(SplitDividerEdge.Left, canvasBranch.canvasSliverEdge)
        val canvasBranchOnA = onMixedA.layout.branches.first { it.canvas }
        assertEquals(SplitDividerEdge.Right, canvasBranchOnA.canvasSliverEdge)
        assertEquals(
            SplitCanvasTranslation(-840f, 0f),
            splitCanvasOverlayTranslation(canvasBranch.anchorTabId, onC.translations, onMixedA.translations),
        )
    }

    @Test
    fun `GIVEN a narrow phone canvas seam WHEN the handle is placed THEN its larger active target balances the sliver`() {
        val density = 2f
        val group = SplitGroup(listOf("a", "b"), SplitOrientation.Horizontal)
        val onA = splitCanvasLayout(group, "a", 0, 0, 720, 1280, 16, 40, horizontalCanvas = true)!!
        val rightBranch = onA.layout.branches.single()
        val rightPlacement =
            splitDividerHandlePlacement(
                gutter = rightBranch.gutter,
                density = density,
                verticalSplit = false,
                canvasSliverEdge = rightBranch.canvasSliverEdge,
            )
        val rightSliver = onA.slivers.single()
        assertEquals(SplitDividerEdge.Right, rightPlacement.canvasSliverEdge)
        assertEquals(SplitCanvasSliverEdge.Right, rightSliver.edge)
        // 72 dp along the seam, 64 dp across (56 dp focused side + 8 dp sliver-side tolerance).
        assertEquals(128, rightPlacement.activeBounds.width)
        assertEquals(144, rightPlacement.activeBounds.height)
        val rightSeam = rightBranch.gutter.left + rightBranch.gutter.width / 2f
        assertEquals(112f, rightSeam - rightPlacement.activeBounds.left, 1f)
        assertEquals(16f, rightPlacement.activeBounds.left + rightPlacement.activeBounds.width - rightSeam, 1f)
        // The handle overlaps only the near 8 dp of the sliver, leaving most of it for sliver taps/pan.
        val rightOverlap = rightPlacement.activeBounds.left + rightPlacement.activeBounds.width - rightSliver.bounds.left
        assertTrue("right overlap $rightOverlap", rightOverlap <= 16)
        assertTrue("sliver left $rightSliver", rightSliver.bounds.width - rightOverlap >= 24)
        assertEquals(
            rightSeam,
            rightPlacement.bounds.left + rightPlacement.seamOffsetPx,
            0.01f,
        )

        val onB = splitCanvasLayout(group, "b", 0, 0, 720, 1280, 16, 40, horizontalCanvas = true)!!
        val leftBranch = onB.layout.branches.single()
        val leftPlacement =
            splitDividerHandlePlacement(
                gutter = leftBranch.gutter,
                density = density,
                verticalSplit = false,
                canvasSliverEdge = leftBranch.canvasSliverEdge,
            )
        val leftSliver = onB.slivers.single()
        assertEquals(SplitDividerEdge.Left, leftPlacement.canvasSliverEdge)
        assertEquals(SplitCanvasSliverEdge.Left, leftSliver.edge)
        val leftSeam = leftBranch.gutter.left + leftBranch.gutter.width / 2f
        assertEquals(128, leftPlacement.activeBounds.width)
        assertEquals(144, leftPlacement.activeBounds.height)
        assertEquals(16f, leftSeam - leftPlacement.activeBounds.left, 1f)
        assertEquals(112f, leftPlacement.activeBounds.left + leftPlacement.activeBounds.width - leftSeam, 1f)
        val leftSliverEnd = leftSliver.bounds.left + leftSliver.bounds.width
        val leftOverlap = leftSliverEnd - leftPlacement.activeBounds.left
        assertTrue("left overlap $leftOverlap", leftOverlap <= 16)
        assertTrue("sliver left $leftSliver", leftSliver.bounds.width - leftOverlap >= 24)

        val verticalGroup = SplitGroup(listOf("a", "b"), SplitOrientation.Vertical)
        val vertical = splitCanvasLayout(verticalGroup, "a", 0, 0, 720, 1280, 16, 40, horizontalCanvas = false, verticalCanvas = true)!!
        val verticalBranch = vertical.layout.branches.single()
        val verticalPlacement =
            splitDividerHandlePlacement(
                gutter = verticalBranch.gutter,
                density = density,
                verticalSplit = true,
                canvasSliverEdge = verticalBranch.canvasSliverEdge,
            )
        val bottomSliver = vertical.slivers.single()
        assertEquals(SplitDividerEdge.Right, verticalPlacement.canvasSliverEdge)
        assertEquals(144, verticalPlacement.activeBounds.width)
        assertEquals(128, verticalPlacement.activeBounds.height)
        val bottomSeam = verticalBranch.gutter.top + verticalBranch.gutter.height / 2f
        assertEquals(112f, bottomSeam - verticalPlacement.activeBounds.top, 1f)
        val bottomOverlap = verticalPlacement.activeBounds.top + verticalPlacement.activeBounds.height - bottomSliver.bounds.top
        assertTrue("bottom overlap $bottomOverlap", bottomOverlap <= 16)
        assertTrue(bottomSliver.bounds.height - bottomOverlap >= 24)
    }

    @Test
    fun `GIVEN a vertical canvas and a floating bottom toolbar THEN the canvas fills the whole area and the sliver dims behind the pill`() {
        val group = SplitGroup(listOf("a", "b"), SplitOrientation.Vertical)
        val areaHeight = 800
        val toolbar =
            splitToolbarGeometry(
                SplitToolbarPosition.Bottom,
                topToolbarHeight = 0,
                bottomToolbarHeight = 120,
                translationY = 0f,
            )
        val layout =
            splitCanvasLayout(
                group = group,
                focusedTabId = "a",
                areaLeft = 0,
                areaTop = 0,
                areaWidth = 1000,
                areaHeight = areaHeight,
                gutterWidth = 16,
                headerHeight = 40,
                horizontalCanvas = false,
                verticalCanvas = true,
            )!!
        // The bottom toolbar is a floating pill over the panes: no bottom band is reserved, so the
        // focused pane, bottom sliver and its dimming cover the full area behind the pill and there
        // is no dead band left when the toolbar translates hidden on scroll.
        assertEquals(areaHeight, layout.layout.area.top + layout.layout.area.height)
        val focusedPane = layout.layout.panes[0].card
        val sliver = layout.slivers.single()
        assertEquals(SplitCanvasSliverEdge.Bottom, sliver.edge)
        assertEquals(focusedPane.top + focusedPane.height, sliver.bounds.top)
        assertEquals(areaHeight, sliver.bounds.top + sliver.bounds.height)
        assertTrue("the sliver overlaps the floating toolbar band", sliver.bounds.top < areaHeight - 0 && areaHeight - sliver.bounds.top > 0)
        assertTrue(
            "the sliver darkening reaches into the toolbar pill band (${toolbar.bottomToolbarHeight}px)",
            sliver.bounds.top + sliver.bounds.height == areaHeight && sliver.bounds.top >= areaHeight - toolbar.bottomToolbarHeight,
        )
        // When the bottom toolbar hides on scroll its geometry keeps the panes at full bounds.
        val hidden = toolbar.copy(translationY = toolbar.bottomToolbarHeight.toFloat())
        assertEquals(0f, hidden.cardTranslationY, 0.001f)
        assertEquals(areaHeight, layout.layout.area.top + layout.layout.area.height)
    }

    @Test
    fun `GIVEN a mixed tree WHEN a static vertical branch divider drags outward THEN it uses normal resize and threshold geometry`() {
        val root =
            SplitGroup(
                SplitNode.Branch(
                    SplitOrientation.Vertical,
                    SplitNode.Pane("a"),
                    SplitNode.Branch(SplitOrientation.Horizontal, SplitNode.Pane("b"), SplitNode.Pane("c"), 0.5f),
                    0.5f,
                ),
            )
        val rootLayout = canvas(root, "a", horizontalCanvas = true, verticalCanvas = false)!!
        val rootStaticIndex = rootLayout.layout.branches.indexOfFirst { it.orientation == SplitOrientation.Vertical }
        val rootGeometry = splitDividerDragGeometryFor(root, rootLayout.layout, rootStaticIndex, dividerThickness = 16, minSizePx = 220)!!
        assertNull(rootGeometry.canvasEdge)
        assertEquals(0f, rootGeometry.canvasEdgeDistancePx, 0.001f)
        val usable = rootGeometry.areaWidth - rootGeometry.gutterWidth
        fun centreFor(ratio: Float): Float = rootGeometry.areaStart + rootGeometry.gutterWidth / 2f + ratio * usable
        assertTrue("the root vertical branch is static", !rootLayout.layout.branches[rootStaticIndex].canvas)

        val rootDrag = canvasDrag(rootGeometry)
        val sized = rootDrag.update(centreFor(0.2f))
        assertEquals(0.2f, sized.ratio, 0.001f)
        assertNull("a normal branch does not arm the canvas edge zone", sized.enteredEdge)
        val settled = rootDrag.release(centreFor(0.2f)) as SplitDividerRelease.Settle
        assertEquals(220f / usable, settled.ratio, 0.001f)
        val nearEdge = rootDrag.update(centreFor(0.16f))
        assertEquals(0.16f, nearEdge.ratio, 0.001f)
        assertNull(nearEdge.enteredEdge)
        assertTrue(rootDrag.release(centreFor(0.16f)) is SplitDividerRelease.Settle)
        val edge = rootDrag.update(centreFor(0.14f))
        assertEquals(SplitDividerEdge.Left, edge.enteredEdge)
        assertEquals(SplitDividerRelease.Dissolve, rootDrag.release(centreFor(0.14f)))

        val nested =
            SplitGroup(
                SplitNode.Branch(
                    SplitOrientation.Horizontal,
                    SplitNode.Pane("a"),
                    SplitNode.Branch(SplitOrientation.Vertical, SplitNode.Pane("b"), SplitNode.Pane("c"), 0.5f),
                    0.5f,
                ),
            )
        val nestedLayout = canvas(nested, "b", horizontalCanvas = true, verticalCanvas = false)!!
        val (rootCanvasBranch, nestedStaticBranch) =
            nestedLayout.layout.branches.partition { it.canvas }.let { (canvasBranches, staticBranches) ->
                canvasBranches.single() to staticBranches.single()
            }
        assertTrue(rootCanvasBranch.canvas)
        assertTrue(!nestedStaticBranch.canvas)
        val nestedIndex = nestedLayout.layout.branches.indexOf(nestedStaticBranch)
        val nestedGeometry = splitDividerDragGeometryFor(nested, nestedLayout.layout, nestedIndex, dividerThickness = 16, minSizePx = 220)!!
        assertNull(nestedGeometry.canvasEdge)
        assertEquals(0f, nestedGeometry.canvasEdgeDistancePx, 0.001f)
        val nestedUsable = nestedGeometry.areaWidth - nestedGeometry.gutterWidth
        val nestedCentre = nestedGeometry.areaStart + nestedGeometry.gutterWidth / 2f + 0.2f * nestedUsable
        val nestedDrag = canvasDrag(nestedGeometry)
        assertEquals(0.2f, nestedDrag.update(nestedCentre).ratio, 0.001f)
        assertNull(nestedDrag.update(nestedCentre).enteredEdge)
        assertTrue(nestedDrag.release(nestedCentre) is SplitDividerRelease.Settle)
    }
}
