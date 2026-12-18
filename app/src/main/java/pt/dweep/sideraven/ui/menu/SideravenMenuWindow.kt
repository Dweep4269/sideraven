/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui.menu

import android.os.Build
import android.view.View
import android.view.Window
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/** Full-window sheet behavior sizes in pixels, derived from the dialog's own window and insets. */
data class SideravenMenuSheetMetrics(
    val maxWidthPx: Int,
    val maxHeightPx: Int,
    val peekHeightPx: Int,
)

/** Sizes the transparent sheet to the window frame minus the top and bottom system bar insets. */
fun sideravenMenuSheetMetrics(
    windowWidthPx: Int,
    windowHeightPx: Int,
    insetTopPx: Int,
    insetBottomPx: Int,
): SideravenMenuSheetMetrics {
    val width = windowWidthPx.coerceAtLeast(1)
    val height = (windowHeightPx - insetTopPx - insetBottomPx).coerceAtLeast(1)
    return SideravenMenuSheetMetrics(maxWidthPx = width, maxHeightPx = height, peekHeightPx = height)
}

/**
 * Converts a screen-space button anchor into the Compose root coordinates of the menu sheet,
 * whose window can be at a non-zero origin and can be narrower than the display in split-screen.
 */
fun sideravenMenuAnchorInWindow(
    anchor: SideravenMenuAnchor?,
    windowOriginX: Int,
    windowOriginY: Int,
): SideravenMenuAnchor? {
    if (anchor == null) return null
    return anchor.copy(
        left = anchor.left - windowOriginX,
        top = anchor.top - windowOriginY,
        right = anchor.right - windowOriginX,
        bottom = anchor.bottom - windowOriginY,
    )
}

/** Reads the sheet window's actual frame and system bar insets instead of display metrics. */
fun sideravenMenuSheetWindowMetrics(
    view: View,
    window: Window?,
): SideravenMenuSheetMetrics {
    var insets: androidx.core.graphics.Insets? = null
    val bounds =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && window != null) {
            val windowMetrics = window.windowManager.currentWindowMetrics
            insets =
                WindowInsetsCompat.toWindowInsetsCompat(windowMetrics.windowInsets)
                    .getInsets(WindowInsetsCompat.Type.systemBars())
            windowMetrics.bounds
        } else {
            val displayMetrics = view.resources.displayMetrics
            android.graphics.Rect(0, 0, displayMetrics.widthPixels, displayMetrics.heightPixels)
        }
    val systemBars =
        insets ?: ViewCompat.getRootWindowInsets(view)?.getInsets(WindowInsetsCompat.Type.systemBars())
    return sideravenMenuSheetMetrics(
        windowWidthPx = bounds.width(),
        windowHeightPx = bounds.height(),
        insetTopPx = systemBars?.top ?: 0,
        insetBottomPx = systemBars?.bottom ?: 0,
    )
}
