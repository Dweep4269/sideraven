/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color

/**
 * Fenix's toolbar beside a Sidebar: it takes the Sidebar's surface colour, so the
 * toolbar is part of the frame and only the page is the rounded card. Fenix's toolbars call this
 * from one `SIDERAVEN-HOOK` each, where they build their colour scheme.
 */
object SidebarToolbarColors {
    /**
     * The scheme decision, apart from composition: [base] with [surface] when one is set.
     * A transparent [base] surface (Fenix's wallpaper look) always wins, so the wallpaper shows
     * through instead of a frame colour.
     */
    internal fun toolbarScheme(
        base: ColorScheme,
        surface: Int?,
    ): ColorScheme {
        // Fenix's wallpaper look: a transparent base lets the wallpaper through, frame or not.
        if (base.surface.alpha == 0f || surface == null) return base
        return base.copy(surface = Color(surface))
    }

    /** [base] with the Sidebar's surface, unless [customTab] (another app's tab has no Sidebar). */
    @Composable
    fun scheme(
        base: ColorScheme,
        customTab: Boolean = false,
    ): ColorScheme {
        val surface by SidebarGate.sidebarSurface.collectAsState()
        return toolbarScheme(base, if (customTab) null else surface)
    }
}
