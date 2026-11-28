/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Issue #18: the tray must be home whenever no animation will carry it home. */
class FlapTrayTest {
    @Test
    fun `GIVEN Collapsed Mode with the reveal closed THEN the tray snaps home`() {
        assertTrue(trayNeedsReset(isVisible = true, mode = SidebarMode.Collapsed, revealed = false))
    }

    @Test
    fun `GIVEN Collapsed Mode with the reveal open THEN the overlay carries the tray`() {
        assertFalse(trayNeedsReset(isVisible = true, mode = SidebarMode.Collapsed, revealed = true))
    }

    @Test
    fun `GIVEN Auto-Hide Mode closed THEN the overlay animates the dismissal`() {
        assertFalse(trayNeedsReset(isVisible = true, mode = SidebarMode.AutoHide, revealed = false))
    }

    @Test
    fun `GIVEN Auto-Hide Mode open THEN the overlay carries the tray`() {
        assertFalse(trayNeedsReset(isVisible = true, mode = SidebarMode.AutoHide, revealed = true))
    }

    @Test
    fun `GIVEN the Sidebar hidden THEN the tray snaps home`() {
        assertTrue(trayNeedsReset(isVisible = false, mode = SidebarMode.Collapsed, revealed = false))
    }
}
