/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui.menu

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import java.util.WeakHashMap
import kotlin.math.roundToInt

/**
 * Last measured bounds of the Fenix toolbar 3-dot buttons, keyed by the window root view. Keeping
 * one entry per window stops another window's or a disposed toolbar's button from anchoring the
 * panel; the entries are weak so a destroyed window can be collected.
 */
object SideravenMenuAnchors {
    private val toolbarAnchors = WeakHashMap<Any, SideravenMenuAnchor>()
    private val sidebarAnchors = WeakHashMap<Any, SideravenMenuAnchor>()

    /** The window root view for [context]'s Activity window, matching Compose's `LocalView.rootView`. */
    fun windowKey(context: Context): Any? {
        var current: Context? = context
        while (current != null) {
            if (current is Activity) return current.window?.decorView
            current = (current as? ContextWrapper)?.baseContext
        }
        return null
    }

    fun setSidebarAddressMenuBounds(window: Any?, bounds: Rect) {
        if (window == null) return
        val anchor = bounds.toAnchor()
        synchronized(this) { sidebarAnchors[window] = anchor }
    }

    fun setToolbarBounds(window: Any?, bounds: Rect, density: Float, endInsetPx: Float = 0f) {
        if (window == null) return
        // Known limitation: the 3-dot button is assumed to be the trailing 48dp slot of the
        // toolbar row; the panel clamps if a custom layout places it elsewhere.
        val buttonSize = (48f * density).roundToInt().coerceAtMost(bounds.width.roundToInt().coerceAtLeast(1))
        val leftBound = bounds.left.roundToInt()
        val right = (bounds.right - endInsetPx).coerceAtLeast(bounds.left).roundToInt()
        val anchor =
            SideravenMenuAnchor(
                left = (right - buttonSize).coerceAtLeast(leftBound),
                top = bounds.top.roundToInt(),
                right = right,
                bottom = bounds.bottom.roundToInt(),
            )
        synchronized(this) { toolbarAnchors[window] = anchor }
    }

    fun toolbarMenuButton(window: Any?): SideravenMenuAnchor? {
        if (window == null) return null
        return synchronized(this) { toolbarAnchors[window] }
    }

    fun sidebarAddressMenuButton(window: Any?): SideravenMenuAnchor? {
        if (window == null) return null
        return synchronized(this) { sidebarAnchors[window] }
    }

    fun clear(window: Any?) {
        if (window == null) return
        synchronized(this) {
            toolbarAnchors.remove(window)
            sidebarAnchors.remove(window)
        }
    }

    fun clear() {
        synchronized(this) {
            toolbarAnchors.clear()
            sidebarAnchors.clear()
        }
    }

    private fun Rect.toAnchor() =
        SideravenMenuAnchor(
            left = left.roundToInt(),
            top = top.roundToInt(),
            right = right.roundToInt(),
            bottom = bottom.roundToInt(),
        )
}

/** Screen-space bounds of a Compose layout, adding its root view's window position. */
internal fun sideravenScreenBounds(
    coordinates: LayoutCoordinates,
    view: View,
): Rect {
    val location = IntArray(2)
    view.getLocationOnScreen(location)
    val bounds = coordinates.boundsInRoot()
    val offsetX = location[0].toFloat()
    val offsetY = location[1].toFloat()
    return Rect(
        left = bounds.left + offsetX,
        top = bounds.top + offsetY,
        right = bounds.right + offsetX,
        bottom = bounds.bottom + offsetY,
    )
}

/**
 * The end inset of Fenix's composable toolbar's last action: on wide windows (>= 600dp, the
 * Material medium width class) `FullDisplayToolbar` adds 24dp horizontal padding around the row,
 * so the 3-dot action does not sit flush with the toolbar bounds. Zero on phones.
 */
internal fun sideravenToolbarActionEndInsetPx(
    widthPx: Int,
    density: Float,
    adaptive: Boolean,
): Float {
    if (!adaptive || density <= 0f) return 0f
    return if (widthPx / density >= 600f) 24f * density else 0f
}

/**
 * Wraps a Fenix toolbar composable to record the end (3-dot) button's screen-space rectangle.
 * The menu button is the end action of the toolbar row, one 48dp square at the row's end.
 */
@Composable
fun SideravenMenuAnchorTarget(
    modifier: Modifier = Modifier,
    adaptiveEndInset: Boolean = false,
    content: @Composable () -> Unit,
) {
    val view = LocalView.current
    val window = view.rootView
    val density = LocalDensity.current.density
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .onGloballyPositioned { coordinates ->
                    val endInset =
                        sideravenToolbarActionEndInsetPx(
                            widthPx = coordinates.size.width,
                            density = density,
                            adaptive = adaptiveEndInset,
                        )
                    SideravenMenuAnchors.setToolbarBounds(
                        window,
                        sideravenScreenBounds(coordinates, view),
                        density,
                        endInsetPx = endInset,
                    )
                },
    ) {
        content()
    }
}
