/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ticket 48: fast tab scrubbing geometry, target and domain rules. */
class TabScrubbingTest {
    @Test
    fun `finger travel maps to the same fraction of the list's scroll range`() {
        assertEquals(400f, scrubScrollDelta(dy = 100f, viewportHeightPx = 500f, maxScrollPx = 2000f), 0.001f)
        assertEquals(-200f, scrubScrollDelta(dy = -50f, viewportHeightPx = 500f, maxScrollPx = 2000f), 0.001f)
        assertEquals(0f, scrubScrollDelta(dy = 100f, viewportHeightPx = 500f, maxScrollPx = 0f), 0.001f)
        assertEquals(0f, scrubScrollDelta(dy = 100f, viewportHeightPx = 0f, maxScrollPx = 2000f), 0.001f)
    }

    @Test
    fun `scroll range is estimated from visible item spans and fits short lists at zero`() {
        val visible = (0 until 5).map { index -> ScrubItemSpan(index, offset = index * 96f, size = 96f) }

        assertEquals(1420f, scrubMaxScroll(viewportHeightPx = 500f, totalItemsCount = 20, visible = visible), 0.01f)
        assertEquals(0f, scrubMaxScroll(viewportHeightPx = 500f, totalItemsCount = 3, visible = visible.take(3)), 0.01f)
        assertEquals(0f, scrubMaxScroll(viewportHeightPx = 500f, totalItemsCount = 0, visible = visible), 0.01f)
        assertEquals(0f, scrubMaxScroll(viewportHeightPx = 500f, totalItemsCount = 20, visible = emptyList()), 0.01f)
    }

    @Test
    fun `the tab under the finger is the row whose span contains it`() {
        val tabs =
            listOf(
                ScrubTabSpan("t1", offset = 0f, size = 96f),
                ScrubTabSpan("t2", offset = 96f, size = 96f),
                ScrubTabSpan("t3", offset = 250f, size = 96f),
            )

        assertEquals("t1", scrubTabAt(tabs, fingerY = 10f))
        assertEquals("t2", scrubTabAt(tabs, fingerY = 96f))
        assertEquals("t3", scrubTabAt(tabs, fingerY = 300f))
        // A thin gap between rows snaps to the nearest row; a far blank area is null.
        val withGap =
            listOf(
                ScrubTabSpan("a", offset = 0f, size = 48f),
                ScrubTabSpan("b", offset = 50f, size = 48f),
            )
        assertEquals("a", scrubTabAt(withGap, fingerY = 48.25f))
        assertEquals("b", scrubTabAt(withGap, fingerY = 49.75f))
        assertEquals("t2", scrubTabAt(tabs, fingerY = 200f))
        assertNull(scrubTabAt(tabs, fingerY = 230f))
        assertNull(scrubTabAt(tabs, fingerY = 400f))
    }

    @Test
    fun `bubble sits on the inner edge and stays inside the viewport`() {
        // Left-docked Sidebar: bubble opens to the left of the edge.
        assertEquals(64f, scrubBubbleX(280f, 8f, bubbleWidth = 200f, dir = 1f, gap = 8f), 0.01f)
        // Right-docked Sidebar: bubble opens to the right of the edge.
        assertEquals(16f, scrubBubbleX(280f, 8f, bubbleWidth = 200f, dir = -1f, gap = 8f), 0.01f)
        // Never spills past the viewport.
        assertEquals(0f, scrubBubbleX(180f, 8f, bubbleWidth = 200f, dir = 1f, gap = 8f), 0.01f)

        assertEquals(0f, scrubBubbleTop(fingerY = 10f, bubbleHeight = 56f, viewportHeight = 500f), 0.01f)
        assertEquals(72f, scrubBubbleTop(fingerY = 100f, bubbleHeight = 56f, viewportHeight = 500f), 0.01f)
        assertEquals(444f, scrubBubbleTop(fingerY = 490f, bubbleHeight = 56f, viewportHeight = 500f), 0.01f)
    }

    @Test
    fun `pill sits in the lower half of the inner edge and stays above the buttons row`() {
        // Left-docked: inner edge is the right side; pill inset 4dp, 5dp wide.
        assertEquals(271f, scrubHandlePillX(viewportWidth = 280f, pillWidth = 5f, inset = 4f, dir = 1f), 0.01f)
        // Right-docked: inner edge is the left side.
        assertEquals(4f, scrubHandlePillX(viewportWidth = 280f, pillWidth = 5f, inset = 4f, dir = -1f), 0.01f)

        // 72% of 500 is 360; the pill is 32dp tall so its top is 344.
        assertEquals(360f, scrubHandleCenterY(viewportHeight = 500f, bottomInset = 0f, touchHeight = 64f), 0.01f)
        assertEquals(344f, scrubHandlePillY(500f, bottomInset = 0f, touchHeight = 64f, pillHeight = 32f), 0.01f)
        // A tall buttons row pulls it up just enough to stay clear (500 - 200 - 32).
        assertEquals(268f, scrubHandleCenterY(viewportHeight = 500f, bottomInset = 200f, touchHeight = 64f), 0.01f)
        assertEquals(0f, scrubHandleCenterY(viewportHeight = 0f, bottomInset = 0f, touchHeight = 64f), 0.01f)
    }

    @Test
    fun `the pill touch target is generous and only covers its edge area above the buttons row`() {
        val left = scrubHandleTouchRect(viewportWidth = 280f, viewportHeight = 500f, bottomInset = 0f, dir = 1f, touchWidth = 36f, touchHeight = 64f)
        assertEquals(244f, left.left, 0.01f)
        assertEquals(280f, left.right, 0.01f)
        assertEquals(328f, left.top, 0.01f)
        assertEquals(392f, left.bottom, 0.01f)
        assertTrue(scrubHandleHit(280f, 500f, 0f, 1f, 36f, 64f, x = 260f, y = 360f))
        assertFalse(scrubHandleHit(280f, 500f, 0f, 1f, 36f, 64f, x = 240f, y = 360f))
        assertFalse(scrubHandleHit(280f, 500f, 0f, 1f, 36f, 64f, x = 260f, y = 320f))

        val right = scrubHandleTouchRect(viewportWidth = 280f, viewportHeight = 500f, bottomInset = 0f, dir = -1f, touchWidth = 36f, touchHeight = 64f)
        assertEquals(0f, right.left, 0.01f)
        assertEquals(36f, right.right, 0.01f)

        // With a buttons row, the hit area stops above it.
        val aboveRow = scrubHandleTouchRect(viewportWidth = 280f, viewportHeight = 500f, bottomInset = 200f, dir = 1f, touchWidth = 36f, touchHeight = 64f)
        assertEquals(300f, aboveRow.bottom, 0.01f)
        assertFalse(scrubHandleHit(280f, 500f, 200f, 1f, 36f, 64f, x = 260f, y = 390f))
    }

    @Test
    fun `the pill trigger is bigger and keeps tab long-press and drag off the area around it`() {
        assertTrue(SCRUB_HANDLE_TOUCH_WIDTH_DP >= 48f)
        assertTrue(SCRUB_HANDLE_TOUCH_HEIGHT_DP >= 96f)
        // Inside the enlarged trigger, outside the old 36x64 target.
        assertTrue(
            scrubHandleHit(
                viewportWidth = 280f,
                viewportHeight = 500f,
                bottomInset = 0f,
                dir = 1f,
                touchWidth = SCRUB_HANDLE_TOUCH_WIDTH_DP,
                touchHeight = SCRUB_HANDLE_TOUCH_HEIGHT_DP,
                x = 230f,
                y = 315f,
            ),
        )
        // The pad around the trigger also blocks the row's long-press menu and Tab Drag.
        assertTrue(
            scrubHandleBlocksLongPress(
                viewportWidth = 280f,
                viewportHeight = 500f,
                bottomInset = 0f,
                dir = 1f,
                touchWidth = SCRUB_HANDLE_TOUCH_WIDTH_DP,
                touchHeight = SCRUB_HANDLE_TOUCH_HEIGHT_DP,
                pad = SCRUB_HANDLE_BLOCK_PAD_DP,
                x = 205f,
                y = 305f,
            ),
        )
        assertFalse(
            scrubHandleBlocksLongPress(
                viewportWidth = 280f,
                viewportHeight = 500f,
                bottomInset = 0f,
                dir = 1f,
                touchWidth = SCRUB_HANDLE_TOUCH_WIDTH_DP,
                touchHeight = SCRUB_HANDLE_TOUCH_HEIGHT_DP,
                pad = SCRUB_HANDLE_BLOCK_PAD_DP,
                x = 195f,
                y = 305f,
            ),
        )
    }

    @Test
    fun `holding the pill arms only after the hold threshold and with little movement`() {
        assertFalse(scrubHoldArmed(heldMs = 249L, travelPx = 0f, touchSlopPx = 8f))
        assertTrue(scrubHoldArmed(heldMs = 250L, travelPx = 0f, touchSlopPx = 8f))
        assertTrue(scrubHoldArmed(heldMs = 300L, travelPx = 8f, touchSlopPx = 8f))
        assertFalse(scrubHoldArmed(heldMs = 300L, travelPx = 8.5f, touchSlopPx = 8f))
    }

    @Test
    fun `the pill shows only when scrubbing is enabled and the list can scroll`() {
        assertTrue(scrubHandleVisible(enabled = true, canScroll = true))
        assertFalse(scrubHandleVisible(enabled = true, canScroll = false))
        assertFalse(scrubHandleVisible(enabled = false, canScroll = true))
    }

    @Test
    fun `bubble shows the host without www and keeps non-web addresses`() {
        assertEquals("example.com", scrubTabDomain("https://www.example.com/path?q=1"))
        assertEquals("docs.example.org", scrubTabDomain("http://docs.example.org:8080/page"))
        assertEquals("about:config", scrubTabDomain("about:config"))
        assertEquals("not a url", scrubTabDomain("not a url"))
    }

    @Test
    fun `bubble shows the trimmed tab title and falls back to the domain when blank`() {
        assertEquals("Example Page – Site", scrubTabTitle("  Example   Page \n\t – Site ", "https://www.example.com/path"))
        assertEquals("Example", scrubTabTitle("Example", "https://www.example.com"))
        assertEquals("example.com", scrubTabTitle("   \n\t ", "https://www.example.com/path"))
        assertEquals("", scrubTabTitle("", ""))
        assertEquals("example.com", scrubTabTitle("about:blank", "https://www.example.com/path"))
        assertEquals("about:config", scrubTabTitle("", "about:config"))
    }

    @Test
    fun `bubble visibility and haptic change follow the scrub state`() {
        assertTrue(scrubBubbleVisible(scrubbing = true, tabId = "t1"))
        assertFalse(scrubBubbleVisible(scrubbing = true, tabId = null))
        assertFalse(scrubBubbleVisible(scrubbing = false, tabId = "t1"))

        assertTrue(scrubTabChanged(previousId = "t1", currentId = "t2"))
        assertFalse(scrubTabChanged(previousId = "t1", currentId = "t1"))
        assertFalse(scrubTabChanged(previousId = null, currentId = "t2"))
        assertFalse(scrubTabChanged(previousId = "t1", currentId = null))
    }
}
