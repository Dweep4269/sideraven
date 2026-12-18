/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import mozilla.components.browser.state.state.BrowserState
import mozilla.components.browser.state.state.createTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Stage G (ticket 23): split suspension while a pane's page is fullscreen and its restoration. */
class SplitFullscreenTest {
    private val pair = SplitGroup(listOf("a", "b"), SplitOrientation.Vertical, 0.42f)
    private val trio = SplitGroup(listOf("a", "b", "c"), SplitOrientation.Horizontal, listOf(0.25f, 0.7f))

    @Test
    fun `whichever pane of the group goes fullscreen identifies its index and suspends the split`() {
        val main = splitFullscreenSuspension(pair, "a", setOf("a"))!!
        assertEquals(0, main.paneIndex)
        assertEquals(pair, main.group)
        assertEquals("a", main.focusedTabId)

        val extra = splitFullscreenSuspension(trio, "b", setOf("b"))!!
        assertEquals(1, extra.paneIndex)
        assertEquals(trio, extra.group)
        assertEquals("b", extra.focusedTabId)

        val third = splitFullscreenSuspension(trio, "c", setOf("c"))!!
        assertEquals(2, third.paneIndex)
    }

    @Test
    fun `no fullscreen pane or no group means the split is not suspended`() {
        assertNull(splitFullscreenSuspension(pair, "a", emptySet()))
        assertNull(splitFullscreenSuspension(pair, "a", setOf("outside")))
        assertNull(splitFullscreenSuspension(null, "a", setOf("a")))
    }

    @Test
    fun `restoring after fullscreen keeps orientation, ratios and a valid focused pane`() {
        val suspension = splitFullscreenSuspension(trio, "b", setOf("b"))!!

        val restored = suspension.restore(setOf("a", "b", "c"))
        assertEquals(trio, restored.group)
        assertEquals(SplitOrientation.Horizontal, restored.group.orientation)
        assertEquals(listOf(0.25f, 0.7f), restored.group.ratios)
        assertEquals("b", restored.focusedTabId)

        // If the previously focused pane disappeared meanwhile, focus falls back to a valid pane.
        val fallback = suspension.restore(setOf("a", "c"))
        assertEquals("a", fallback.focusedTabId)
        assertTrue(fallback.focusedTabId in trio.paneIds)
        assertNull(splitFullscreenSuspension(trio, "b", setOf("b"))!!.restore(emptySet()).focusedTabId)
    }

    @Test
    fun `fullscreen starting before the split is shown does nothing until the group appears`() {
        val a = createTab("https://a.example", id = "a")
        val b = createTab("https://b.example", id = "b").let { it.copy(content = it.content.copy(fullScreen = true)) }
        val state = BrowserState(tabs = listOf(a, b), selectedTabId = "a")

        // Fullscreen starts while the split is hidden/restoring: no stale enter decision.
        assertEquals(
            SplitFullscreenStep.None,
            splitFullscreenStep(shownGroup = null, state = state, fullScreen = true, currentIndex = null),
        )
        // Once the split shows, re-evaluation enters the fullscreen pane using the displayed group.
        val enter = splitFullscreenStep(shownGroup = pair, state = state, fullScreen = true, currentIndex = null)
        assertTrue(enter is SplitFullscreenStep.Enter)
        assertEquals(1, (enter as SplitFullscreenStep.Enter).index)
        assertEquals(pair, enter.suspension.group)
        assertEquals("a", enter.suspension.focusedTabId)
        // Already in that fullscreen pane: no repeat enter.
        assertEquals(
            SplitFullscreenStep.None,
            splitFullscreenStep(shownGroup = pair, state = state, fullScreen = true, currentIndex = 1),
        )
    }

    @Test
    fun `ending fullscreen exits and restores the split even after a hidden re-evaluation`() {
        val a = createTab("https://a.example", id = "a")
        val b = createTab("https://b.example", id = "b").let { it.copy(content = it.content.copy(fullScreen = false)) }
        val state = BrowserState(tabs = listOf(a, b), selectedTabId = "a")

        assertEquals(
            SplitFullscreenStep.Exit,
            splitFullscreenStep(shownGroup = pair, state = state, fullScreen = false, currentIndex = 1),
        )
        assertEquals(
            SplitFullscreenStep.None,
            splitFullscreenStep(shownGroup = pair, state = state, fullScreen = false, currentIndex = null),
        )
        // Hiding the split while fullscreen was active still exits cleanly and does not re-enter.
        assertEquals(
            SplitFullscreenStep.None,
            splitFullscreenStep(shownGroup = null, state = state, fullScreen = true, currentIndex = null),
        )
        assertEquals(
            SplitFullscreenStep.Exit,
            splitFullscreenStep(shownGroup = null, state = state, fullScreen = true, currentIndex = 1),
        )
        // Out-of-range fullscreen pane index (e.g. pane removed) still exits cleanly.
        assertEquals(
            SplitFullscreenStep.Exit,
            splitFullscreenStep(shownGroup = pair, state = state, fullScreen = false, currentIndex = 2),
        )
        assertEquals(
            SplitFullscreenStep.Enter(1, splitFullscreenSuspension(pair, "a", setOf("b"))!!),
            splitFullscreenStep(
                shownGroup = pair,
                state = BrowserState(
                    tabs = listOf(a, b.copy(content = b.content.copy(fullScreen = true))),
                    selectedTabId = "a",
                ),
                fullScreen = true,
                currentIndex = 2,
            ),
        )
    }
}
