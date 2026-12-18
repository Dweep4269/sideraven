/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Ticket 14: the split group's backdrop is a translucent overlay over the Space-tinted Sidebar —
 * black (20-30%) on dark backgrounds, white at the same opacity on light ones — so the result is a
 * darker (or lighter) shade of the Space colour behind it, clearly distinct from the selected-row
 * highlight, with a pure-black fallback that still shows.
 */
class SplitGroupBackdropColorTest {
    private val darkSurface = Color(0xFF1C1B20)
    private val darkSelected = Color(0xFF2C2B31)
    private val peach = Color(0xFFF0A987)
    private val blue = Color(0xFFA6C1FF)
    private val lightSurface = Color(0xFFEEEDF0)
    private val ember = Color(0xFFA9502D)

    @Test
    fun `GIVEN the dark theme THEN the backdrop is a 20-30 percent black overlay that darkens what is behind it`() {
        val noTint = splitGroupBackdropColor(darkSurface, spaceColour = null, dark = true)
        val peachTint = splitGroupBackdropColor(darkSurface, spaceColour = peach, dark = true)
        val blueTint = splitGroupBackdropColor(darkSurface, spaceColour = blue, dark = true)

        for (overlay in listOf(noTint, peachTint, blueTint)) {
            assertEquals(Color.Black, overlay.copy(alpha = 1f))
            assertTrue("alpha ${overlay.alpha}", overlay.alpha in 0.20f..0.30f)
        }
        // It is the same overlay whatever the Space colour: the tint comes from the Sidebar behind it.
        assertEquals(noTint, peachTint)
        assertEquals(peachTint, blueTint)
        assertTrue(composite(peachTint, darkSurface).luminance() < darkSurface.luminance())
    }

    @Test
    fun `GIVEN the light theme THEN the backdrop is a white overlay of similar opacity that lightens what is behind it`() {
        val noTint = splitGroupBackdropColor(lightSurface, spaceColour = null, dark = false)
        val tinted = splitGroupBackdropColor(lightSurface, spaceColour = ember, dark = false)

        for (overlay in listOf(noTint, tinted)) {
            assertEquals(Color.White, overlay.copy(alpha = 1f))
            assertTrue("alpha ${overlay.alpha}", overlay.alpha in 0.20f..0.30f)
        }
        assertEquals(noTint, tinted)
        assertTrue(composite(tinted, lightSurface).luminance() > lightSurface.luminance())
    }

    @Test
    fun `WHEN the backdrop is compared with the selected-row highlight THEN the two colours differ clearly`() {
        val darkBackdrop = splitGroupBackdropColor(darkSurface, spaceColour = peach, dark = true)
        val lightBackdrop = splitGroupBackdropColor(lightSurface, spaceColour = ember, dark = false)
        val darkResult = composite(darkBackdrop, darkSurface)
        val lightResult = composite(lightBackdrop, lightSurface)

        assertNotEquals(darkSelected, darkResult)
        assertTrue(darkSelected.luminance() - darkResult.luminance() > 0.005f)
        assertNotEquals(Color.White, lightResult)
        assertTrue(Color.White.luminance() - lightResult.luminance() > 0.05f)
    }

    @Test
    fun `GIVEN Private Mode THEN the backdrop uses the plain surface and a dark overlay`() {
        val noTint = splitGroupBackdropColor(darkSurface, spaceColour = null, dark = true)
        val privateBackdrop = splitGroupBackdropColor(darkSurface, spaceColour = peach, dark = true, isPrivate = true)

        assertEquals(noTint, privateBackdrop)
        assertEquals(Color.Black, privateBackdrop.copy(alpha = 1f))
    }

    @Test
    fun `GIVEN pure black THEN the backdrop is a faint white lift that still shows against black`() {
        val backdrop = splitGroupBackdropColor(Color.Black, spaceColour = peach, dark = true, pureBlack = true)
        val result = composite(backdrop, Color.Black)

        assertEquals(Color.White, backdrop.copy(alpha = 1f))
        assertTrue("alpha ${backdrop.alpha}", backdrop.alpha in 0.04f..0.12f)
        assertTrue(result.luminance() > Color.Black.luminance())
        assertTrue(result.luminance() < darkSelected.luminance())
    }

    private fun composite(
        overlay: Color,
        base: Color,
    ): Color {
        val a = overlay.alpha
        return Color(
            red = base.red * (1f - a) + overlay.red * a,
            green = base.green * (1f - a) + overlay.green * a,
            blue = base.blue * (1f - a) + overlay.blue * a,
            alpha = 1f,
        )
    }
}
