/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.content.Context
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.ImageButton
import android.widget.LinearLayout
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.fenix.R
import org.robolectric.shadows.ShadowLooper

/**
 * Stage D: the divider handle owns its touches (it requests disallow intercept), drags update the
 * ratio with drag ticks, the edge ticks once, long-press opens the menu, the custom menu items are
 * accessible, and the handle exposes the TalkBack click and resize actions.
 */
@RunWith(AndroidJUnit4::class)
class SplitDividerViewTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private class RecordingParent(context: Context) : ViewGroup(context) {
        var lastDisallow: Boolean? = null

        override fun onLayout(
            changed: Boolean,
            l: Int,
            t: Int,
            r: Int,
            b: Int,
        ) = Unit

        override fun requestDisallowInterceptTouchEvent(disallowIntercept: Boolean) {
            lastDisallow = disallowIntercept
            super.requestDisallowInterceptTouchEvent(disallowIntercept)
        }
    }

    private fun handle(
        onDrag: (Float) -> Unit = {},
        onRelease: (SplitDividerRelease) -> Unit = {},
        onDragStart: () -> Unit = {},
        onDragCancel: () -> Unit = {},
        onReleaseEdge: (SplitDividerEdge?) -> Unit = {},
        onOpenMenu: (View) -> Unit = {},
        onResize: (SplitDividerResizeDirection) -> Unit = {},
        haptic: (SplitDividerHaptic) -> Unit = {},
        touchSlop: Int = 8,
        longPressTimeout: Long = 500L,
    ): SplitDividerHandleView =
        SplitDividerHandleView(context, touchSlop = touchSlop, longPressTimeout = longPressTimeout).apply {
            geometry = { SplitDividerDragGeometry(areaWidth = 1000, gutterWidth = 16, centreX = 500f) }
            this.onDrag = onDrag
            this.onRelease = onRelease
            this.onDragStart = onDragStart
            this.onDragCancel = onDragCancel
            this.onReleaseEdge = onReleaseEdge
            this.onOpenMenu = onOpenMenu
            this.onResize = onResize
            this.haptic = haptic
        }

    private fun motion(
        action: Int,
        x: Float,
        time: Long,
        downTime: Long = 0L,
    ): MotionEvent = MotionEvent.obtain(downTime, time, action, x, 400f, 0)

    @Test
    fun `WHEN the handle receives a touch THEN it consumes the down and disallows parent intercepts until up`() {
        val parent = RecordingParent(context)
        val view = handle()
        parent.addView(view)

        val down = motion(MotionEvent.ACTION_DOWN, 500f, 0L)
        assertTrue(view.dispatchTouchEvent(down))
        assertEquals(true, parent.lastDisallow)
        down.recycle()

        val up = motion(MotionEvent.ACTION_UP, 500f, 10L)
        assertTrue(view.dispatchTouchEvent(up))
        assertEquals(false, parent.lastDisallow)
        up.recycle()
    }

    @Test
    fun `WHEN the handle drags through the range THEN it ticks the movement and the end threshold once`() {
        val parent = RecordingParent(context)
        val haptics = mutableListOf<SplitDividerHaptic>()
        val view = handle(haptic = { haptics += it })
        parent.addView(view)

        val down = motion(MotionEvent.ACTION_DOWN, 500f, 0L)
        view.dispatchTouchEvent(down)
        down.recycle()

        listOf(450f to 16L, 420f to 32L, 390f to 48L, 150f to 64L, 140f to 80L).forEach { (x, time) ->
            val move = motion(MotionEvent.ACTION_MOVE, x, time)
            view.dispatchTouchEvent(move)
            move.recycle()
        }

        assertEquals(
            listOf(
                SplitDividerHaptic.DragTick,
                SplitDividerHaptic.DragTick,
                SplitDividerHaptic.EdgeThreshold,
            ),
            haptics,
        )

        val up = motion(MotionEvent.ACTION_UP, 140f, 96L)
        view.dispatchTouchEvent(up)
        up.recycle()
    }

    @Test
    fun `WHEN the handle drags into the edge zone THEN it updates the ratio, ticks the edge once and releases into a dissolve`() {
        val parent = RecordingParent(context)
        val ratios = mutableListOf<Float>()
        val haptics = mutableListOf<SplitDividerHaptic>()
        val releases = mutableListOf<SplitDividerRelease>()
        val releaseEdges = mutableListOf<SplitDividerEdge?>()
        var starts = 0
        val view =
            handle(
                onDrag = { ratios += it },
                onRelease = { releases += it },
                onDragStart = { starts++ },
                onReleaseEdge = { releaseEdges += it },
                haptic = { haptics += it },
            )
        parent.addView(view)

        val down = motion(MotionEvent.ACTION_DOWN, 500f, 0L)
        view.dispatchTouchEvent(down)
        down.recycle()

        val moveIn = motion(MotionEvent.ACTION_MOVE, 150f, 16L)
        view.dispatchTouchEvent(moveIn)
        moveIn.recycle()
        val moveFurther = motion(MotionEvent.ACTION_MOVE, 140f, 32L)
        view.dispatchTouchEvent(moveFurther)
        moveFurther.recycle()

        assertTrue(ratios.isNotEmpty())
        assertTrue(ratios.last() <= SPLIT_DIVIDER_MIN_RATIO)
        assertEquals(listOf(SplitDividerHaptic.EdgeThreshold), haptics)
        assertEquals(1, starts)

        val up = motion(MotionEvent.ACTION_UP, 140f, 48L)
        view.dispatchTouchEvent(up)
        up.recycle()

        assertEquals(listOf(SplitDividerRelease.Dissolve), releases)
        assertEquals(listOf<SplitDividerEdge?>(SplitDividerEdge.Left), releaseEdges)
    }

    @Test
    fun `GIVEN a canvas seam handle WHEN it drags outward toward the edge THEN it ticks the edge threshold and releases into dissolve`() {
        val parent = RecordingParent(context)
        val haptics = mutableListOf<SplitDividerHaptic>()
        val releases = mutableListOf<SplitDividerRelease>()
        val releaseEdges = mutableListOf<SplitDividerEdge?>()
        val view =
            SplitDividerHandleView(context, touchSlop = 8, longPressTimeout = 500L).apply {
                geometry = {
                    SplitDividerDragGeometry(
                        areaWidth = 1000,
                        gutterWidth = 16,
                        centreX = 920f,
                        boundaryCount = 1,
                        ratios = listOf(0.5f),
                        canvasEdge = SplitDividerEdge.Right,
                        canvasEdgeDistancePx = 80f,
                        canvasBaseRatio = 0.5f,
                        canvasResizeSpanPx = 984f,
                    )
                }
                this.onRelease = { releases += it }
                this.onReleaseEdge = { releaseEdges += it }
                this.haptic = { haptics += it }
            }
        parent.addView(view)

        val down = motion(MotionEvent.ACTION_DOWN, 920f, 0L)
        view.dispatchTouchEvent(down)
        down.recycle()
        val move = motion(MotionEvent.ACTION_MOVE, 965f, 16L)
        view.dispatchTouchEvent(move)
        move.recycle()
        val up = motion(MotionEvent.ACTION_UP, 965f, 32L)
        view.dispatchTouchEvent(up)
        up.recycle()

        assertEquals(listOf(SplitDividerHaptic.EdgeThreshold), haptics)
        assertEquals(listOf(SplitDividerRelease.Dissolve), releases)
        assertEquals(listOf<SplitDividerEdge?>(SplitDividerEdge.Right), releaseEdges)
    }

    @Test
    fun `GIVEN a canvas seam handle WHEN a touch lands inside its active target THEN it drags, and outside it rejects`() {
        val parent = RecordingParent(context)
        val ratios = mutableListOf<Float>()
        var starts = 0
        val view =
            SplitDividerHandleView(context, touchSlop = 8, longPressTimeout = 500L).apply {
                geometry = {
                    SplitDividerDragGeometry(
                        areaWidth = 720,
                        gutterWidth = 16,
                        centreX = 662f,
                        boundaryCount = 1,
                        ratios = listOf(0.5f),
                        canvasEdge = SplitDividerEdge.Right,
                        canvasEdgeDistancePx = 58f,
                        canvasBaseRatio = 0.5f,
                        canvasResizeSpanPx = 704f,
                    )
                }
                seamOffsetPx = 112f
                canvasSliverEdge = SplitDividerEdge.Right
                setActiveTouchBounds(left = 0f, top = 0f, right = 128f, bottom = 144f)
                onDragStart = { starts++ }
                onDrag = { ratios += it }
            }
        parent.addView(view)

        // Outside the active bounds (past the 8 dp sliver-side tolerance) falls through to the sliver.
        val outsideDown = MotionEvent.obtain(0L, 0L, MotionEvent.ACTION_DOWN, 130f, 72f, 0)
        assertFalse(view.dispatchTouchEvent(outsideDown))
        outsideDown.recycle()
        // A touch on the sliver side of the seam within the tolerance grabs the handle.
        val down = MotionEvent.obtain(0L, 0L, MotionEvent.ACTION_DOWN, 120f, 72f, 0)
        assertTrue(view.dispatchTouchEvent(down))
        down.recycle()
        val move = MotionEvent.obtain(0L, 16L, MotionEvent.ACTION_MOVE, 100f, 72f, 0)
        assertTrue(view.dispatchTouchEvent(move))
        move.recycle()
        assertEquals(1, starts)
        val up = MotionEvent.obtain(0L, 32L, MotionEvent.ACTION_UP, 100f, 72f, 0)
        view.dispatchTouchEvent(up)
        up.recycle()
        assertTrue(ratios.isNotEmpty())

        val vertical =
            SplitDividerHandleView(context, touchSlop = 8, longPressTimeout = 500L).apply {
                geometry = {
                    SplitDividerDragGeometry(
                        areaWidth = 1280,
                        gutterWidth = 16,
                        centreX = 1178f,
                        boundaryCount = 1,
                        ratios = listOf(0.5f),
                        vertical = true,
                        canvasEdge = SplitDividerEdge.Right,
                        canvasEdgeDistancePx = 102f,
                        canvasBaseRatio = 0.5f,
                        canvasResizeSpanPx = 1264f,
                    )
                }
                seamOffsetPx = 112f
                canvasSliverEdge = SplitDividerEdge.Right
                setActiveTouchBounds(left = 0f, top = 0f, right = 144f, bottom = 128f)
            }
        val verticalSliverDown = MotionEvent.obtain(0L, 0L, MotionEvent.ACTION_DOWN, 100f, 120f, 0)
        assertTrue(vertical.dispatchTouchEvent(verticalSliverDown))
        verticalSliverDown.recycle()
        val verticalUp = MotionEvent.obtain(0L, 16L, MotionEvent.ACTION_UP, 100f, 120f, 0)
        vertical.dispatchTouchEvent(verticalUp)
        verticalUp.recycle()
        val verticalFar = MotionEvent.obtain(0L, 32L, MotionEvent.ACTION_DOWN, 100f, 140f, 0)
        assertFalse(vertical.dispatchTouchEvent(verticalFar))
        verticalFar.recycle()
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun `WHEN the divider handle is drawn THEN the grabber pill is fully opaque`() {
        val colors =
            SideravenChromeColors(
                frameTop = 0xFF112233.toInt(),
                frameBottom = 0xFF112233.toInt(),
                headerBackground = 0xFF222222.toInt(),
                headerText = 0xFFFFEEDD.toInt(),
                accent = 0xFFDDBBAA.toInt(),
                outline = 0xFF444444.toInt(),
                divider = 0xFF555555.toInt(),
            )
        val view =
            SplitDividerHandleView(context).apply {
                geometry = { SplitDividerDragGeometry(areaWidth = 1000, gutterWidth = 16, centreX = 500f) }
                style(radiusPx = 16f, colors = colors)
            }
        view.measure(
            View.MeasureSpec.makeMeasureSpec(96, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(96, View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, 96, 96)
        val bitmap = android.graphics.Bitmap.createBitmap(96, 96, android.graphics.Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bitmap))
        val pixel = bitmap.getPixel(48, 48)
        assertEquals("grabber must be fully opaque", 0xFF, android.graphics.Color.alpha(pixel))
        assertEquals(colors.headerText, pixel)
    }

    @Test
    fun `WHEN the handle is cancelled mid-drag THEN it notifies cancel without releasing or haptics`() {
        val parent = RecordingParent(context)
        val releases = mutableListOf<SplitDividerRelease>()
        val haptics = mutableListOf<SplitDividerHaptic>()
        var starts = 0
        var cancels = 0
        val view =
            handle(
                onDrag = {},
                onRelease = { releases += it },
                onDragStart = { starts++ },
                onDragCancel = { cancels++ },
                haptic = { haptics += it },
            )
        parent.addView(view)

        val down = motion(MotionEvent.ACTION_DOWN, 500f, 0L)
        view.dispatchTouchEvent(down)
        down.recycle()
        val move = motion(MotionEvent.ACTION_MOVE, 440f, 16L)
        view.dispatchTouchEvent(move)
        move.recycle()
        val cancel = motion(MotionEvent.ACTION_CANCEL, 440f, 32L)
        view.dispatchTouchEvent(cancel)
        cancel.recycle()

        assertEquals(1, starts)
        assertEquals(1, cancels)
        assertTrue(releases.isEmpty())
        assertTrue(haptics.none { it == SplitDividerHaptic.EdgeThreshold })
        assertEquals(false, parent.lastDisallow)
    }

    @Test
    fun `WHEN the handle view detaches mid-drag THEN it cancels the drag count`() {
        val activity = org.robolectric.Robolectric.buildActivity(android.app.Activity::class.java).setup().get()
        val parent = RecordingParent(activity)
        activity.setContentView(parent)
        var starts = 0
        var cancels = 0
        val releases = mutableListOf<SplitDividerRelease>()
        val view =
            handle(
                onRelease = { releases += it },
                onDragStart = { starts++ },
                onDragCancel = { cancels++ },
            )
        parent.addView(view)

        val down = motion(MotionEvent.ACTION_DOWN, 500f, 0L)
        view.dispatchTouchEvent(down)
        down.recycle()
        val move = motion(MotionEvent.ACTION_MOVE, 440f, 16L)
        view.dispatchTouchEvent(move)
        move.recycle()
        parent.removeView(view)

        assertEquals(1, starts)
        assertEquals(1, cancels)
        assertTrue(releases.isEmpty())
    }

    @Test
    fun `WHEN a fast fling lifts at the edge without an edge move THEN release carries the edge for the controller`() {
        val parent = RecordingParent(context)
        val releases = mutableListOf<SplitDividerRelease>()
        val releaseEdges = mutableListOf<SplitDividerEdge?>()
        val events = mutableListOf<String>()
        val view =
            handle(
                onRelease = {
                    events += "release"
                    releases += it
                },
                onReleaseEdge = { edge ->
                    events += "edge"
                    releaseEdges += edge
                },
            )
        parent.addView(view)

        val down = motion(MotionEvent.ACTION_DOWN, 500f, 0L)
        view.dispatchTouchEvent(down)
        down.recycle()
        val move = motion(MotionEvent.ACTION_MOVE, 420f, 16L)
        view.dispatchTouchEvent(move)
        move.recycle()
        // The final lift lands in the left dissolve zone though no ACTION_MOVE entered it.
        val up = motion(MotionEvent.ACTION_UP, 50f, 48L)
        view.dispatchTouchEvent(up)
        up.recycle()

        assertEquals(listOf(SplitDividerRelease.Dissolve), releases)
        assertEquals(listOf<SplitDividerEdge?>(SplitDividerEdge.Left), releaseEdges)
        assertEquals(listOf("edge", "release"), events)
    }

    @Test
    fun `WHEN the handle is held without moving THEN it ticks the long press and opens the menu, and a later move does not drag`() {
        val opened = mutableListOf<View>()
        val haptics = mutableListOf<SplitDividerHaptic>()
        val ratios = mutableListOf<Float>()
        val releases = mutableListOf<SplitDividerRelease>()
        val view =
            handle(
                onDrag = { ratios += it },
                onRelease = { releases += it },
                onOpenMenu = { opened += it },
                haptic = { haptics += it },
            )

        val down = motion(MotionEvent.ACTION_DOWN, 500f, 0L)
        view.dispatchTouchEvent(down)
        down.recycle()
        ShadowLooper.idleMainLooper(500L, TimeUnit.MILLISECONDS)

        assertEquals(listOf<View>(view), opened)
        assertEquals(listOf(SplitDividerHaptic.LongPress), haptics)

        val move = motion(MotionEvent.ACTION_MOVE, 100f, SystemClock.uptimeMillis())
        view.dispatchTouchEvent(move)
        move.recycle()
        val up = motion(MotionEvent.ACTION_UP, 100f, SystemClock.uptimeMillis())
        view.dispatchTouchEvent(up)
        up.recycle()

        assertTrue(ratios.isEmpty())
        assertTrue(releases.isEmpty())
    }

    @Test
    fun `WHEN the handle is focused in TalkBack THEN it is named, opens the menu on click and offers left and right resize actions`() {
        val opened = mutableListOf<View>()
        val resized = mutableListOf<SplitDividerResizeDirection>()
        val view =
            handle(
                onOpenMenu = { opened += it },
                onResize = { resized += it },
            )

        assertEquals("Split divider", view.contentDescription)

        val info = requireNotNull(view.createAccessibilityNodeInfo())
        val labels = AccessibilityNodeInfoCompat.wrap(info).actionList.mapNotNull { it.label?.toString() }
        assertTrue(labels.contains("Move divider left"))
        assertTrue(labels.contains("Move divider right"))

        assertTrue(view.performAccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK, null))
        assertEquals(listOf<View>(view), opened)

        val left = R.id.sideraven_split_divider_left
        val right = R.id.sideraven_split_divider_right
        assertTrue(view.performAccessibilityAction(left, null))
        assertTrue(view.performAccessibilityAction(right, null))
        assertEquals(listOf(SplitDividerResizeDirection.Left, SplitDividerResizeDirection.Right), resized)
    }

    @Test
    fun `WHEN the split is a column THEN the divider's resize actions are named up and down`() {
        val resized = mutableListOf<SplitDividerResizeDirection>()
        val view =
            SplitDividerHandleView(context).apply {
                geometry = {
                    SplitDividerDragGeometry(
                        areaWidth = 1000,
                        gutterWidth = 16,
                        centreX = 500f,
                        vertical = true,
                    )
                }
                onResize = { resized += it }
            }

        val info = requireNotNull(view.createAccessibilityNodeInfo())
        val labels = AccessibilityNodeInfoCompat.wrap(info).actionList.mapNotNull { it.label?.toString() }
        assertTrue(labels.contains("Move divider up"))
        assertTrue(labels.contains("Move divider down"))
        assertTrue(view.performAccessibilityAction(R.id.sideraven_split_divider_left, null))
        assertTrue(view.performAccessibilityAction(R.id.sideraven_split_divider_right, null))
        assertEquals(listOf(SplitDividerResizeDirection.Left, SplitDividerResizeDirection.Right), resized)
    }

    @Test
    fun `THEN the tablet horizontal divider menu is a vertical pill of accessible icon buttons named Expand, Close, Adjust, Add pane and Canvas split`() {
        val actions = mutableListOf<SplitDividerMenuAction>()
        val colors =
            SideravenChromeColors(
                frameTop = 0xFF112233.toInt(),
                frameBottom = 0xFF112233.toInt(),
                headerBackground = 0xFF222222.toInt(),
                headerText = 0xFFFFFFFF.toInt(),
                accent = 0xFFDDBBAA.toInt(),
                outline = 0xFF444444.toInt(),
                divider = 0xFF555555.toInt(),
            )
        val view = SplitDividerMenuView(context, colors) { actions += it }

        assertEquals(LinearLayout.VERTICAL, view.orientation)
        assertEquals(5, view.childCount)
        val buttons = (0 until view.childCount).map { view.getChildAt(it) }
        assertEquals(
            listOf("Expand", "Close", "Adjust", "Add pane", "Canvas split, off"),
            buttons.map { it.contentDescription?.toString() },
        )
        buttons.forEach { button ->
            assertTrue(button.isClickable)
            assertTrue(button.isFocusable)
            assertTrue(button.performClick())
        }
        assertEquals(
            listOf(
                SplitDividerMenuAction.Expand,
                SplitDividerMenuAction.Close,
                SplitDividerMenuAction.Adjust,
                SplitDividerMenuAction.AddPane,
                SplitDividerMenuAction.CanvasSplit,
            ),
            actions,
        )
        val canvasButton = buttons.last() as ImageButton
        assertFalse(canvasButton.isSelected)
        assertFalse(canvasButton.isActivated)
        assertEquals(colors.headerText, canvasButton.imageTintList?.defaultColor)
    }

    @Test
    fun `GIVEN a vertical split THEN the divider menu lays its icons left to right for tablets and phones`() {
        val colors =
            SideravenChromeColors(
                frameTop = 0xFF112233.toInt(),
                frameBottom = 0xFF112233.toInt(),
                headerBackground = 0xFF222222.toInt(),
                headerText = 0xFFFFFFFF.toInt(),
                accent = 0xFFDDBBAA.toInt(),
                outline = 0xFF444444.toInt(),
                divider = 0xFF555555.toInt(),
            )
        val tabletActions = mutableListOf<SplitDividerMenuAction>()
        val tablet =
            SplitDividerMenuView(context, colors, branchOrientation = SplitOrientation.Vertical) { tabletActions += it }

        assertEquals(LinearLayout.HORIZONTAL, tablet.orientation)
        assertEquals(5, tablet.childCount)
        assertEquals(
            listOf("Expand", "Close", "Adjust", "Add pane", "Canvas split, off"),
            (0 until tablet.childCount).map { tablet.getChildAt(it).contentDescription?.toString() },
        )
        assertTrue(tablet.getChildAt(4).performClick())
        assertEquals(listOf(SplitDividerMenuAction.CanvasSplit), tabletActions)

        val phone =
            SplitDividerMenuView(
                context,
                colors,
                paneCount = 2,
                phone = true,
                branchOrientation = SplitOrientation.Vertical,
            ) {}
        assertEquals(LinearLayout.HORIZONTAL, phone.orientation)
        assertEquals(5, phone.childCount)
        assertEquals(
            listOf("Expand", "Close", "Adjust", "Add pane", "Canvas split, off"),
            (0 until phone.childCount).map { phone.getChildAt(it).contentDescription?.toString() },
        )
    }

    @Test
    fun `GIVEN Canvas is on THEN the divider menu shows Canvas split selected and accent tinted with plain on and off descriptions`() {
        val colors =
            SideravenChromeColors(
                frameTop = 0xFF112233.toInt(),
                frameBottom = 0xFF112233.toInt(),
                headerBackground = 0xFF222222.toInt(),
                headerText = 0xFFFFFFFF.toInt(),
                accent = 0xFFDDBBAA.toInt(),
                outline = 0xFF444444.toInt(),
                divider = 0xFF555555.toInt(),
            )
        val actions = mutableListOf<SplitDividerMenuAction>()
        val off =
            SplitDividerMenuView(context, colors, branchOrientation = SplitOrientation.Horizontal, canvasOn = false) {
                actions += it
            }

        assertEquals(5, off.childCount)
        val offButton = off.getChildAt(4) as ImageButton
        assertEquals("Canvas split, off", offButton.contentDescription?.toString())
        assertFalse(offButton.isSelected)
        assertFalse(offButton.isActivated)
        assertEquals(colors.headerText, offButton.imageTintList?.defaultColor)
        assertTrue(offButton.performClick())
        assertEquals(listOf(SplitDividerMenuAction.CanvasSplit), actions)

        val on = SplitDividerMenuView(context, colors, branchOrientation = SplitOrientation.Horizontal, canvasOn = true) {}
        val onButton = on.getChildAt(4) as ImageButton
        assertEquals("Canvas split, on", onButton.contentDescription?.toString())
        assertTrue(onButton.isSelected)
        assertTrue(onButton.isActivated)
        assertEquals(colors.accent, onButton.imageTintList?.defaultColor)

        val verticalOn = SplitDividerMenuView(context, colors, branchOrientation = SplitOrientation.Vertical, canvasOn = true) {}
        assertEquals(LinearLayout.HORIZONTAL, verticalOn.orientation)
        assertEquals("Canvas split, on", verticalOn.getChildAt(4).contentDescription?.toString())
    }

    @Test
    fun `GIVEN phone presentation THEN the horizontal divider menu shows Expand, Close, Adjust and Add pane`() {
        val colors =
            SideravenChromeColors(
                frameTop = 0xFF112233.toInt(),
                frameBottom = 0xFF112233.toInt(),
                headerBackground = 0xFF222222.toInt(),
                headerText = 0xFFFFFFFF.toInt(),
                accent = 0xFFDDBBAA.toInt(),
                outline = 0xFF444444.toInt(),
                divider = 0xFF555555.toInt(),
            )
        val view = SplitDividerMenuView(context, colors, paneCount = 2, phone = true) {}

        assertEquals(4, view.childCount)
        assertEquals(
            listOf("Expand", "Close", "Adjust", "Add pane"),
            (0 until view.childCount).map { view.getChildAt(it).contentDescription?.toString() },
        )
    }

    @Test
    fun `GIVEN three panes THEN the divider menu shows Expand, Close, Adjust and the Canvas split toggle but hides Add pane`() {
        val colors =
            SideravenChromeColors(
                frameTop = 0xFF112233.toInt(),
                frameBottom = 0xFF112233.toInt(),
                headerBackground = 0xFF222222.toInt(),
                headerText = 0xFFFFFFFF.toInt(),
                accent = 0xFFDDBBAA.toInt(),
                outline = 0xFF444444.toInt(),
                divider = 0xFF555555.toInt(),
            )
        val view = SplitDividerMenuView(context, colors, paneCount = 3) {}

        assertEquals(4, view.childCount)
        assertEquals(
            listOf("Expand", "Close", "Adjust", "Canvas split, off"),
            (0 until view.childCount).map { view.getChildAt(it).contentDescription?.toString() },
        )
        val phone = SplitDividerMenuView(context, colors, paneCount = 3, phone = true) {}
        assertEquals(3, phone.childCount)
        assertEquals(
            listOf("Expand", "Close", "Adjust"),
            (0 until phone.childCount).map { phone.getChildAt(it).contentDescription?.toString() },
        )
    }
}
