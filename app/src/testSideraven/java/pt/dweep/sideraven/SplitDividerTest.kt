/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.view.HapticFeedbackConstants
import androidx.test.ext.junit.runners.AndroidJUnit4
import mozilla.components.browser.state.state.BrowserState
import mozilla.components.browser.state.state.createTab
import mozilla.components.browser.state.store.BrowserStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.roundToInt

/**
 * Stage D: the Split View divider handle, its drag math, release and edge rules, drag tick cadence
 * and haptic constants, TalkBack resize steps, handle target geometry and the long-press menu actions.
 */
@RunWith(AndroidJUnit4::class)
class SplitDividerTest {
    @Before
    fun setUp() {
        SplitView.attach(SplitGroupStore(InMemorySettingsBackend()))
    }

    @After
    fun tearDown() {
        SplitView.dissolve()
    }

    private fun xForRatio(
        ratio: Float,
        areaWidth: Int = 1000,
        gutterWidth: Int = 16,
    ): Float = ratio * (areaWidth - gutterWidth) + gutterWidth / 2f

    @Test
    fun `GIVEN a gutter WHEN the handle is at a point THEN the ratio follows the handle centre`() {
        assertEquals(0.5f, splitDividerRatio(500f, 1000, 16), 0.001f)
        assertEquals(0.6f, splitDividerRatio(598.4f, 1000, 16), 0.001f)
        assertEquals(0.25f, splitDividerRatio(254f, 1000, 16), 0.001f)
        assertEquals(0.5f, splitDividerRatio(500f, 16, 16), 0.001f)
    }

    @Test
    fun `WHEN the handle is dragged beyond the edges THEN the ratio clamps to the drag range`() {
        assertEquals(SPLIT_DIVIDER_DRAG_MIN_RATIO, splitDividerDragRatio(-200f, 1000, 16), 0.001f)
        assertEquals(SPLIT_DIVIDER_DRAG_MIN_RATIO, splitDividerDragRatio(10f, 1000, 16), 0.001f)
        assertEquals(SPLIT_DIVIDER_DRAG_MAX_RATIO, splitDividerDragRatio(1200f, 1000, 16), 0.001f)
        assertEquals(0.5f, splitDividerDragRatio(500f, 1000, 16), 0.001f)
    }

    @Test
    fun `WHEN the handle is released in the middle THEN the split settles at the released ratio`() {
        val settled = splitDividerRelease(xForRatio(0.6f), 1000, 16) as SplitDividerRelease.Settle
        assertEquals(0.6f, settled.ratio, 0.001f)

        val low = splitDividerRelease(xForRatio(0.151f), 1000, 16) as SplitDividerRelease.Settle
        assertEquals(0.151f, low.ratio, 0.001f)

        val high = splitDividerRelease(xForRatio(0.849f), 1000, 16) as SplitDividerRelease.Settle
        assertEquals(0.849f, high.ratio, 0.001f)
    }

    @Test
    fun `WHEN the handle is released at or beyond the edge thresholds THEN the split dissolves`() {
        assertEquals(SplitDividerRelease.Dissolve, splitDividerRelease(xForRatio(0.149f), 1000, 16))
        assertEquals(SplitDividerRelease.Dissolve, splitDividerRelease(xForRatio(0.12f), 1000, 16))
        assertEquals(SplitDividerRelease.Dissolve, splitDividerRelease(xForRatio(0f), 1000, 16))
        assertEquals(SplitDividerRelease.Dissolve, splitDividerRelease(xForRatio(0.851f), 1000, 16))
        assertEquals(SplitDividerRelease.Dissolve, splitDividerRelease(xForRatio(0.88f), 1000, 16))
        assertEquals(SplitDividerRelease.Dissolve, splitDividerRelease(xForRatio(1f), 1000, 16))

        assertEquals(SplitDividerEdge.Left, splitDividerDissolveEdge(SPLIT_DIVIDER_MIN_RATIO))
        assertEquals(SplitDividerEdge.Right, splitDividerDissolveEdge(SPLIT_DIVIDER_MAX_RATIO))
        assertNull(splitDividerDissolveEdge(0.5f))
    }

    @Test
    fun `WHEN a drag moves through the range THEN it ticks about every five percent and not on smaller moves`() {
        val drag = SplitDividerDrag(startCentreX = 500f, areaWidth = 1000, gutterWidth = 16)

        assertFalse(drag.update(xForRatio(0.5f)).tick)
        assertFalse(drag.update(xForRatio(0.47f)).tick)
        assertTrue(drag.update(xForRatio(0.44f)).tick)
        assertFalse(drag.update(xForRatio(0.42f)).tick)
        assertTrue(drag.update(xForRatio(0.38f)).tick)
        assertFalse(drag.update(xForRatio(0.36f)).tick)
        assertTrue(drag.update(xForRatio(0.6f)).tick)
        assertFalse(drag.update(xForRatio(0.62f)).tick)
        assertTrue(drag.update(xForRatio(0.68f)).tick)
    }

    @Test
    fun `WHEN a drag enters the dissolve zone THEN it reports the edge once, as the end tick, and not on every move`() {
        val drag = SplitDividerDrag(startCentreX = 500f, areaWidth = 1000, gutterWidth = 16)

        assertNull(drag.update(500f).enteredEdge)
        assertNull(drag.update(400f).enteredEdge)
        val entered = drag.update(xForRatio(0.14f))
        assertEquals(SplitDividerEdge.Left, entered.enteredEdge)
        assertFalse(entered.tick)
        assertNull(drag.update(xForRatio(0.13f)).enteredEdge)
        assertNull(drag.update(xForRatio(0.12f)).enteredEdge)
        assertNull(drag.update(xForRatio(0.3f)).enteredEdge)
        val enteredRight = drag.update(xForRatio(0.86f))
        assertEquals(SplitDividerEdge.Right, enteredRight.enteredEdge)
        assertFalse(enteredRight.tick)
        assertNull(drag.update(xForRatio(0.87f)).enteredEdge)
    }

    @Test
    fun `THEN the divider haptic constants follow the SDK level`() {
        assertEquals(
            HapticFeedbackConstants.SEGMENT_TICK,
            sideravenHapticConstant(SplitDividerHaptic.DragTick.toSideravenHaptic(), sdkInt = 34),
        )
        assertEquals(
            HapticFeedbackConstants.CLOCK_TICK,
            sideravenHapticConstant(SplitDividerHaptic.DragTick.toSideravenHaptic(), sdkInt = 33),
        )
        assertEquals(
            HapticFeedbackConstants.GESTURE_THRESHOLD_DEACTIVATE,
            sideravenHapticConstant(SplitDividerHaptic.EdgeThreshold.toSideravenHaptic(), sdkInt = 34),
        )
        assertEquals(
            HapticFeedbackConstants.CONFIRM,
            sideravenHapticConstant(SplitDividerHaptic.EdgeThreshold.toSideravenHaptic(), sdkInt = 33),
        )
        assertEquals(
            HapticFeedbackConstants.LONG_PRESS,
            sideravenHapticConstant(SplitDividerHaptic.EdgeThreshold.toSideravenHaptic(), sdkInt = 29),
        )
        assertEquals(
            HapticFeedbackConstants.CONFIRM,
            sideravenHapticConstant(SplitDividerHaptic.LongPress.toSideravenHaptic(), sdkInt = 30),
        )
        assertEquals(
            HapticFeedbackConstants.CONFIRM,
            sideravenHapticConstant(SplitDividerHaptic.LongPress.toSideravenHaptic(), sdkInt = 33),
        )
        assertEquals(
            HapticFeedbackConstants.LONG_PRESS,
            sideravenHapticConstant(SplitDividerHaptic.LongPress.toSideravenHaptic(), sdkInt = 29),
        )
    }

    @Test
    fun `WHEN a drag moves past the drag range THEN the ratio stops at the drag clamp and the edge stays ticked once`() {
        val drag = SplitDividerDrag(startCentreX = 500f, areaWidth = 1000, gutterWidth = 16)

        val left = drag.update(-500f)
        assertEquals(SPLIT_DIVIDER_DRAG_MIN_RATIO, left.ratio, 0.0001f)
        assertEquals(SplitDividerEdge.Left, left.enteredEdge)
        assertNull(drag.update(-800f).enteredEdge)

        val right = drag.update(2000f)
        assertEquals(SPLIT_DIVIDER_DRAG_MAX_RATIO, right.ratio, 0.0001f)
        assertEquals(SplitDividerEdge.Right, right.enteredEdge)
        assertNull(drag.update(2400f).enteredEdge)
    }

    @Test
    fun `WHEN a drag is released THEN it dissolves at an edge and otherwise settles`() {
        val drag = SplitDividerDrag(startCentreX = 500f, areaWidth = 1000, gutterWidth = 16)

        drag.update(xForRatio(0.13f))
        assertEquals(SplitDividerRelease.Dissolve, drag.release(xForRatio(0.13f)))

        drag.update(xForRatio(0.4f))
        val settled = drag.release(xForRatio(0.4f)) as SplitDividerRelease.Settle
        assertEquals(0.4f, settled.ratio, 0.001f)
    }

    @Test
    fun `GIVEN a min pane size WHEN a two-pane drag goes to an outer edge THEN the edge zone is reachable and release dissolves while settle clamps to min`() {
        val areaWidth = 1000
        val gutterWidth = 16
        val usable = areaWidth - gutterWidth
        val minFraction = 260f / usable
        val drag =
            SplitDividerDrag(
                startCentreX = xForRatio(0.5f, areaWidth, gutterWidth),
                areaWidth = areaWidth,
                gutterWidth = gutterWidth,
                boundaryCount = 1,
                ratios = listOf(0.5f),
                minPaneMainSize = 260,
            )

        val left = drag.update(-100f)
        assertEquals(SPLIT_DIVIDER_DRAG_MIN_RATIO, left.ratio, 0.001f)
        assertEquals(SplitDividerEdge.Left, left.enteredEdge)
        assertNull(drag.update(-200f).enteredEdge)
        assertEquals(SplitDividerRelease.Dissolve, drag.release(-100f))

        val right = drag.update(1200f)
        assertEquals(SPLIT_DIVIDER_DRAG_MAX_RATIO, right.ratio, 0.001f)
        assertEquals(SplitDividerEdge.Right, right.enteredEdge)
        assertEquals(SplitDividerRelease.Dissolve, drag.release(1200f))

        drag.update(xForRatio(0.20f, areaWidth, gutterWidth))
        val low = drag.release(xForRatio(0.20f, areaWidth, gutterWidth)) as SplitDividerRelease.Settle
        assertEquals(minFraction, low.ratio, 0.0001f)
        val high = drag.release(xForRatio(0.80f, areaWidth, gutterWidth)) as SplitDividerRelease.Settle
        assertEquals(1f - minFraction, high.ratio, 0.0001f)
        val middle = drag.release(xForRatio(0.5f, areaWidth, gutterWidth)) as SplitDividerRelease.Settle
        assertEquals(0.5f, middle.ratio, 0.001f)
    }

    @Test
    fun `GIVEN three panes and a min size WHEN a boundary drags to its outer edge THEN it dissolves while inner directions clamp to the min`() {
        val usable = 1000 - 2 * 16
        val minFraction = 220f / usable
        val ratios = equalSplitRatios(3)
        fun xForBoundary(
            ratio: Float,
            boundary: Int,
        ) = ratio * usable + boundary * 16 + 8f
        val drag0 =
            SplitDividerDrag(
                startCentreX = xForBoundary(ratios[0], 0),
                areaWidth = 1000,
                gutterWidth = 16,
                boundaryIndex = 0,
                boundaryCount = 2,
                ratios = ratios,
                minPaneMainSize = 220,
            )
        val drag1 =
            SplitDividerDrag(
                startCentreX = xForBoundary(ratios[1], 1),
                areaWidth = 1000,
                gutterWidth = 16,
                boundaryIndex = 1,
                boundaryCount = 2,
                ratios = ratios,
                minPaneMainSize = 220,
            )

        val left = drag0.update(-100f)
        assertEquals(SPLIT_DIVIDER_DRAG_MIN_RATIO, left.ratio, 0.001f)
        assertEquals(SplitDividerEdge.Left, left.enteredEdge)
        assertEquals(SplitDividerRelease.Dissolve, drag0.release(-100f))

        val lowSettle = drag0.release(xForBoundary(0.18f, 0)) as SplitDividerRelease.Settle
        assertEquals(minFraction, lowSettle.ratio, 0.0001f)
        val innerHigh = drag0.update(xForBoundary(1f, 0))
        assertNull(innerHigh.enteredEdge)
        assertEquals(2f / 3f - minFraction, innerHigh.ratio, 0.001f)
        val innerHighSettle = drag0.release(xForBoundary(1f, 0)) as SplitDividerRelease.Settle
        assertEquals(2f / 3f - minFraction, innerHighSettle.ratio, 0.001f)

        val right = drag1.update(1100f)
        assertEquals(SPLIT_DIVIDER_DRAG_MAX_RATIO, right.ratio, 0.001f)
        assertEquals(SplitDividerEdge.Right, right.enteredEdge)
        assertEquals(SplitDividerRelease.Dissolve, drag1.release(1100f))

        val highSettle = drag1.release(xForBoundary(0.80f, 1)) as SplitDividerRelease.Settle
        assertEquals(1f - minFraction, highSettle.ratio, 0.0001f)
        val innerLow = drag1.update(xForBoundary(0.50f, 1))
        assertNull(innerLow.enteredEdge)
        assertEquals(1f / 3f + minFraction, innerLow.ratio, 0.001f)
        val innerLowSettle = drag1.release(xForBoundary(0.50f, 1)) as SplitDividerRelease.Settle
        assertEquals(1f / 3f + minFraction, innerLowSettle.ratio, 0.001f)
    }

    @Test
    fun `GIVEN three panes WHEN the first boundary drags past the right threshold THEN that is not an outer edge and settle keeps the drag-clamped ratio`() {
        val usable = 1000 - 2 * 16
        val xForRatio = 0.88f * usable + 8f
        val drag =
            SplitDividerDrag(
                startCentreX = 0.5f * usable + 8f,
                areaWidth = 1000,
                gutterWidth = 16,
                boundaryIndex = 0,
                boundaryCount = 2,
                ratios = listOf(0.5f, 0.99f),
                minPaneMainSize = 10,
            )

        val update = drag.update(xForRatio)

        assertEquals(0.88f, update.ratio, 0.001f)
        assertNull(update.enteredEdge)
        val settled = drag.release(xForRatio) as SplitDividerRelease.Settle
        assertEquals(0.88f, settled.ratio, 0.001f)
    }

    @Test
    fun `WHEN TalkBack resizing changes a boundary THEN it uses the persisted ratios, keeps siblings and clamps to the min`() {
        val ratios = listOf(0.25f, 0.75f)

        val firstRight = splitDividerResizedRatios(ratios, 0, SplitDividerResizeDirection.Right, 0.2f)!!
        val firstLeft = splitDividerResizedRatios(ratios, 0, SplitDividerResizeDirection.Left, 0.2f)!!
        val lastRight = splitDividerResizedRatios(ratios, 1, SplitDividerResizeDirection.Right, 0.2f)!!
        val lastLeft = splitDividerResizedRatios(ratios, 1, SplitDividerResizeDirection.Left, 0.2f)!!

        assertEquals(listOf(0.30f, 0.75f), firstRight)
        assertEquals(listOf(0.20f, 0.75f), firstLeft)
        assertEquals(listOf(0.25f, 0.80f), lastRight)
        assertEquals(listOf(0.25f, 0.70f), lastLeft)
        assertNull(splitDividerResizedRatios(ratios, 2, SplitDividerResizeDirection.Right, 0.2f))
    }

    @Test
    fun `WHEN the handle sits in the gutter THEN its invisible touch target is at least 44 dp square and centred on the gutter`() {
        val gutter = SplitPaneBounds(left = 492, top = 20, width = 16, height = 800)
        val density = 2f
        val touch = splitDividerHandleTouchBounds(gutter, density)
        val minimum = (44f * density).roundToInt()

        assertTrue(touch.width >= minimum)
        assertTrue(touch.height >= minimum)
        assertEquals(touch.width, touch.height)
        assertEquals(500f, touch.left + touch.width / 2f, 0.5f)
        assertEquals(420f, touch.top + touch.height / 2f, 0.5f)

        val grabber = splitDividerGrabberBounds(gutter, density)
        assertEquals(500f, grabber.left + grabber.width / 2f, 0.5f)
        assertEquals(420f, grabber.top + grabber.height / 2f, 0.5f)
        assertTrue("the grabber is a slim vertical pill on the gutter axis", grabber.height > grabber.width)
        assertTrue(grabber.width < touch.width)
        assertTrue(grabber.height < touch.height)
    }

    @Test
    fun `WHEN a non-canvas gutter is placed THEN the handle keeps the centred 48 dp square from splitDividerHandleTouchBounds`() {
        val gutter = SplitPaneBounds(left = 492, top = 20, width = 16, height = 800)
        val placement = splitDividerHandlePlacement(gutter, density = 2f)
        assertEquals(96, placement.activeBounds.width)
        assertEquals(96, placement.activeBounds.height)
        assertEquals(placement.bounds, placement.activeBounds)
        assertNull(placement.canvasSliverEdge)
    }

    @Test
    fun `WHEN the TalkBack resize actions are used THEN the ratio moves in steps and stays in the split range`() {
        assertEquals(0.45f, splitDividerResizedRatio(0.5f, SplitDividerResizeDirection.Left), 0.001f)
        assertEquals(0.55f, splitDividerResizedRatio(0.5f, SplitDividerResizeDirection.Right), 0.001f)
        assertEquals(
            SPLIT_DIVIDER_MIN_RATIO,
            splitDividerResizedRatio(SPLIT_DIVIDER_MIN_RATIO, SplitDividerResizeDirection.Left),
            0.001f,
        )
        assertEquals(SPLIT_DIVIDER_MIN_RATIO, splitDividerResizedRatio(0.17f, SplitDividerResizeDirection.Left), 0.001f)
        assertEquals(
            SPLIT_DIVIDER_MAX_RATIO,
            splitDividerResizedRatio(SPLIT_DIVIDER_MAX_RATIO, SplitDividerResizeDirection.Right),
            0.001f,
        )
        assertEquals(SPLIT_DIVIDER_MAX_RATIO, splitDividerResizedRatio(0.83f, SplitDividerResizeDirection.Right), 0.001f)
    }

    @Test
    fun `THEN the tablet horizontal divider menu lists Expand, Close, Adjust, Add pane and Canvas split`() {
        assertEquals(
            listOf(
                SplitDividerMenuAction.Expand,
                SplitDividerMenuAction.Close,
                SplitDividerMenuAction.Adjust,
                SplitDividerMenuAction.AddPane,
                SplitDividerMenuAction.CanvasSplit,
            ),
            splitDividerMenuItems(),
        )
        assertEquals(splitDividerMenuItems(2), splitDividerMenuItems())
        assertEquals(
            splitDividerMenuItems(paneCount = 2),
            splitDividerMenuItems(branchOrientation = SplitOrientation.Horizontal),
        )
    }

    @Test
    fun `GIVEN three panes THEN the divider menu shows Expand, Close and Adjust, hides Add pane and keeps Canvas split`() {
        assertEquals(
            listOf(
                SplitDividerMenuAction.Expand,
                SplitDividerMenuAction.Close,
                SplitDividerMenuAction.Adjust,
                SplitDividerMenuAction.CanvasSplit,
            ),
            splitDividerMenuItems(3),
        )
        assertEquals(
            listOf(SplitDividerMenuAction.Expand, SplitDividerMenuAction.Close, SplitDividerMenuAction.Adjust),
            splitDividerMenuItems(3, phone = true),
        )
    }

    @Test
    fun `THEN the divider menu orientation follows its seam - vertical pill for a horizontal split and horizontal row for a vertical split`() {
        assertEquals(SplitDividerMenuLayout.Vertical, splitDividerMenuLayout(SplitOrientation.Horizontal))
        assertEquals(SplitDividerMenuLayout.Horizontal, splitDividerMenuLayout(SplitOrientation.Vertical))
    }

    @Test
    fun `THEN the Canvas split toggle is hidden for phones on horizontal splits and shown on tablets and every vertical split`() {
        assertEquals(
            listOf(
                SplitDividerMenuAction.Expand,
                SplitDividerMenuAction.Close,
                SplitDividerMenuAction.Adjust,
                SplitDividerMenuAction.AddPane,
            ),
            splitDividerMenuItems(paneCount = 2, phone = true, branchOrientation = SplitOrientation.Horizontal),
        )
        assertEquals(
            listOf(
                SplitDividerMenuAction.Expand,
                SplitDividerMenuAction.Close,
                SplitDividerMenuAction.Adjust,
                SplitDividerMenuAction.AddPane,
                SplitDividerMenuAction.CanvasSplit,
            ),
            splitDividerMenuItems(paneCount = 2, phone = false, branchOrientation = SplitOrientation.Horizontal),
        )
        assertEquals(
            listOf(
                SplitDividerMenuAction.Expand,
                SplitDividerMenuAction.Close,
                SplitDividerMenuAction.Adjust,
                SplitDividerMenuAction.AddPane,
                SplitDividerMenuAction.CanvasSplit,
            ),
            splitDividerMenuItems(paneCount = 2, phone = false, branchOrientation = SplitOrientation.Vertical),
        )
        assertEquals(
            listOf(
                SplitDividerMenuAction.Expand,
                SplitDividerMenuAction.Close,
                SplitDividerMenuAction.Adjust,
                SplitDividerMenuAction.AddPane,
                SplitDividerMenuAction.CanvasSplit,
            ),
            splitDividerMenuItems(paneCount = 2, phone = true, branchOrientation = SplitOrientation.Vertical),
        )
    }

    @Test
    fun `WHEN Canvas split is chosen THEN the command flips the setting for that branch orientation`() {
        assertEquals(
            SplitDividerMenuCommand.ToggleCanvas(SplitOrientation.Horizontal, true),
            splitDividerMenuCommand(
                SplitDividerMenuAction.CanvasSplit,
                listOf("a", "b"),
                "a",
                phone = false,
                branchOrientation = SplitOrientation.Horizontal,
                canvasOn = false,
            ),
        )
        assertEquals(
            SplitDividerMenuCommand.ToggleCanvas(SplitOrientation.Horizontal, false),
            splitDividerMenuCommand(
                SplitDividerMenuAction.CanvasSplit,
                listOf("a", "b"),
                "a",
                phone = false,
                branchOrientation = SplitOrientation.Horizontal,
                canvasOn = true,
            ),
        )
        assertEquals(
            SplitDividerMenuCommand.ToggleCanvas(SplitOrientation.Vertical, true),
            splitDividerMenuCommand(
                SplitDividerMenuAction.CanvasSplit,
                listOf("a", "b"),
                "a",
                phone = true,
                branchOrientation = SplitOrientation.Vertical,
                canvasOn = false,
            ),
        )
        assertEquals(
            SplitDividerMenuCommand.ToggleCanvas(SplitOrientation.Vertical, false),
            splitDividerMenuCommand(
                SplitDividerMenuAction.CanvasSplit,
                listOf("a", "b"),
                "a",
                phone = false,
                branchOrientation = SplitOrientation.Vertical,
                canvasOn = true,
            ),
        )
        assertEquals(
            SplitDividerMenuCommand.None,
            splitDividerMenuCommand(
                SplitDividerMenuAction.CanvasSplit,
                listOf("a", "b"),
                "a",
                phone = true,
                branchOrientation = SplitOrientation.Horizontal,
                canvasOn = false,
            ),
        )
    }

    @Test
    fun `THEN the divider menu popup centres on the handle, opens below when there is room and above when there is not`() {
        val below =
            splitDividerMenuPlacement(
                anchorLeft = 600,
                anchorTop = 300,
                anchorWidth = 48,
                anchorHeight = 48,
                menuWidth = 52,
                menuHeight = 200,
                frameLeft = 0,
                frameTop = 0,
                frameRight = 1280,
                frameBottom = 800,
                marginPx = 8,
                gapPx = 0,
            )
        assertEquals(SplitDividerMenuPlacement(x = 598, y = 348), below)

        val above =
            splitDividerMenuPlacement(
                anchorLeft = 600,
                anchorTop = 700,
                anchorWidth = 48,
                anchorHeight = 48,
                menuWidth = 52,
                menuHeight = 200,
                frameLeft = 0,
                frameTop = 0,
                frameRight = 1280,
                frameBottom = 800,
                marginPx = 8,
                gapPx = 0,
            )
        assertEquals(SplitDividerMenuPlacement(x = 598, y = 500), above)
    }

    @Test
    fun `THEN a wide horizontal divider menu clamps fully inside the window near either side`() {
        val left =
            splitDividerMenuPlacement(
                anchorLeft = 0,
                anchorTop = 200,
                anchorWidth = 48,
                anchorHeight = 48,
                menuWidth = 228,
                menuHeight = 52,
                frameLeft = 0,
                frameTop = 0,
                frameRight = 360,
                frameBottom = 800,
                marginPx = 8,
                gapPx = 0,
            )
        assertEquals(SplitDividerMenuPlacement(x = 8, y = 248), left)

        val right =
            splitDividerMenuPlacement(
                anchorLeft = 312,
                anchorTop = 200,
                anchorWidth = 48,
                anchorHeight = 48,
                menuWidth = 228,
                menuHeight = 52,
                frameLeft = 0,
                frameTop = 0,
                frameRight = 360,
                frameBottom = 800,
                marginPx = 8,
                gapPx = 0,
            )
        assertEquals(SplitDividerMenuPlacement(x = 124, y = 248), right)

        val bottom =
            splitDividerMenuPlacement(
                anchorLeft = 156,
                anchorTop = 720,
                anchorWidth = 48,
                anchorHeight = 48,
                menuWidth = 228,
                menuHeight = 52,
                frameLeft = 0,
                frameTop = 0,
                frameRight = 360,
                frameBottom = 800,
                marginPx = 8,
                gapPx = 0,
            )
        assertEquals(SplitDividerMenuPlacement(x = 66, y = 668), bottom)
    }

    @Test
    fun `WHEN Add pane is chosen THEN it is offered only below three panes`() {
        assertEquals(
            SplitDividerMenuCommand.AddPane,
            splitDividerMenuCommand(SplitDividerMenuAction.AddPane, listOf("a", "b"), "a"),
        )
        assertEquals(
            SplitDividerMenuCommand.None,
            splitDividerMenuCommand(SplitDividerMenuAction.AddPane, listOf("a", "b", "c"), "a"),
        )
    }

    @Test
    fun `WHEN Adjust is chosen THEN it opens the overlay for the focused pane with two or three panes`() {
        assertEquals(
            SplitDividerMenuCommand.Adjust,
            splitDividerMenuCommand(SplitDividerMenuAction.Adjust, listOf("a", "b"), "a"),
        )
        assertEquals(
            SplitDividerMenuCommand.Adjust,
            splitDividerMenuCommand(SplitDividerMenuAction.Adjust, listOf("a", "b", "c"), "b"),
        )
        assertEquals(
            SplitDividerMenuCommand.None,
            splitDividerMenuCommand(SplitDividerMenuAction.Adjust, listOf("a", "b", "c"), "outside"),
        )
        assertEquals(
            SplitDividerMenuCommand.None,
            splitDividerMenuCommand(SplitDividerMenuAction.Adjust, listOf("a", "b", "c"), null),
        )
    }

    @Test
    fun `GIVEN a new pane candidate list THEN it keeps same-Space non-private tabs outside the group`() {
        val tabs =
            listOf(
                createTab("https://a.example", id = "a", title = "A"),
                createTab("https://b.example", id = "b", title = "B"),
                createTab("https://c.example", id = "c", title = "C"),
                createTab("https://other.example", id = "d", title = "D"),
                createTab("https://private.example", id = "p", title = "P", private = true),
                createTab("about:home", id = "home", title = "Home"),
            )
        val spaceOf = mapOf("a" to "s1", "b" to "s1", "c" to "s1", "d" to "s2")

        val candidates =
            splitAddPaneCandidates(tabs, listOf("a", "b")) { id -> spaceOf[id] ?: "s1" }

        assertEquals(listOf("c"), candidates.map { it.id })
        assertEquals(
            emptyList<String>(),
            splitAddPaneCandidates(tabs, listOf("a", "b"), excludedTabIds = setOf("c")) { id -> spaceOf[id] ?: "s1" }.map { it.id },
        )
        assertEquals(emptyList<String>(), splitAddPaneCandidates(tabs, listOf("a", "b", "c")) { id -> spaceOf[id] ?: "s1" }.map { it.id })
    }

    @Test
    fun `GIVEN private panes THEN Add pane only offers other private tabs in the group's mode`() {
        val tabs =
            listOf(
                createTab("https://a.example", id = "a", private = true),
                createTab("https://b.example", id = "b", private = true),
                createTab("https://c.example", id = "c", private = true),
                createTab("https://normal.example", id = "n"),
            )

        val candidates = splitAddPaneCandidates(tabs, listOf("a", "b")) { null }

        assertEquals(listOf("c"), candidates.map { it.id })
    }

    @Test
    fun `WHEN Expand is chosen THEN the command dissolves the split keeping both tabs`() {
        SplitView.start("a", "b")

        assertEquals(
            SplitDividerMenuCommand.Dissolve,
            splitDividerMenuCommand(SplitDividerMenuAction.Expand, SplitView.group.value!!.paneIds, "a"),
        )
        assertEquals(
            SplitDividerMenuCommand.Dissolve,
            splitDividerMenuCommand(SplitDividerMenuAction.Expand, SplitView.group.value!!.paneIds, "b"),
        )
    }

    @Test
    fun `WHEN Close is chosen THEN the command closes the focused pane's tab`() {
        assertEquals(
            SplitDividerMenuCommand.CloseTab("a"),
            splitDividerMenuCommand(SplitDividerMenuAction.Close, listOf("a", "b"), "a"),
        )
        assertEquals(
            SplitDividerMenuCommand.CloseTab("b"),
            splitDividerMenuCommand(SplitDividerMenuAction.Close, listOf("a", "b"), "b"),
        )
        assertEquals(
            SplitDividerMenuCommand.None,
            splitDividerMenuCommand(SplitDividerMenuAction.Close, listOf("a", "b"), "c"),
        )
        assertEquals(
            SplitDividerMenuCommand.None,
            splitDividerMenuCommand(SplitDividerMenuAction.Close, listOf("a", "b"), null),
        )
    }

    @Test
    fun `WHEN a handle touch moves past slop THEN it classifies as a drag and long press does not fire`() {
        val tracker = SplitDividerPressTracker(slop = 10f, longPressTimeout = 500L)

        assertEquals(SplitDividerPressState.Pressed, tracker.down(100f, 100f, 0L))
        assertEquals(SplitDividerPressState.Pressed, tracker.move(104f, 103f, 100L))
        assertEquals(SplitDividerPressState.Dragging, tracker.move(111f, 100f, 150L))
        assertEquals(SplitDividerPressState.Dragging, tracker.timeout(1_000L))
    }

    @Test
    fun `WHEN a handle touch rests past long press timeout THEN it classifies as long press and a later move does not drag`() {
        val tracker = SplitDividerPressTracker(slop = 10f, longPressTimeout = 500L)

        tracker.down(100f, 100f, 0L)
        assertEquals(SplitDividerPressState.Pressed, tracker.timeout(499L))
        assertEquals(SplitDividerPressState.LongPressed, tracker.timeout(500L))
        assertEquals(SplitDividerPressState.LongPressed, tracker.move(150f, 100f, 600L))
    }

    @Test
    fun `WHEN the handle gesture is released or cancelled THEN the tracker returns idle`() {
        val tracker = SplitDividerPressTracker(slop = 10f, longPressTimeout = 500L)

        tracker.down(100f, 100f, 0L)
        assertEquals(SplitDividerPressState.Pressed, tracker.up())
        assertEquals(SplitDividerPressState.Idle, tracker.state)

        tracker.down(100f, 100f, 0L)
        assertEquals(SplitDividerPressState.Pressed, tracker.cancel())
        assertEquals(SplitDividerPressState.Idle, tracker.state)
    }

    @Test
    fun `GIVEN flat uneven ratios WHEN TalkBack resizes one boundary THEN only adjacent shares move`() {
        val ratios = listOf(0.25f, 0.7f)
        val firstRight = splitDividerResizedRatios(ratios, 0, SplitDividerResizeDirection.Right, 0.01f)!!
        val lastLeft = splitDividerResizedRatios(ratios, 1, SplitDividerResizeDirection.Left, 0.01f)!!

        assertEquals(listOf(0.30f, 0.70f), firstRight)
        val firstShares = SplitGroup(linearSplitTree(listOf("a", "b", "c"), SplitOrientation.Horizontal, firstRight)).areaFractions()
        assertEquals(0.30f, firstShares.getValue("a"), 0.001f)
        assertEquals(0.40f, firstShares.getValue("b"), 0.001f)
        assertEquals(0.30f, firstShares.getValue("c"), 0.001f)

        assertEquals(listOf(0.25f, 0.65f), lastLeft)
        val secondShares = SplitGroup(linearSplitTree(listOf("a", "b", "c"), SplitOrientation.Horizontal, lastLeft)).areaFractions()
        assertEquals(0.25f, secondShares.getValue("a"), 0.001f)
        assertEquals(0.40f, secondShares.getValue("b"), 0.001f)
        assertEquals(0.35f, secondShares.getValue("c"), 0.001f)
    }

    @Test
    fun `GIVEN a flat three-pane group THEN divider geometry uses cumulative ratios and outer edges only at the ends`() {
        val group = SplitGroup(listOf("a", "b", "c"), SplitOrientation.Horizontal, listOf(0.25f, 0.7f))
        val layout = splitTreeLayout(group.tree, 0, 0, 1000, 800, 16, 44)!!

        val first = splitDividerDragGeometryFor(group, layout, 0, dividerThickness = 16, minSizePx = 220)!!
        val second = splitDividerDragGeometryFor(group, layout, 1, dividerThickness = 16, minSizePx = 220)!!

        assertEquals(0, first.boundaryIndex)
        assertEquals(2, first.boundaryCount)
        assertEquals(listOf(0.25f, 0.7f), first.ratios)
        assertEquals(220, first.minPaneMainSize)
        assertNull(first.customLowFraction)
        assertNull(first.customHighFraction)
        assertEquals(true, first.outerStartAllowed)
        assertEquals(false, first.outerEndAllowed)
        assertEquals(1, second.boundaryIndex)
        assertEquals(2, second.boundaryCount)
        assertEquals(false, second.outerStartAllowed)
        assertEquals(true, second.outerEndAllowed)

        val usable = 1000 - 2 * 16
        val drag0 =
            SplitDividerDrag(
                startCentreX = first.centreX,
                areaWidth = first.areaWidth,
                gutterWidth = first.gutterWidth,
                areaStart = first.areaStart,
                boundaryIndex = first.boundaryIndex,
                boundaryCount = first.boundaryCount,
                ratios = first.ratios,
                minPaneMainSize = first.minPaneMainSize,
                outerStartAllowed = first.outerStartAllowed,
                outerEndAllowed = first.outerEndAllowed,
            )
        val drag1 =
            SplitDividerDrag(
                startCentreX = second.centreX,
                areaWidth = second.areaWidth,
                gutterWidth = second.gutterWidth,
                areaStart = second.areaStart,
                boundaryIndex = second.boundaryIndex,
                boundaryCount = second.boundaryCount,
                ratios = second.ratios,
                minPaneMainSize = second.minPaneMainSize,
                outerStartAllowed = second.outerStartAllowed,
                outerEndAllowed = second.outerEndAllowed,
            )
        assertEquals(0.4f, drag0.update(0.4f * usable + 8f).ratio, 0.001f)
        assertEquals(0.8f, drag1.update(0.8f * usable + 16f + 8f).ratio, 0.001f)
    }

    @Test
    fun `GIVEN a narrow nested split THEN divider geometry keeps safe drag bounds instead of zero custom clamps`() {
        val nested =
            SplitGroup(
                SplitNode.Branch(
                    SplitOrientation.Horizontal,
                    SplitNode.Pane("a"),
                    SplitNode.Branch(SplitOrientation.Vertical, SplitNode.Pane("b"), SplitNode.Pane("c"), 0.5f),
                    0.5f,
                ),
            )
        val layout = splitTreeLayout(nested.tree, 0, 0, 300, 800, 16, 44)!!
        val geometry = splitDividerDragGeometryFor(nested, layout, 0, dividerThickness = 16, minSizePx = 220)!!

        assertNull(geometry.customLowFraction)
        assertNull(geometry.customHighFraction)
        val drag =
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
            )
        assertEquals(SPLIT_DIVIDER_DRAG_MIN_RATIO, drag.update(-500f).ratio, 0.001f)
        assertEquals(SPLIT_DIVIDER_DRAG_MAX_RATIO, drag.update(1500f).ratio, 0.001f)
        val settled = drag.release(geometry.centreX) as SplitDividerRelease.Settle
        assertEquals(0.5f, settled.ratio, 0.001f)
        val persisted = SplitGroup(nested.tree.replaceWeight(emptyList(), settled.ratio))
        assertTrue(splitTreeLayout(persisted.tree, 0, 0, 300, 800, 16, 44) != null)
    }

    @Test
    fun `GIVEN a narrow flat three-pane split THEN divider drag stays inside strict increasing ratios`() {
        val group = SplitGroup(listOf("a", "b", "c"), SplitOrientation.Horizontal, listOf(0.25f, 0.7f))
        val layout = splitTreeLayout(group.tree, 0, 0, 300, 800, 16, 44)!!
        val geometry = splitDividerDragGeometryFor(group, layout, 0, dividerThickness = 16, minSizePx = 220)!!
        val drag =
            SplitDividerDrag(
                startCentreX = geometry.centreX,
                areaWidth = geometry.areaWidth,
                gutterWidth = geometry.gutterWidth,
                areaStart = geometry.areaStart,
                boundaryIndex = geometry.boundaryIndex,
                boundaryCount = geometry.boundaryCount,
                ratios = geometry.ratios,
                minPaneMainSize = geometry.minPaneMainSize,
                outerStartAllowed = geometry.outerStartAllowed,
                outerEndAllowed = geometry.outerEndAllowed,
            )

        val settled = drag.release(geometry.centreX) as? SplitDividerRelease.Settle ?: return
        val ratios = listOf(settled.ratio, 0.7f)
        val next = SplitGroup(linearSplitTree(group.paneIds, SplitOrientation.Horizontal, ratios))
        assertTrue("ratio ${settled.ratio} must stay inside (0, .7)", settled.ratio > 0f && settled.ratio < 0.7f)
        assertTrue(splitTreeLayout(next.tree, 0, 0, 300, 800, 16, 44) != null)
    }
}
