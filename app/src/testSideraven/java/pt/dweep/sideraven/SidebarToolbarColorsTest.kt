/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ticket 26: the toolbar hook, the wallpaper transparency, and when the frame colours apply. */
class SidebarToolbarColorsTest {
    private val base = darkColorScheme()
    private val frame = SidebarFrameColors(top = 0xFF112233.toInt(), bottom = 0xFF445566.toInt())

    @Test
    fun `GIVEN a frame WHEN the toolbar is at the top THEN the surface takes the frame top`() {
        val scheme = SidebarToolbarColors.toolbarScheme(base, frame, bottom = false)

        assertEquals(Color(0xFF112233.toInt()), scheme.surface)
    }

    @Test
    fun `GIVEN a gradient frame WHEN the toolbar is at the bottom THEN the surface takes the frame bottom`() {
        val scheme = SidebarToolbarColors.toolbarScheme(base, frame, bottom = true)

        assertEquals(Color(0xFF445566.toInt()), scheme.surface)
    }

    @Test
    fun `GIVEN a frame WHEN the toolbar surface is set THEN its surface containers follow the frame, not the base neutrals`() {
        val bottom = SidebarToolbarColors.toolbarScheme(base, frame, bottom = true)
        val top = SidebarToolbarColors.toolbarScheme(base, frame, bottom = false)
        val bottomFrame = Color(0xFF445566.toInt())

        assertEquals(bottomFrame, bottom.surfaceContainerLowest)
        assertEquals(lerp(bottomFrame, base.onSurface, 0.06f), bottom.surfaceContainer)
        assertEquals(lerp(bottomFrame, base.onSurface, 0.10f), bottom.surfaceContainerHigh)
        assertEquals(lerp(bottomFrame, base.onSurface, 0.14f), bottom.surfaceContainerHighest)
        assertEquals(lerp(Color(0xFF112233.toInt()), base.onSurface, 0.14f), top.surfaceContainerHighest)
        assertNotEquals(base.surfaceContainerHighest, bottom.surfaceContainerHighest)
    }

    @Test
    fun `GIVEN no frame WHEN the hook runs THEN the base stays`() {
        val scheme = SidebarToolbarColors.toolbarScheme(base, null, bottom = false)

        assertEquals(base.surface, scheme.surface)
        assertEquals(base.surfaceContainerHighest, scheme.surfaceContainerHighest)
    }

    @Test
    fun `GIVEN a transparent base WHEN the hook runs THEN the wallpaper shows through`() {
        val transparent = base.copy(surface = Color.Transparent)

        val scheme = SidebarToolbarColors.toolbarScheme(transparent, frame, bottom = true)

        assertEquals(Color.Transparent, scheme.surface)
        assertEquals(transparent.surfaceContainerHighest, scheme.surfaceContainerHighest)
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
