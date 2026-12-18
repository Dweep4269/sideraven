/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.MotionEvent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/** Ticket 30a: the exposed canvas sliver intercepts touches, taps to focus and dims with a focused-edge shadow. */
@RunWith(AndroidJUnit4::class)
class SplitCanvasSliverViewTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val left = SplitCanvasSliver(SplitPaneBounds(0, 0, 80, 400), "a", 0, SplitCanvasSliverEdge.Left)
    private val right = SplitCanvasSliver(SplitPaneBounds(920, 0, 80, 400), "b", 1, SplitCanvasSliverEdge.Right)

    private fun motion(
        action: Int,
        x: Float,
        y: Float,
        time: Long,
    ): MotionEvent = MotionEvent.obtain(0L, time, action, x, y, 0)

    @Test
    fun `WHEN the sliver is tapped THEN it consumes the touch and focuses the parked pane without dragging`() {
        val view = SplitCanvasSliverView(context)
        var taps = 0
        var drags = 0
        view.onTap = { taps++ }
        view.onDragStart = { drags++ }
        view.bind(left, "Focus pane, A")

        val down = motion(MotionEvent.ACTION_DOWN, 20f, 100f, 0L)
        assertTrue(view.dispatchTouchEvent(down))
        down.recycle()
        val up = motion(MotionEvent.ACTION_UP, 20f, 100f, 30L)
        assertTrue(view.dispatchTouchEvent(up))
        up.recycle()

        assertEquals(1, taps)
        assertEquals(0, drags)
        assertEquals("Focus pane, A", view.contentDescription)
        assertTrue(view.isClickable)
    }

    @Test
    fun `WHEN the sliver is dragged horizontally THEN it consumes the touch and reports the drag instead of tapping`() {
        val view = SplitCanvasSliverView(context)
        var taps = 0
        var starts = 0
        var ends = 0
        val deltas = mutableListOf<Float>()
        view.onTap = { taps++ }
        view.onDragStart = { starts++ }
        view.onDrag = { deltas += it }
        view.onDragEnd = { ends++ }
        view.bind(left, "Focus pane, A")

        val down = motion(MotionEvent.ACTION_DOWN, 10f, 100f, 0L)
        view.dispatchTouchEvent(down)
        down.recycle()
        val move = motion(MotionEvent.ACTION_MOVE, 60f, 105f, 16L)
        assertTrue(view.dispatchTouchEvent(move))
        move.recycle()
        val moveMore = motion(MotionEvent.ACTION_MOVE, 90f, 110f, 32L)
        view.dispatchTouchEvent(moveMore)
        moveMore.recycle()
        val up = motion(MotionEvent.ACTION_UP, 90f, 110f, 48L)
        view.dispatchTouchEvent(up)
        up.recycle()

        assertEquals(0, taps)
        assertEquals(1, starts)
        assertEquals(1, ends)
        assertTrue(deltas.size >= 1)
        assertEquals(80f, deltas.last(), 0.001f)
    }

    @Test
    fun `WHEN the sliver is cancelled mid-drag THEN it reports cancel and never focuses the pane`() {
        val view = SplitCanvasSliverView(context)
        var taps = 0
        var cancels = 0
        view.onTap = { taps++ }
        view.onDragCancel = { cancels++ }
        view.bind(right, "Focus pane, B")

        val down = motion(MotionEvent.ACTION_DOWN, 60f, 100f, 0L)
        view.dispatchTouchEvent(down)
        down.recycle()
        val move = motion(MotionEvent.ACTION_MOVE, 10f, 100f, 16L)
        view.dispatchTouchEvent(move)
        move.recycle()
        val cancel = motion(MotionEvent.ACTION_CANCEL, 10f, 100f, 32L)
        view.dispatchTouchEvent(cancel)
        cancel.recycle()

        assertEquals(0, taps)
        assertEquals(1, cancels)
    }

    @Test
    fun `WHEN a vertical sliver is dragged THEN its drag delta follows the vertical axis`() {
        val view = SplitCanvasSliverView(context)
        val deltas = mutableListOf<Float>()
        view.onDrag = { deltas += it }
        val bottom = SplitCanvasSliver(SplitPaneBounds(0, 336, 400, 64), "b", 1, SplitCanvasSliverEdge.Bottom)
        view.bind(bottom, "Focus pane, B")

        val down = motion(MotionEvent.ACTION_DOWN, 100f, 350f, 0L)
        view.dispatchTouchEvent(down)
        down.recycle()
        val move = motion(MotionEvent.ACTION_MOVE, 140f, 400f, 16L)
        view.dispatchTouchEvent(move)
        move.recycle()
        val up = motion(MotionEvent.ACTION_UP, 140f, 400f, 32L)
        view.dispatchTouchEvent(up)
        up.recycle()

        assertEquals(50f, deltas.last(), 0.001f)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `WHEN the slivers draw THEN they dim the parked page and cast the shadow from the focused pane edge`() {
        val bitmap = Bitmap.createBitmap(80, 400, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val leftView = SplitCanvasSliverView(context)
        leftView.bind(left, "Focus pane, A")
        leftView.layout(0, 0, 80, 400)
        bitmap.eraseColor(Color.WHITE)
        leftView.draw(canvas)
        val leftFocusedEdge = brightness(bitmap.getPixel(78, 200))
        val leftFarEdge = brightness(bitmap.getPixel(2, 200))
        assertTrue("the sliver is dimmed", leftFarEdge < 255f)
        assertTrue("the shadow is darkest at the focused pane's edge: $leftFocusedEdge vs $leftFarEdge", leftFocusedEdge < leftFarEdge - 8f)

        val rightView = SplitCanvasSliverView(context)
        rightView.bind(right, "Focus pane, B")
        rightView.layout(0, 0, 80, 400)
        bitmap.eraseColor(Color.WHITE)
        rightView.draw(canvas)
        val rightFocusedEdge = brightness(bitmap.getPixel(2, 200))
        val rightFarEdge = brightness(bitmap.getPixel(78, 200))
        assertFalse(rightFocusedEdge >= rightFarEdge)
        assertTrue(rightFocusedEdge < rightFarEdge - 8f)
    }

    private fun brightness(pixel: Int): Float =
        (Color.red(pixel) + Color.green(pixel) + Color.blue(pixel)) / 3f
}
