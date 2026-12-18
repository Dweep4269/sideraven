/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/**
 * Fenix's toolbar beside a Sidebar: it takes the frame colour at the end it sits at (top or
 * bottom of a Space's gradient), so the toolbar is part of the frame and only the page is the
 * rounded card. Fenix's toolbars call this from one `SIDERAVEN-HOOK` each, where they build
 * their colour scheme.
 */
object SidebarToolbarColors {
    /**
     * The scheme decision, apart from composition: [base] with the frame colour at the toolbar's
     * position ([bottom] true takes the frame's bottom colour) and the toolbar's surface
     * containers lifted from that frame colour towards the on-surface tone so the page-origin pill
     * and other raised pieces match the Space. A transparent [base] surface (Fenix's wallpaper
     * look) always wins, so the wallpaper shows through instead of a frame colour.
     */
    internal fun toolbarScheme(
        base: ColorScheme,
        frame: SidebarFrameColors?,
        bottom: Boolean = false,
    ): ColorScheme {
        // Fenix's wallpaper look: a transparent base lets the wallpaper through, frame or not.
        if (base.surface.alpha == 0f || frame == null) return base
        val surface = Color(if (bottom) frame.bottom else frame.top)
        return base.copy(
            surface = surface,
            surfaceContainerLowest = surface,
            surfaceContainerLow = lerp(surface, base.onSurface, 0.03f),
            surfaceContainer = lerp(surface, base.onSurface, 0.06f),
            surfaceContainerHigh = lerp(surface, base.onSurface, 0.10f),
            surfaceContainerHighest = lerp(surface, base.onSurface, 0.14f),
        )
    }

    /** [base] with the frame colour at the toolbar's position, unless [customTab] (another app's tab has no Sidebar). */
    @Composable
    fun scheme(
        base: ColorScheme,
        customTab: Boolean = false,
        bottom: Boolean = false,
    ): ColorScheme {
        val frame by SidebarGate.sidebarFrame.collectAsState()
        return toolbarScheme(base, if (customTab) null else frame, bottom)
    }
}
