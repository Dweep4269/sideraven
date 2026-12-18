/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui.menu

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import kotlin.math.roundToInt
import pt.dweep.sideraven.AnimationLevel
import pt.dweep.sideraven.ui.LocalSidebarMotion
import pt.dweep.sideraven.ui.SidebarMotion

/** Provides the Sideraven Animations setting to the 3-dot menu panel (Full, Reduced or Off). */
@Composable
fun SideravenMenuMotionHost(
    animations: AnimationLevel,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalSidebarMotion provides SidebarMotion(animations),
        content = content,
    )
}

/**
 * Lets the menu host route Back, item navigation and other dismissals through the sheet's
 * animated close; before the sheet is attached the action runs at once.
 */
class SideravenMenuCloser {
    private var animatedClose: ((() -> Unit) -> Unit)? = null

    fun attach(animatedClose: (() -> Unit) -> Unit) {
        this.animatedClose = animatedClose
    }

    fun detach() {
        animatedClose = null
    }

    fun close(after: () -> Unit) {
        val close = animatedClose
        if (close != null) close(after) else after()
    }
}

/** The normalised point of a menu panel nearest the 3-dot button it grew from. */
@Immutable
data class SideravenMenuOrigin(
    val x: Float,
    val y: Float,
)

/**
 * The panel corner nearest [anchor] (the button's centre clamped into the panel rectangle), in
 * the panel's own 0..1 coordinates. Without an anchor the phone card grows from its bottom centre.
 */
fun sideravenMenuOrigin(
    panelX: Int,
    panelY: Int,
    panelWidthPx: Int,
    panelHeightPx: Int,
    anchor: SideravenMenuAnchor?,
): SideravenMenuOrigin {
    if (panelWidthPx <= 0 || panelHeightPx <= 0) return SideravenMenuOrigin(0.5f, 1f)
    if (anchor == null || !anchor.isValid) return SideravenMenuOrigin(0.5f, 1f)
    val pivotX = anchor.centerX.toFloat().coerceIn(panelX.toFloat(), (panelX + panelWidthPx).toFloat())
    val pivotY = anchor.centerY.toFloat().coerceIn(panelY.toFloat(), (panelY + panelHeightPx).toFloat())
    return SideravenMenuOrigin(
        x = (pivotX - panelX) / panelWidthPx,
        y = (pivotY - panelY) / panelHeightPx,
    )
}

/**
 * The Sideraven Compose panel owns its opening from the 3-dot anchor, so the bottom sheet's own
 * slide-in and drag behavior stay off.
 */
fun sideravenMenuAnimatesFromAnchor(): Boolean = true

/** The panel's scale at [progress] (0 hidden..1 open); moves only at Full animations. */
fun sideravenMenuPanelScale(progress: Float, moves: Boolean): Float =
    if (!moves) 1f else ENTER_SCALE + (1f - ENTER_SCALE) * progress.coerceIn(0f, 1f)

private const val ENTER_SCALE = 0.88f

/**
 * The drag-down-to-dismiss accumulator for the floating panel. Tablets never dismiss by drag, so
 * their compact panel keeps every swipe for its own list. Phones only see leftover downward scroll
 * from nested scroll once the inner list has nothing more to scroll in that direction; the drag
 * then has to pass [thresholdPx] to dismiss.
 */
internal class SideravenMenuDismissDrag(
    private val form: SideravenMenuForm,
    private val thresholdPx: Float,
) {
    private var draggedPx = 0f

    fun onAvailableScroll(availableYPx: Float, source: NestedScrollSource): Boolean {
        if (form != SideravenMenuForm.Phone) return false
        if (source != NestedScrollSource.UserInput) return false
        if (availableYPx < 0f) {
            reset()
            return false
        }
        draggedPx += availableYPx
        return if (draggedPx >= thresholdPx) {
            reset()
            true
        } else {
            false
        }
    }

    fun onGestureStart() {
        reset()
    }

    fun reset() {
        draggedPx = 0f
    }
}

/** Panel height in pixels when its content asks for [contentHeightPx]: at most the form's cap. */
internal fun sideravenMenuPanelHeight(
    windowHeightPx: Int,
    marginPx: Int,
    maxHeightFraction: Float,
    contentHeightPx: Int,
): Int =
    contentHeightPx.coerceIn(
        0,
        (windowHeightPx * maxHeightFraction).roundToInt()
            .coerceAtMost(windowHeightPx - 2 * marginPx)
            .coerceAtLeast(0),
    )
