/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.view.Gravity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Ticket 12: the split dynamic toolbar's pure motion rules. The translation clamp and snap
 * thresholds mirror Fenix's ViewYTranslator for a top and bottom toolbar; the vertical clipping
 * mirrors EngineViewClippingBehavior; touches map to the pane they land on.
 */
class SplitToolbarMotionTest {
    @Test
    fun `GIVEN a top toolbar WHEN the finger scrolls up or down THEN it translates between minus height and zero`() {
        val motion = SplitToolbarTranslation(SplitToolbarPosition.Top, height = 100)

        assertEquals(-30f, motion.translate(0f, distanceY = 30f), 0.001f)
        assertEquals(-10f, motion.translate(-30f, distanceY = -20f), 0.001f)
        assertEquals(-100f, motion.translate(-80f, distanceY = 50f), 0.001f)
        assertEquals(0f, motion.translate(-10f, distanceY = -50f), 0.001f)
        assertEquals(-100f, motion.translate(-100f, distanceY = 200f), 0.001f)
        assertEquals(0f, motion.translate(0f, distanceY = -200f), 0.001f)
    }

    @Test
    fun `GIVEN a bottom toolbar WHEN the finger scrolls up or down THEN it translates between zero and height`() {
        val motion = SplitToolbarTranslation(SplitToolbarPosition.Bottom, height = 100)

        assertEquals(30f, motion.translate(0f, distanceY = 30f), 0.001f)
        assertEquals(10f, motion.translate(30f, distanceY = -20f), 0.001f)
        assertEquals(100f, motion.translate(80f, distanceY = 50f), 0.001f)
        assertEquals(0f, motion.translate(10f, distanceY = -50f), 0.001f)
        assertEquals(100f, motion.translate(100f, distanceY = 200f), 0.001f)
        assertEquals(0f, motion.translate(0f, distanceY = -200f), 0.001f)
    }

    @Test
    fun `GIVEN a top toolbar THEN it snaps to expanded at half height or closer and hidden past half like Fenix`() {
        val motion = SplitToolbarTranslation(SplitToolbarPosition.Top, height = 100)

        assertEquals(0f, motion.snapTarget(0f), 0.001f)
        assertEquals(0f, motion.snapTarget(-49f), 0.001f)
        assertEquals(0f, motion.snapTarget(-50f), 0.001f)
        assertEquals(-100f, motion.snapTarget(-51f), 0.001f)
        assertEquals(-100f, motion.snapTarget(-100f), 0.001f)
    }

    @Test
    fun `GIVEN a bottom toolbar THEN it snaps hidden at half height or more and expanded below half like Fenix`() {
        val motion = SplitToolbarTranslation(SplitToolbarPosition.Bottom, height = 100)

        assertEquals(0f, motion.snapTarget(0f), 0.001f)
        assertEquals(0f, motion.snapTarget(49f), 0.001f)
        assertEquals(100f, motion.snapTarget(50f), 0.001f)
        assertEquals(100f, motion.snapTarget(51f), 0.001f)
        assertEquals(100f, motion.snapTarget(100f), 0.001f)
    }

    @Test
    fun `WHEN the toolbar translates THEN the vertical clipping follows Fenix formula including small remainders`() {
        assertEquals(0, splitVerticalClipping(0f, 0f, topToolbarHeight = 50, bottomToolbarHeight = 30))
        assertEquals(-30, splitVerticalClipping(0f, 30f, topToolbarHeight = 50, bottomToolbarHeight = 30))
        assertEquals(-50, splitVerticalClipping(-50f, 0f, topToolbarHeight = 50, bottomToolbarHeight = 0))
        assertEquals(-30, splitVerticalClipping(-20f, 10f, topToolbarHeight = 50, bottomToolbarHeight = 30))
        // Within two pixels of fully hidden counts as fully hidden (Fenix bug 2005988).
        assertEquals(-50, splitVerticalClipping(-48f, 0f, topToolbarHeight = 50, bottomToolbarHeight = 0))
        assertEquals(-80, splitVerticalClipping(-50f, 30f, topToolbarHeight = 50, bottomToolbarHeight = 30))
        assertEquals(-47, splitVerticalClipping(-47f, 0f, topToolbarHeight = 50, bottomToolbarHeight = 0))
    }

    @Test
    fun `GIVEN a toolbar layout gravity THEN it sits at top or bottom from the vertical gravity and its place`() {
        assertEquals(SplitToolbarPosition.Top, splitToolbarPositionForGravity(Gravity.TOP, top = 0, height = 100, parentHeight = 800))
        assertEquals(
            SplitToolbarPosition.Bottom,
            splitToolbarPositionForGravity(Gravity.BOTTOM, top = 700, height = 100, parentHeight = 800),
        )
        assertEquals(
            SplitToolbarPosition.Top,
            splitToolbarPositionForGravity(Gravity.TOP or Gravity.START, top = 0, height = 100, parentHeight = 800),
        )
        assertEquals(
            SplitToolbarPosition.Bottom,
            splitToolbarPositionForGravity(Gravity.BOTTOM or Gravity.END, top = 700, height = 100, parentHeight = 800),
        )
        assertEquals(SplitToolbarPosition.Top, splitToolbarPositionForGravity(Gravity.NO_GRAVITY, top = 0, height = 100, parentHeight = 800))
        assertEquals(SplitToolbarPosition.Bottom, splitToolbarPositionForGravity(Gravity.NO_GRAVITY, top = 700, height = 100, parentHeight = 800))
    }

    @Test
    fun `GIVEN the split layout WHEN a touch x lies on a pane THEN it maps to that pane and gutters map to none`() {
        val layout =
            splitPaneLayout(
                areaLeft = 0,
                areaTop = 0,
                areaWidth = 1000,
                areaHeight = 800,
                ratio = 0.5f,
                gutterWidth = 16,
                headerHeight = 0,
            )!!

        assertEquals(0, splitPaneUnderTouch(0f, layout))
        assertEquals(0, splitPaneUnderTouch(300f, layout))
        assertEquals(0, splitPaneUnderTouch(491.9f, layout))
        assertNull(splitPaneUnderTouch(492f, layout))
        assertNull(splitPaneUnderTouch(500f, layout))
        assertNull(splitPaneUnderTouch(507.9f, layout))
        assertEquals(1, splitPaneUnderTouch(508f, layout))
        assertEquals(1, splitPaneUnderTouch(999f, layout))
        assertNull(splitPaneUnderTouch(-1f, layout))
        assertNull(splitPaneUnderTouch(1000f, layout))
    }

    @Test
    fun `GIVEN a pane forwards its touches THEN that pane drives the toolbar even over the other side`() {
        assertEquals(1, splitToolbarTouchPane(forwardedPane = 1, x = 100f) { 0 })
        assertEquals(0, splitToolbarTouchPane(forwardedPane = 0, x = 600f) { 1 })
        assertEquals(2, splitToolbarTouchPane(forwardedPane = 2, x = 600f) { 1 })
        assertNull(splitToolbarTouchPane(forwardedPane = 3, x = 600f) { 1 })
        assertEquals(1, splitToolbarTouchPane(forwardedPane = null, x = 600f) { 1 })
        assertEquals(0, splitToolbarTouchPane(forwardedPane = null, x = 100f) { 0 })
        assertNull(splitToolbarTouchPane(forwardedPane = null, x = 350f) { null })
    }

    @Test
    fun `GIVEN a three-pane layout WHEN a touch lands on a card THEN it maps to that pane in both orientations`() {
        val row =
            splitLayout(
                orientation = SplitOrientation.Horizontal,
                areaLeft = 0,
                areaTop = 0,
                areaWidth = 1000,
                areaHeight = 800,
                ratios = equalSplitRatios(3),
                gutterWidth = 16,
                headerHeight = 0,
            )!!
        val column =
            splitLayout(
                orientation = SplitOrientation.Vertical,
                areaLeft = 0,
                areaTop = 0,
                areaWidth = 1000,
                areaHeight = 900,
                ratios = equalSplitRatios(3),
                gutterWidth = 16,
                headerHeight = 0,
            )!!

        assertEquals(0, splitPaneUnderTouch(100f, 100f, row))
        assertNull(splitPaneUnderTouch(330f, 100f, row))
        assertEquals(1, splitPaneUnderTouch(400f, 100f, row))
        assertEquals(2, splitPaneUnderTouch(900f, 100f, row))
        assertEquals(0, splitPaneUnderTouch(100f, 100f, column))
        assertNull(splitPaneUnderTouch(100f, 300f, column))
        assertEquals(1, splitPaneUnderTouch(100f, 400f, column))
        assertEquals(2, splitPaneUnderTouch(100f, 800f, column))
        assertEquals(2, splitToolbarTouchPane(forwardedPane = 2, x = 100f, y = 100f) { _, _ -> 0 })
    }

    @Test
    fun `WHEN either scroll direction is possible THEN the pane counts as scrollable for the toolbar`() {
        assertTrue(splitPaneScrolls(canScrollToTop = true, canScrollToBottom = false))
        assertTrue(splitPaneScrolls(canScrollToTop = false, canScrollToBottom = true))
        assertTrue(splitPaneScrolls(canScrollToTop = true, canScrollToBottom = true))
        assertFalse(splitPaneScrolls(canScrollToTop = false, canScrollToBottom = false))
    }

    @Test
    fun `GIVEN a top toolbar with the split area at full height THEN expanded starts below and hidden fills the top`() {
        val expanded = splitToolbarGeometry(SplitToolbarPosition.Top, topToolbarHeight = 64, bottomToolbarHeight = 0, translationY = 0f)
        assertEquals(64f, expanded.cardTranslationY, 0.001f)
        assertEquals(0, expanded.verticalClipping)
        assertEquals(64, expanded.maxHeight)

        val hidden = splitToolbarGeometry(SplitToolbarPosition.Top, topToolbarHeight = 64, bottomToolbarHeight = 0, translationY = -64f)
        assertEquals(0f, hidden.cardTranslationY, 0.001f)
        assertEquals(-64, hidden.verticalClipping)
        assertEquals(64, hidden.maxHeight)

        val half = splitToolbarGeometry(SplitToolbarPosition.Top, topToolbarHeight = 64, bottomToolbarHeight = 0, translationY = -32f)
        assertEquals(32f, half.cardTranslationY, 0.001f)
        assertEquals(-32, half.verticalClipping)
    }

    @Test
    fun `GIVEN a bottom toolbar THEN the split area does not translate and only the page clipping follows`() {
        val expanded = splitToolbarGeometry(SplitToolbarPosition.Bottom, topToolbarHeight = 0, bottomToolbarHeight = 64, translationY = 0f)
        assertEquals(0f, expanded.cardTranslationY, 0.001f)
        assertEquals(0, expanded.verticalClipping)
        assertEquals(64, expanded.maxHeight)

        val hidden = splitToolbarGeometry(SplitToolbarPosition.Bottom, topToolbarHeight = 0, bottomToolbarHeight = 64, translationY = 64f)
        assertEquals(0f, hidden.cardTranslationY, 0.001f)
        assertEquals(-64, hidden.verticalClipping)
        assertEquals(64, hidden.maxHeight)
    }

    @Test
    fun `GIVEN a bottom toolbar floating over the panes THEN the pane cards keep their full bounds`() {
        val expanded = splitToolbarGeometry(SplitToolbarPosition.Bottom, topToolbarHeight = 0, bottomToolbarHeight = 64, translationY = 0f)
        val half = splitToolbarGeometry(SplitToolbarPosition.Bottom, topToolbarHeight = 0, bottomToolbarHeight = 64, translationY = 20f)
        val hidden = splitToolbarGeometry(SplitToolbarPosition.Bottom, topToolbarHeight = 0, bottomToolbarHeight = 64, translationY = 64f)
        val top = splitToolbarGeometry(SplitToolbarPosition.Top, topToolbarHeight = 64, bottomToolbarHeight = 0, translationY = -20f)

        // A floating bottom toolbar overlays the panes without moving or clipping their chrome;
        // the top toolbar still moves the split area as before.
        assertEquals(0f, expanded.cardTranslationY, 0.001f)
        assertEquals(0f, half.cardTranslationY, 0.001f)
        assertEquals(0f, hidden.cardTranslationY, 0.001f)
        assertEquals(44f, top.cardTranslationY, 0.001f)
    }

    @Test
    fun `GIVEN a fixed toolbar THEN the pane area reserves its visible top or bottom band over the saved margins`() {
        assertEquals(
            136 to 0,
            splitFixedToolbarInsets(
                contentTop = 0,
                contentBottom = 1600,
                savedTop = 0,
                savedBottom = 0,
                toolbars = listOf(SplitToolbarBand(top = 0, bottom = 136)),
            ),
        )
        assertEquals(
            0 to 136,
            splitFixedToolbarInsets(
                contentTop = 0,
                contentBottom = 1600,
                savedTop = 0,
                savedBottom = 0,
                toolbars = listOf(SplitToolbarBand(top = 1464, bottom = 1600)),
            ),
        )
        assertEquals(
            100 to 136,
            splitFixedToolbarInsets(
                contentTop = 0,
                contentBottom = 1600,
                savedTop = 100,
                savedBottom = 0,
                toolbars = listOf(SplitToolbarBand(top = 0, bottom = 80), SplitToolbarBand(top = 1464, bottom = 1600)),
            ),
        )
    }

    @Test
    fun `GIVEN fixed toolbar bands offscreen or empty THEN they add no space and padding is respected`() {
        assertEquals(
            130 to 0,
            splitFixedToolbarInsets(
                contentTop = 20,
                contentBottom = 1580,
                savedTop = 0,
                savedBottom = 0,
                toolbars = listOf(SplitToolbarBand(top = 20, bottom = 150)),
            ),
        )
        assertEquals(
            0 to 0,
            splitFixedToolbarInsets(
                contentTop = 0,
                contentBottom = 1600,
                savedTop = 0,
                savedBottom = 0,
                toolbars =
                    listOf(
                        SplitToolbarBand(top = -200, bottom = -100),
                        SplitToolbarBand(top = 1700, bottom = 1800),
                        SplitToolbarBand(top = 100, bottom = 100),
                    ),
            ),
        )
    }

    @Test
    fun `WHEN the toolbar state repeats THEN the engine clipping applier skips unchanged IPC calls until reset`() {
        val maxCalls = mutableListOf<Int>()
        val clipCalls = mutableListOf<Int>()
        val applier = SplitEngineClippingApplier(setMaxHeight = { maxCalls += it }, setClipping = { clipCalls += it })

        applier.apply(maxHeight = 64, clipping = 0)
        applier.apply(maxHeight = 64, clipping = 0)
        applier.apply(maxHeight = 64, clipping = -32)
        applier.apply(maxHeight = 0, clipping = 0)

        assertEquals(listOf(64, 0), maxCalls)
        assertEquals(listOf(0, -32, 0), clipCalls)

        applier.reset()
        applier.apply(maxHeight = 0, clipping = 0)
        assertEquals(listOf(64, 0, 0), maxCalls)
        assertEquals(listOf(0, -32, 0, 0), clipCalls)
    }

    @Test
    fun `GIVEN the Animation setting THEN only Full animates the toolbar snap and Reduced or Off snaps at once`() {
        assertTrue(splitToolbarSnapAnimates(AnimationLevel.Full))
        assertFalse(splitToolbarSnapAnimates(AnimationLevel.Reduced))
        assertFalse(splitToolbarSnapAnimates(AnimationLevel.Off))
    }

    private fun splitGeometry(
        orientation: SplitOrientation,
        panes: Int,
    ): SplitLayout =
        splitLayout(
            orientation = orientation,
            areaLeft = 0,
            areaTop = 0,
            areaWidth = 1000,
            areaHeight = 1600,
            ratios = if (panes == 2) listOf(0.5f) else equalSplitRatios(3),
            gutterWidth = 16,
            headerHeight = 0,
        )!!

    @Test
    fun `GIVEN horizontal and vertical splits with two or three panes THEN every pane outline spans its full card behind the toolbar`() {
        val layouts =
            listOf(
                splitGeometry(SplitOrientation.Vertical, panes = 2),
                splitGeometry(SplitOrientation.Vertical, panes = 3),
                splitGeometry(SplitOrientation.Horizontal, panes = 2),
                splitGeometry(SplitOrientation.Horizontal, panes = 3),
            )

        layouts.forEach { layout ->
            layout.panes.forEach { pane ->
                val outline =
                    splitPaneChromeOutline(
                        width = pane.card.width.toFloat(),
                        height = pane.card.height.toFloat(),
                        stroke = 4f,
                    )!!
                assertEquals(2f, outline.left, 0.001f)
                assertEquals(2f, outline.top, 0.001f)
                assertEquals(pane.card.width - 2f, outline.right, 0.001f)
                assertEquals(pane.card.height - 2f, outline.bottom, 0.001f)
            }
        }
    }

    @Test
    fun `GIVEN a nested three-pane split THEN each pane outline spans its full card bounds`() {
        val tree =
            SplitNode.Branch(
                orientation = SplitOrientation.Horizontal,
                first = SplitNode.Pane("a"),
                second = SplitNode.Branch(SplitOrientation.Vertical, SplitNode.Pane("b"), SplitNode.Pane("c"), 0.5f),
                weight = 0.4f,
            )
        val layout = splitTreeLayout(tree, 0, 0, 1000, 900, 16, 0)!!

        assertEquals(3, layout.panes.size)
        layout.panes.forEach { pane ->
            val outline =
                splitPaneChromeOutline(
                    width = pane.card.width.toFloat(),
                    height = pane.card.height.toFloat(),
                    stroke = 4f,
                )!!
            assertEquals(pane.card.height - 2f, outline.bottom, 0.001f)
            assertEquals(pane.card.width - 2f, outline.right, 0.001f)
        }
    }
}
