/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** Device-test feedback: on web pages the Sidebar got the status bar's height twice. */
class SidebarInsetsTest {
    @Test
    fun `GIVEN Fenix already pads the content below the status bar THEN the Sidebar adds nothing more`() {
        // Home screen: edge to edge, the Sidebar starts at the window's top.
        assertEquals(60f, remainingInset(insetPx = 60f, gapToWindowEdgePx = 0f))
        // Web page: Fenix's content padding already put the Sidebar below the status bar.
        assertEquals(0f, remainingInset(insetPx = 60f, gapToWindowEdgePx = 60f))
        assertEquals(0f, remainingInset(insetPx = 60f, gapToWindowEdgePx = 72f))
        // Partly covered: only the rest.
        assertEquals(20f, remainingInset(insetPx = 60f, gapToWindowEdgePx = 40f))
    }

    @Test
    fun `GIVEN a system bar hides and shows THEN the Sidebar keeps padding for the bar's resting size`() {
        // The tablet's navigation handle: 30 px resting, reported as 0 while hidden between touches.
        // The Sidebar pads by the resting size either way, or its bottom row jumps by 30 px.
        assertEquals(30, stableInset(visible = 0, resting = 30))
        assertEquals(30, stableInset(visible = 30, resting = 30))
        // A bar that is always visible passes through; no bar at all is no padding.
        assertEquals(60, stableInset(visible = 60, resting = 0))
        assertEquals(0, stableInset(visible = 0, resting = 0))
    }
}
