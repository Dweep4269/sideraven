/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.MotionEvent
import android.view.View
import android.widget.ImageButton
import android.widget.TextView
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.fenix.R
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/** Ticket 20 views: the tap-to-apply overlay, its accessibility zones and the plain pane header. */
@RunWith(AndroidJUnit4::class)
class SplitSnapViewTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val colors =
        SideravenChromeColors(
            frameTop = 0xFF112233.toInt(),
            frameBottom = 0xFF112233.toInt(),
            headerBackground = 0xFF222222.toInt(),
            headerText = 0xFFFFFFFF.toInt(),
            accent = 0xFFDDBBAA.toInt(),
            outline = 0xFF444444.toInt(),
            divider = 0xFF555555.toInt(),
        )
    private val area = SplitPaneBounds(left = 100, top = 100, width = 1000, height = 800)

    private fun tap(
        overlay: SplitSnapOverlayView,
        action: Int,
        x: Float,
        y: Float,
    ): Boolean {
        val event = MotionEvent.obtain(0L, 0L, action, x, y, 0)
        val handled = overlay.dispatchTouchEvent(event)
        event.recycle()
        return handled
    }

    @Test
    fun `WHEN a zone is tapped THEN the overlay consumes the touch, tracks the pressed zone and reports the target`() {
        val overlay = SplitSnapOverlayView(context)
        overlay.style(colors, 12f)
        val tapped = mutableListOf<SplitSnapZone>()
        var dismissed = 0
        overlay.onZoneTapped = { tapped += it }
        overlay.onDismissed = { dismissed++ }
        overlay.show(area)

        assertTrue(tap(overlay, MotionEvent.ACTION_DOWN, 150f, 500f))
        assertEquals(SplitSnapZone.Left, overlay.currentZone())
        assertTrue(tap(overlay, MotionEvent.ACTION_UP, 150f, 500f))
        assertEquals(listOf(SplitSnapZone.Left), tapped)
        assertEquals(0, dismissed)
        assertNull(overlay.currentZone())
    }

    @Test
    fun `WHEN the user taps outside or cancels a touch on the overlay THEN it dismisses without applying a zone`() {
        val overlay = SplitSnapOverlayView(context)
        overlay.style(colors, 12f)
        val tapped = mutableListOf<SplitSnapZone>()
        var dismissed = 0
        overlay.onZoneTapped = { tapped += it }
        overlay.onDismissed = { dismissed++ }
        overlay.show(area)

        assertTrue(tap(overlay, MotionEvent.ACTION_DOWN, 20f, 20f))
        assertTrue(tap(overlay, MotionEvent.ACTION_UP, 20f, 20f))
        assertEquals(0, tapped.size)
        assertEquals(1, dismissed)

        assertTrue(tap(overlay, MotionEvent.ACTION_DOWN, 600f, 500f))
        assertTrue(tap(overlay, MotionEvent.ACTION_CANCEL, 600f, 500f))
        assertEquals(0, tapped.size)
        assertEquals(2, dismissed)
    }

    @Test
    fun `WHEN the overlay is hidden THEN it stops showing its zones and releases the active highlight`() {
        val overlay = SplitSnapOverlayView(context)
        overlay.style(colors, 12f)
        overlay.show(area)
        overlay.setActiveZone(SplitSnapZone.Center)
        assertEquals(SplitSnapZone.Center, overlay.currentZone())

        overlay.hide()

        assertNull(overlay.currentZone())
        assertTrue(!overlay.isShowing())
    }

    @Test
    fun `WHEN the overlay's TalkBack zone actions fire THEN each zone has a clear label and reports its snap zone`() {
        val overlay = SplitSnapOverlayView(context)
        val zones = mutableListOf<SplitSnapZone>()
        overlay.onZoneTapped = { zones += it }
        overlay.show(area)

        assertEquals("Adjust split panes", overlay.contentDescription)
        val info = requireNotNull(overlay.createAccessibilityNodeInfo())
        val labels = AccessibilityNodeInfoCompat.wrap(info).actionList.mapNotNull { it.label?.toString() }
        assertTrue(labels.contains("Move pane to the left"))
        assertTrue(labels.contains("Move pane to the right"))
        assertTrue(labels.contains("Move pane to the top"))
        assertTrue(labels.contains("Move pane to the bottom"))
        assertTrue(labels.contains("Swap pane in the centre"))

        assertTrue(overlay.performAccessibilityAction(R.id.sideraven_split_snap_left, null))
        assertTrue(overlay.performAccessibilityAction(R.id.sideraven_split_snap_right, null))
        assertTrue(overlay.performAccessibilityAction(R.id.sideraven_split_snap_top, null))
        assertTrue(overlay.performAccessibilityAction(R.id.sideraven_split_snap_bottom, null))
        assertTrue(overlay.performAccessibilityAction(R.id.sideraven_split_snap_center, null))

        assertEquals(
            listOf(
                SplitSnapZone.Left,
                SplitSnapZone.Right,
                SplitSnapZone.Top,
                SplitSnapZone.Bottom,
                SplitSnapZone.Center,
            ),
            zones,
        )
    }

    @Test
    fun `WHEN three panes show corner zones THEN TalkBack gets all four corner labels and taps report them`() {
        val overlay = SplitSnapOverlayView(context)
        val zones = mutableListOf<SplitSnapZone>()
        overlay.onZoneTapped = { zones += it }
        overlay.style(colors, 12f)
        overlay.setCornerZones(true)
        overlay.show(area)

        val info = requireNotNull(overlay.createAccessibilityNodeInfo())
        val labels = AccessibilityNodeInfoCompat.wrap(info).actionList.mapNotNull { it.label?.toString() }
        listOf(
            "Move pane to the top left",
            "Move pane to the top right",
            "Move pane to the bottom left",
            "Move pane to the bottom right",
            "Move pane to the left",
            "Swap pane in the centre",
        ).forEach { label -> assertTrue("missing $label in $labels", labels.contains(label)) }

        assertTrue(tap(overlay, MotionEvent.ACTION_DOWN, 150f, 150f))
        assertEquals(SplitSnapZone.TopLeft, overlay.currentZone())
        assertTrue(tap(overlay, MotionEvent.ACTION_UP, 150f, 150f))
        assertTrue(overlay.performAccessibilityAction(R.id.sideraven_split_snap_bottom_right, null))
        assertEquals(listOf(SplitSnapZone.TopLeft, SplitSnapZone.BottomRight), zones)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `WHEN three panes show corner zones THEN drawing paints the thirds grid and highlights the active corner`() {
        val overlay = SplitSnapOverlayView(context)
        overlay.style(colors, 12f)
        overlay.setCornerZones(true)
        overlay.show(area)
        overlay.measure(
            View.MeasureSpec.makeMeasureSpec(1100, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(900, View.MeasureSpec.EXACTLY),
        )
        overlay.layout(0, 0, 1100, 900)
        val inactive = Bitmap.createBitmap(1100, 900, Bitmap.Config.ARGB_8888)
        overlay.draw(Canvas(inactive))
        assertTrue(inactive.getPixel(200, 200) != 0)
        assertTrue(inactive.getPixel(850, 200) != 0)
        assertTrue(inactive.getPixel(200, 700) != 0)
        assertTrue(inactive.getPixel(850, 700) != 0)
        assertTrue(inactive.getPixel(550, 450) != 0)

        overlay.setActiveZone(SplitSnapZone.BottomRight)
        val active = Bitmap.createBitmap(1100, 900, Bitmap.Config.ARGB_8888)
        overlay.draw(Canvas(active))
        assertTrue(active.getPixel(850, 700) != inactive.getPixel(850, 700))
        assertEquals(inactive.getPixel(850, 200), active.getPixel(850, 200))
    }

    @Test
    fun `WHEN the overlay is not showing THEN its TalkBack zone actions do nothing`() {
        val overlay = SplitSnapOverlayView(context)
        val zones = mutableListOf<SplitSnapZone>()
        overlay.onZoneTapped = { zones += it }
        overlay.hide()

        assertFalse(overlay.performAccessibilityAction(R.id.sideraven_split_snap_left, null))
        assertFalse(overlay.performAccessibilityAction(R.id.sideraven_split_snap_center, null))

        overlay.show(area)
        overlay.hide()
        assertFalse(overlay.performAccessibilityAction(R.id.sideraven_split_snap_right, null))
        assertTrue(zones.isEmpty())
    }

    @Test
    fun `THEN a tablet pane header exposes close, copy, history, focus and snap actions without duplicate nodes`() {
        val focused = mutableListOf<Unit>()
        val zones = mutableListOf<SplitSnapZone>()
        val header =
            SplitPaneHeaderView(context).apply {
                onFocus = { focused += Unit }
                onSnapTarget = { zones += it }
                update(title = "Example", url = "https://example.com/page")
            }
        val buttons = (0 until header.childCount).map { header.getChildAt(it) }.filterIsInstance<ImageButton>()
        val descriptions = buttons.mapNotNull { it.contentDescription?.toString() }
        assertTrue(descriptions.contains("Close tab, Example"))
        assertTrue(descriptions.contains("Back, Example"))
        assertTrue(descriptions.contains("Forward, Example"))
        assertTrue(descriptions.contains("Copy link"))
        val label = (0 until header.childCount).map { header.getChildAt(it) }.filterIsInstance<TextView>().single()
        val wrapped = AccessibilityNodeInfoCompat.wrap(requireNotNull(label.createAccessibilityNodeInfo()))
        val labels = wrapped.actionList.mapNotNull { it.label?.toString() }
        assertTrue(labels.contains("Move pane to the left"))
        assertTrue(labels.contains("Swap pane in the centre"))
        assertTrue(labels.contains("Focus pane"))
        assertTrue(label.performAccessibilityAction(R.id.sideraven_split_header_focus, null))
        assertEquals(1, focused.size)
        // All five existing snap actions stay reachable on the same single label node.
        assertTrue(label.performAccessibilityAction(R.id.sideraven_split_snap_left, null))
        assertTrue(label.performAccessibilityAction(R.id.sideraven_split_snap_right, null))
        assertTrue(label.performAccessibilityAction(R.id.sideraven_split_snap_top, null))
        assertTrue(label.performAccessibilityAction(R.id.sideraven_split_snap_bottom, null))
        assertTrue(label.performAccessibilityAction(R.id.sideraven_split_snap_center, null))
        assertEquals(
            listOf(
                SplitSnapZone.Left,
                SplitSnapZone.Right,
                SplitSnapZone.Top,
                SplitSnapZone.Bottom,
                SplitSnapZone.Center,
            ),
            zones,
        )
    }

    @Test
    fun `THEN a compact pane header exposes copy from its name and no close or history buttons`() {
        val copied = mutableListOf<String>()
        val header =
            SplitPaneHeaderView(context, SplitPaneHeaderMode.Compact).apply {
                onCopy = { copied += it }
                update(title = "Example", url = "https://example.com/page")
            }
        val buttons = (0 until header.childCount).map { header.getChildAt(it) }.filterIsInstance<ImageButton>()
        assertEquals(listOf("Copy link"), buttons.filter { it.visibility == android.view.View.VISIBLE }.mapNotNull { it.contentDescription?.toString() })
        val label = (0 until header.childCount).map { header.getChildAt(it) }.filterIsInstance<TextView>().single()
        val wrapped = AccessibilityNodeInfoCompat.wrap(requireNotNull(label.createAccessibilityNodeInfo()))
        val labels = wrapped.actionList.mapNotNull { it.label?.toString() }
        assertTrue(labels.contains("Copy link"))
        assertTrue(label.performAccessibilityAction(R.id.sideraven_split_header_copy, null))
        assertEquals(listOf("https://example.com/page"), copied)
    }

    @Test
    fun `WHEN the overlay is in phone mode with three panes THEN all edges, centre and corner zones are available`() {
        val overlay = SplitSnapOverlayView(context)
        overlay.style(colors, 12f)
        val zones = mutableListOf<SplitSnapZone>()
        overlay.onZoneTapped = { zones += it }
        overlay.setPhoneMode(true)
        overlay.setCornerZones(true)
        overlay.show(area)

        val info = requireNotNull(overlay.createAccessibilityNodeInfo())
        val labels = AccessibilityNodeInfoCompat.wrap(info).actionList.mapNotNull { it.label?.toString() }
        assertTrue(labels.contains("Move pane to the left"))
        assertTrue(labels.contains("Move pane to the right"))
        assertTrue(labels.contains("Move pane to the top"))
        assertTrue(labels.contains("Move pane to the bottom"))
        assertTrue(labels.contains("Swap pane in the centre"))
        assertTrue(labels.contains("Move pane to the top left"))
        assertTrue(overlay.performAccessibilityAction(R.id.sideraven_split_snap_top_left, null))
        assertTrue(overlay.performAccessibilityAction(R.id.sideraven_split_snap_top, null))

        // Tapping the top-left corner reports the corner zone on phones too.
        assertTrue(tap(overlay, MotionEvent.ACTION_DOWN, 150f, 150f))
        assertEquals(SplitSnapZone.TopLeft, overlay.currentZone())
        assertTrue(tap(overlay, MotionEvent.ACTION_UP, 150f, 150f))
        assertEquals(listOf(SplitSnapZone.TopLeft, SplitSnapZone.Top, SplitSnapZone.TopLeft), zones)
    }

    @Test
    fun `WHEN a pane header is in compact phone mode THEN it offers top and bottom snap actions and copy`() {
        val header =
            SplitPaneHeaderView(context, SplitPaneHeaderMode.Compact).apply {
                update(title = "Example", url = "https://example.com")
            }
        val label = (0 until header.childCount).map { header.getChildAt(it) }.filterIsInstance<TextView>().single()
        val wrapped = AccessibilityNodeInfoCompat.wrap(requireNotNull(label.createAccessibilityNodeInfo()))
        val labels = wrapped.actionList.mapNotNull { it.label?.toString() }
        assertTrue(labels.contains("Move pane to the left"))
        assertTrue(labels.contains("Move pane to the right"))
        assertTrue(labels.contains("Move pane to the top"))
        assertTrue(labels.contains("Move pane to the bottom"))
        assertTrue(labels.contains("Swap pane in the centre"))
        assertTrue(labels.contains("Copy link"))
    }

    @Test
    fun `WHEN a pane header's TalkBack actions fire THEN they report each snap direction and the centre`() {
        val zones = mutableListOf<SplitSnapZone>()
        val header =
            SplitPaneHeaderView(context).apply {
                onSnapTarget = { zones += it }
                update(title = "Example", url = "https://example.com")
            }
        val label = (0 until header.childCount).map { header.getChildAt(it) }.filterIsInstance<TextView>().single()

        assertTrue(label.performAccessibilityAction(R.id.sideraven_split_snap_left, null))
        assertTrue(label.performAccessibilityAction(R.id.sideraven_split_snap_right, null))
        assertTrue(label.performAccessibilityAction(R.id.sideraven_split_snap_top, null))
        assertTrue(label.performAccessibilityAction(R.id.sideraven_split_snap_bottom, null))
        assertTrue(label.performAccessibilityAction(R.id.sideraven_split_snap_center, null))

        assertEquals(
            listOf(
                SplitSnapZone.Left,
                SplitSnapZone.Right,
                SplitSnapZone.Top,
                SplitSnapZone.Bottom,
                SplitSnapZone.Center,
            ),
            zones,
        )
    }

    @Test
    fun `WHEN a pane header copies a link THEN it confirms on the same header and restores its title`() {
        val copied = mutableListOf<String>()
        val header =
            SplitPaneHeaderView(context, SplitPaneHeaderMode.Compact).apply {
                onCopy = { copied += it }
                update(title = "Example title", url = "https://example.com/a")
            }
        val label = (0 until header.childCount).map { header.getChildAt(it) }.filterIsInstance<TextView>().single()
        assertEquals("Example title", label.text.toString())

        assertTrue(header.performClick())

        assertEquals(listOf("https://example.com/a"), copied)
        assertEquals(context.getString(R.string.sideraven_link_copied), label.text.toString())
        ShadowLooper.idleMainLooper(1_500L, TimeUnit.MILLISECONDS)
        assertEquals("Example title", label.text.toString())
    }

    @Test
    fun `WHEN a pane header is clicked or one of its buttons is clicked THEN normal focus and close actions still work`() {
        var focused = false
        var closed = false
        val header =
            SplitPaneHeaderView(context).apply {
                onFocus = { focused = true }
                onClose = { closed = true }
                update(title = "Example", url = "https://example.com")
            }
        val closeButton = header.getChildAt(0)

        assertTrue(header.performClick())
        assertTrue(focused)
        assertTrue(closeButton.performClick())
        assertTrue(closed)
    }

    @Test
    fun `WHEN a tablet header is measured and laid out THEN it is 28 dp tall and its buttons are 48 dp wide`() {
        val density = context.resources.displayMetrics.density
        val header =
            SplitPaneHeaderView(context).apply {
                update(title = "Example", url = "https://example.com")
                measure(
                    View.MeasureSpec.makeMeasureSpec((500 * density).toInt(), View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec((200 * density).toInt(), View.MeasureSpec.AT_MOST),
                )
                layout(0, 0, measuredWidth, measuredHeight)
            }

        assertEquals((28 * density).toInt(), header.measuredHeight)
        val closeButton = header.getChildAt(0)
        val copyButton = header.getChildAt(3)
        assertEquals((48 * density).toInt(), closeButton.width)
        assertEquals((48 * density).toInt(), copyButton.width)
        assertEquals((28 * density).toInt(), closeButton.height)
    }

    @Test
    fun `WHEN a compact header is measured and laid out THEN it is 24 dp tall with a 48 dp copy target`() {
        val density = context.resources.displayMetrics.density
        val header =
            SplitPaneHeaderView(context, SplitPaneHeaderMode.Compact).apply {
                update(title = "Example", url = "https://example.com")
                measure(
                    View.MeasureSpec.makeMeasureSpec((300 * density).toInt(), View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec((200 * density).toInt(), View.MeasureSpec.AT_MOST),
                )
                layout(0, 0, measuredWidth, measuredHeight)
            }

        assertEquals((24 * density).toInt(), header.measuredHeight)
        val copyButton = header.getChildAt(3)
        assertEquals((48 * density).toInt(), copyButton.width)
        assertEquals((24 * density).toInt(), copyButton.height)
    }
}
