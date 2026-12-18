/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui

import androidx.compose.ui.geometry.Rect
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import pt.dweep.sideraven.ui.menu.SideravenMenuAnchor
import pt.dweep.sideraven.ui.menu.SideravenMenuAnchors
import pt.dweep.sideraven.ui.menu.sideravenToolbarActionEndInsetPx

/** Per-window anchor registry for the Sideraven menu panel (menu 06). */
@RunWith(AndroidJUnit4::class)
class SideravenMenuAnchorsTest {
    @After
    fun tearDown() {
        SideravenMenuAnchors.clear()
    }

    @Test
    fun `anchors are kept per window so another toolbar cannot anchor this panel`() {
        val windowA = Any()
        val windowB = Any()

        SideravenMenuAnchors.setToolbarBounds(windowA, Rect(900f, 20f, 1100f, 100f), density = 2f)
        SideravenMenuAnchors.setToolbarBounds(windowB, Rect(200f, 40f, 360f, 112f), density = 2f)

        assertEquals(SideravenMenuAnchor(1004, 20, 1100, 100), SideravenMenuAnchors.toolbarMenuButton(windowA))
        assertEquals(SideravenMenuAnchor(264, 40, 360, 112), SideravenMenuAnchors.toolbarMenuButton(windowB))
        assertNull(SideravenMenuAnchors.toolbarMenuButton(Any()))
    }

    @Test
    fun `toolbar and sidebar anchors are separate and clear removes both for a window`() {
        val window = Any()
        val other = Any()
        SideravenMenuAnchors.setToolbarBounds(window, Rect(900f, 20f, 1100f, 100f), density = 2f)
        SideravenMenuAnchors.setSidebarAddressMenuBounds(window, Rect(400f, 1400f, 496f, 1496f))
        SideravenMenuAnchors.setSidebarAddressMenuBounds(other, Rect(100f, 300f, 196f, 396f))

        assertEquals(SideravenMenuAnchor(400, 1400, 496, 1496), SideravenMenuAnchors.sidebarAddressMenuButton(window))
        assertEquals(SideravenMenuAnchor(100, 300, 196, 396), SideravenMenuAnchors.sidebarAddressMenuButton(other))

        SideravenMenuAnchors.clear(window)

        assertNull(SideravenMenuAnchors.toolbarMenuButton(window))
        assertNull(SideravenMenuAnchors.sidebarAddressMenuButton(window))
        assertEquals(SideravenMenuAnchor(100, 300, 196, 396), SideravenMenuAnchors.sidebarAddressMenuButton(other))
    }

    @Test
    fun `WHEN the floating toolbar's end action is inset THEN the anchor shifts in from the toolbar end`() {
        val window = Any()
        SideravenMenuAnchors.setToolbarBounds(window, Rect(900f, 20f, 1100f, 100f), density = 2f, endInsetPx = 48f)

        assertEquals(SideravenMenuAnchor(956, 20, 1052, 100), SideravenMenuAnchors.toolbarMenuButton(window))
    }

    @Test
    fun `THEN the floating toolbar action inset follows Fenix's wide-screen padding only when adaptive`() {
        assertEquals(0f, sideravenToolbarActionEndInsetPx(widthPx = 1198, density = 2f, adaptive = true), 0.01f)
        assertEquals(48f, sideravenToolbarActionEndInsetPx(widthPx = 1200, density = 2f, adaptive = true), 0.01f)
        assertEquals(0f, sideravenToolbarActionEndInsetPx(widthPx = 1600, density = 2f, adaptive = false), 0.01f)
    }

    @Test
    fun `clear wipes both toolbar and sidebar anchors for every window`() {
        val window = Any()
        SideravenMenuAnchors.setToolbarBounds(window, Rect(900f, 20f, 1100f, 100f), density = 2f)
        SideravenMenuAnchors.setSidebarAddressMenuBounds(window, Rect(400f, 1400f, 496f, 1496f))

        SideravenMenuAnchors.clear()

        assertNull(SideravenMenuAnchors.toolbarMenuButton(window))
        assertNull(SideravenMenuAnchors.sidebarAddressMenuButton(window))
    }
}
