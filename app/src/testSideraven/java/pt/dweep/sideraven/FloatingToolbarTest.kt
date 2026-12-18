/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Ticket 22: the floating Zen toolbar pill's colours, capsule, margins and outer height. */
@RunWith(AndroidJUnit4::class)
class FloatingToolbarTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val light =
        lightColorScheme(
            surface = Color(0xFFEEEDF0),
            onSurface = Color(0xFF1D1C21),
            surfaceContainer = Color(0xFFE4E3E8),
            surfaceContainerHighest = Color(0xFFDCDBE0),
            outlineVariant = Color(0xFFD9D7DE),
        )
    private val dark =
        darkColorScheme(
            surface = Color(0xFF1C1B20),
            onSurface = Color(0xFFECEAF0),
            surfaceContainer = Color(0xFF242329),
            surfaceContainerHighest = Color(0xFF36353B),
            outlineVariant = Color(0xFF34333A),
        )

    @Test
    fun `WHEN the floating toolbar is light THEN the pill is the menu surface and the capsule is darker`() {
        val colors = floatingToolbarColors(light)

        assertEquals(light.surfaceContainer, colors.pill)
        assertEquals(light.surfaceContainerHighest, colors.urlCapsule)
        assertEquals(light.outlineVariant, colors.outline)
        assertEquals(1f, colors.pill.alpha)
        assertEquals(1f, colors.urlCapsule.alpha)
        assertTrue(colors.urlCapsule.luminance() < colors.pill.luminance())
    }

    @Test
    fun `WHEN the floating toolbar is dark THEN the pill keeps the menu surface and the capsule is lifted`() {
        val colors = floatingToolbarColors(dark)

        assertEquals(dark.surfaceContainer, colors.pill)
        assertEquals(dark.surfaceContainerHighest, colors.urlCapsule)
        assertEquals(dark.outlineVariant, colors.outline)
        assertTrue(colors.urlCapsule.luminance() > colors.pill.luminance())
    }

    @Test
    fun `WHEN the floating toolbar is in Private or Darkest THEN the scheme's own surface containers are used`() {
        val privateColors = floatingToolbarColors(mozilla.components.compose.base.theme.acornPrivateColorScheme())
        val darkestColors = floatingToolbarColors(mozilla.components.compose.base.theme.acornOledColorScheme())

        assertEquals(
            mozilla.components.compose.base.theme.acornPrivateColorScheme().surfaceContainer,
            privateColors.pill,
        )
        assertNotEquals(privateColors.pill, privateColors.urlCapsule)
        assertEquals(
            mozilla.components.compose.base.theme.acornOledColorScheme().surfaceContainer,
            darkestColors.pill,
        )
        assertNotEquals(darkestColors.pill, darkestColors.urlCapsule)
        assertEquals(1f, privateColors.pill.alpha)
        assertEquals(1f, darkestColors.pill.alpha)
    }

    @Test
    fun `GIVEN a Space frame WHEN the toolbar floats THEN the pill takes the frame's lifted container at its edge`() {
        val frame = SidebarFrameColors(top = 0xFF112233.toInt(), bottom = 0xFF445566.toInt())
        val topScheme = SidebarToolbarColors.toolbarScheme(dark, frame, bottom = false)
        val bottomScheme = SidebarToolbarColors.toolbarScheme(dark, frame, bottom = true)

        val top = floatingToolbarColors(topScheme)
        val bottom = floatingToolbarColors(bottomScheme)

        assertEquals(topScheme.surfaceContainer, top.pill)
        assertEquals(topScheme.surfaceContainerHighest, top.urlCapsule)
        assertEquals(bottomScheme.surfaceContainer, bottom.pill)
        assertEquals(bottomScheme.surfaceContainerHighest, bottom.urlCapsule)
        assertNotEquals(top.pill, bottom.pill)
    }

    @Test
    fun `GIVEN a transparent wallpaper surface WHEN the toolbar floats THEN the pill stays opaque`() {
        val transparent = light.copy(surface = Color.Transparent)
        val colors = floatingToolbarColors(transparent)

        assertEquals(1f, colors.pill.alpha)
        assertEquals(light.surfaceContainer, colors.pill)
        assertEquals(1f, colors.urlCapsule.alpha)
        assertEquals(light.surfaceContainerHighest, colors.urlCapsule)
    }

    @Test
    fun `GIVEN a custom tab colour WHEN the toolbar floats THEN the pill uses it and derives the capsule and outline`() {
        val custom = Color(0xFF336699)
        val colors = floatingToolbarColors(dark, customTabToolbar = custom)

        assertEquals(custom, colors.pill)
        assertEquals(lerp(custom, dark.onSurface, 0.14f), colors.urlCapsule)
        assertEquals(lerp(custom, dark.onSurface, 0.22f), colors.outline)
        assertEquals(1f, colors.pill.alpha)
    }

    @Test
    fun `GIVEN a transparent custom tab colour WHEN the toolbar floats THEN the pill falls back to the menu surface`() {
        val colors = floatingToolbarColors(dark, customTabToolbar = Color.Transparent)

        assertEquals(dark.surfaceContainer, colors.pill)
        assertEquals(dark.surfaceContainerHighest, colors.urlCapsule)
        assertEquals(dark.outlineVariant, colors.outline)
    }

    @Test
    fun `GIVEN a custom tab with no custom colour WHEN the toolbar floats THEN the capsule is derived from the pill`() {
        val colors = floatingToolbarColors(dark, customTab = true)

        assertEquals(dark.surfaceContainer, colors.pill)
        assertEquals(lerp(dark.surfaceContainer, dark.onSurface, 0.14f), colors.urlCapsule)
        assertEquals(lerp(dark.surfaceContainer, dark.onSurface, 0.22f), colors.outline)
        assertNotEquals(colors.pill, colors.urlCapsule)
    }

    @Test
    fun `THEN the floating toolbar adds twice its edge gap to the outer view height`() {
        assertEquals(16, floatingToolbarExtraHeightPx(density = 2f))
        assertEquals(12, floatingToolbarExtraHeightPx(density = 1.5f))
        assertEquals(8, floatingToolbarExtraHeightPx(density = 1f))
        assertEquals(0, floatingToolbarExtraHeightPx(density = 0f))
    }

    @Test
    fun `WHEN the floating toolbar wraps the browser toolbar THEN content sits inside the margins and capsule colour`() {
        var scheme: ColorScheme? = null
        composeRule.setContent {
            MaterialTheme(colorScheme = light) {
                FloatingToolbar {
                    scheme = MaterialTheme.colorScheme
                    Box(Modifier.fillMaxWidth().height(64.dp).testTag("pill-content"))
                }
            }
        }

        val root = composeRule.onRoot().getBoundsInRoot()
        val content = composeRule.onNodeWithTag("pill-content").getBoundsInRoot()

        assertEquals(8f, content.left.value, 0.01f)
        assertEquals(4f, content.top.value, 0.01f)
        assertEquals(root.right.value - 8f, content.right.value, 0.01f)
        assertEquals(64f, (content.bottom - content.top).value, 0.01f)
        assertEquals(Color.Transparent, scheme?.surface)
        assertEquals(light.surfaceContainerHighest, scheme?.surfaceContainerHighest)
    }
}
