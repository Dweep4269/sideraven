/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ticket 26: the toolbar hook, the wallpaper transparency, and when the frame colours apply. */
class SidebarToolbarColorsTest {
    private val base = darkColorScheme()

    @Test
    fun `GIVEN a frame surface WHEN the hook runs THEN the surface takes it`() {
        assertEquals(Color(0xFF112233.toInt()), SidebarToolbarColors.toolbarScheme(base, 0xFF112233.toInt()).surface)
    }

    @Test
    fun `GIVEN no frame surface WHEN the hook runs THEN the base stays`() {
        assertEquals(base.surface, SidebarToolbarColors.toolbarScheme(base, null).surface)
    }

    @Test
    fun `GIVEN a transparent base WHEN the hook runs THEN the wallpaper shows through`() {
        val transparent = base.copy(surface = Color.Transparent)

        assertEquals(Color.Transparent, SidebarToolbarColors.toolbarScheme(transparent, 0xFF112233.toInt()).surface)
    }

    @Test
    fun `GIVEN Rounded frame off THEN the frame colours do not apply, even while the Sidebar shows`() {
        val state = SidebarUiState(isVisible = true, isPrivate = false, tabs = emptyList(), look = SidebarLook(roundedFrame = false))

        assertFalse(state.framesContent)
    }

    @Test
    fun `GIVEN Rounded frame on THEN the frame colours apply while the Sidebar shows`() {
        val state = SidebarUiState(isVisible = true, isPrivate = false, tabs = emptyList(), look = SidebarLook(roundedFrame = true))

        assertTrue(state.framesContent)
    }
}
