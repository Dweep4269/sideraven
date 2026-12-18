/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.animation.ValueAnimator
import android.content.Context
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.coordinatorlayout.widget.CoordinatorLayout
import kotlin.math.abs
import kotlin.math.roundToInt
import mozilla.components.concept.toolbar.ScrollableToolbar
import mozilla.components.ui.widgets.behavior.EngineViewScrollingBehavior

/** Where Fenix's dynamic toolbar sits in the browser layout. */
enum class SplitToolbarPosition {
    Top,
    Bottom,
}

/**
 * The dynamic toolbar's translation for one gesture (ticket 12). Mirrors Fenix's
 * ViewYTranslator: a top toolbar moves between -height and 0, a bottom toolbar between 0 and
 * +height, and a gesture's distanceY moves it the same way Fenix's strategies do.
 */
data class SplitToolbarTranslation(
    val position: SplitToolbarPosition,
    val height: Int,
) {
    /** The toolbar's translation after a finger movement of [distanceY] (Fenix's sign). */
    fun translate(
        current: Float,
        distanceY: Float,
    ): Float =
        when (position) {
            SplitToolbarPosition.Top -> (current - distanceY).coerceIn(-height.toFloat(), 0f)
            SplitToolbarPosition.Bottom -> (current + distanceY).coerceIn(0f, height.toFloat())
        }

    /** Where the toolbar snaps when the finger lifts: Fenix's half-height threshold and ties. */
    fun snapTarget(current: Float): Float =
        when (position) {
            SplitToolbarPosition.Top -> if (current >= -height / 2f) 0f else -height.toFloat()
            SplitToolbarPosition.Bottom -> if (current >= height / 2f) height.toFloat() else 0f
        }
}

/**
 * Fenix's EngineViewClippingBehavior formula: the vertical clipping passed to each pane's engine
 * view as the top and bottom toolbars translate, including the bug 2005988 small-remainder clamp.
 */
fun splitVerticalClipping(
    topTranslationY: Float,
    bottomTranslationY: Float,
    topToolbarHeight: Int,
    bottomToolbarHeight: Int,
): Int {
    val maxHeight = topToolbarHeight + bottomToolbarHeight
    val contentBottomClipping = (topTranslationY - bottomTranslationY).roundToInt()
    return if (abs(maxHeight + contentBottomClipping) in 0..2) -maxHeight else contentBottomClipping
}

/**
 * The split area's geometry for the dynamic toolbar: a top toolbar's split area lies at full
 * content height and both cards translate with the toolbar (below it when expanded, filling the
 * top when hidden); a bottom toolbar overlays and only the per-pane clipping changes.
 */
data class SplitToolbarGeometry(
    val position: SplitToolbarPosition,
    val topToolbarHeight: Int,
    val bottomToolbarHeight: Int,
    val translationY: Float,
) {
    val maxHeight: Int get() = topToolbarHeight + bottomToolbarHeight

    val cardTranslationY: Float
        get() =
            if (position == SplitToolbarPosition.Top) {
                (topToolbarHeight + translationY).coerceIn(0f, topToolbarHeight.toFloat())
            } else {
                0f
            }

    val verticalClipping: Int
        get() =
            splitVerticalClipping(
                topTranslationY = if (position == SplitToolbarPosition.Top) translationY else 0f,
                bottomTranslationY = if (position == SplitToolbarPosition.Bottom) translationY else 0f,
                topToolbarHeight = topToolbarHeight,
                bottomToolbarHeight = bottomToolbarHeight,
            )
}

/** Builds the split toolbar geometry for a toolbar at [position] whose view height is [height] less any other toolbar. */
fun splitToolbarGeometry(
    position: SplitToolbarPosition,
    topToolbarHeight: Int,
    bottomToolbarHeight: Int,
    translationY: Float,
): SplitToolbarGeometry = SplitToolbarGeometry(position, topToolbarHeight, bottomToolbarHeight, translationY)

/** Where a toolbar sits from its layout gravity (TOP or BOTTOM), falling back to its place in the layout. */
fun splitToolbarPositionForGravity(
    gravity: Int,
    top: Int,
    height: Int,
    parentHeight: Int,
): SplitToolbarPosition =
    when (gravity and Gravity.VERTICAL_GRAVITY_MASK) {
        Gravity.TOP -> SplitToolbarPosition.Top
        Gravity.BOTTOM -> SplitToolbarPosition.Bottom
        else -> if (top + height / 2 > parentHeight / 2) SplitToolbarPosition.Bottom else SplitToolbarPosition.Top
    }

/** The pane index under a touch at [x] in the legacy two-pane layout, or null over the gutter/outside the cards. */
fun splitPaneUnderTouch(
    x: Float,
    layout: SplitPaneLayout,
): Int? =
    when {
        x >= layout.mainCard.left && x < layout.mainCard.left + layout.mainCard.width -> 0
        x >= layout.paneCard.left && x < layout.paneCard.left + layout.paneCard.width -> 1
        else -> null
    }

/** The pane index under a touch at ([x], [y]) in the N-pane layout, or null over a gutter/outside the cards. */
fun splitPaneUnderTouch(
    x: Float,
    y: Float,
    layout: SplitLayout,
): Int? =
    layout.panes.indexOfFirst { pane ->
        val card = pane.card
        x >= card.left && x < card.left + card.width && y >= card.top && y < card.top + card.height
    }.takeIf { it >= 0 }

/**
 * Which pane a toolbar-driving touch belongs to. A pane that forwards its touches names itself
 * directly (so right-pane touches survive NestedGeckoView's requestDisallowInterceptTouchEvent);
 * layout-level touches fall back to [x] at [paneAtX].
 */
fun splitToolbarTouchPane(
    forwardedPane: Int?,
    x: Float,
    paneAtX: (Float) -> Int?,
): Int? =
    when {
        forwardedPane != null -> forwardedPane.takeIf { it in 0 until SPLIT_MAX_PANES }
        else -> paneAtX(x)
    }

/** The N-pane, two-axis form of [splitToolbarTouchPane]. */
fun splitToolbarTouchPane(
    forwardedPane: Int?,
    x: Float,
    y: Float,
    paneAt: (Float, Float) -> Int?,
): Int? =
    when {
        forwardedPane != null -> forwardedPane.takeIf { it in 0 until SPLIT_MAX_PANES }
        else -> paneAt(x, y)
    }

/** Fenix's scrollability check for a pane's engine view (either direction means the page scrolls). */
fun splitPaneScrolls(
    canScrollToTop: Boolean,
    canScrollToBottom: Boolean,
): Boolean = canScrollToTop || canScrollToBottom

/** A fixed toolbar's vertical band in browserLayout coordinates. */
data class SplitToolbarBand(
    val top: Int,
    val bottom: Int,
)

/**
 * The top and bottom space a fixed (non-dynamic) visible toolbar takes in the split layout: the
 * larger of the main page's saved margins and each visible toolbar band's overlap with the content
 * area, classified as top or bottom by the band's vertical midpoint. This keeps the panes clear of
 * a fixed toolbar even when its height is not part of swipeRefresh's saved margins.
 */
fun splitFixedToolbarInsets(
    contentTop: Int,
    contentBottom: Int,
    savedTop: Int,
    savedBottom: Int,
    toolbars: List<SplitToolbarBand>,
): Pair<Int, Int> {
    val contentCentre = contentTop + (contentBottom - contentTop) / 2
    var top = savedTop
    var bottom = savedBottom
    for (band in toolbars) {
        if (band.bottom <= band.top) continue
        if (band.bottom <= contentTop || band.top >= contentBottom) continue
        if ((band.top + band.bottom) / 2 < contentCentre) {
            top = maxOf(top, band.bottom - contentTop)
        } else {
            bottom = maxOf(bottom, contentBottom - band.top)
        }
    }
    return top to bottom
}

/** The top and bottom space the split pane area reserves around the panes (ticket 52). */
data class SplitPaneAreaInsets(
    val top: Int,
    val bottom: Int,
)

/**
 * The pane area's reserved top/bottom space for phone and tablet splits alike: a dynamic toolbar
 * overlays the full-height panes (no band), the Sidebar Address Bar layout ([toolbarHidden]) keeps
 * the header-only saved margins, and any other visible fixed toolbar reserves its bands.
 */
fun splitPaneAreaInsets(
    dynamicToolbar: Boolean,
    toolbarHidden: Boolean,
    headerOnlyTop: Int,
    headerOnlyBottom: Int,
    fixedTop: Int,
    fixedBottom: Int,
): SplitPaneAreaInsets =
    when {
        dynamicToolbar -> SplitPaneAreaInsets(0, 0)
        toolbarHidden -> SplitPaneAreaInsets(headerOnlyTop, headerOnlyBottom)
        else -> SplitPaneAreaInsets(fixedTop, fixedBottom)
    }

/** Whether leaving a split restores Fenix's swipeRefresh behavior: only when its toolbar is shown. */
fun splitToolbarRestoreSwipeBehavior(toolbarHidden: Boolean): Boolean = !toolbarHidden

/**
 * Applies dynamic toolbar max height and vertical clipping to one engine view, skipping repeated
 * calls with the same values so per-frame toolbar motion does not spam engine IPC.
 */
class SplitEngineClippingApplier(
    private val setMaxHeight: (Int) -> Unit,
    private val setClipping: (Int) -> Unit,
) {
    private var appliedMaxHeight: Int? = null
    private var appliedClipping: Int? = null

    fun apply(
        maxHeight: Int,
        clipping: Int,
    ) {
        if (appliedMaxHeight != maxHeight) {
            appliedMaxHeight = maxHeight
            setMaxHeight(maxHeight)
        }
        if (appliedClipping != clipping) {
            appliedClipping = clipping
            setClipping(clipping)
        }
    }

    /** Forgets the applied values so the next apply always reaches the engine (e.g. after a reset). */
    fun reset() {
        appliedMaxHeight = null
        appliedClipping = null
    }
}

/** The toolbar snap animates at Full motion only; Reduced and Off snap at once (Sideraven's Animations setting). */
fun splitToolbarSnapAnimates(level: AnimationLevel): Boolean = level == AnimationLevel.Full

private const val SPLIT_TOOLBAR_SNAP_DURATION_MS = 150L

/**
 * Sideraven's dynamic toolbar driver while split is displayed with Fenix's toolbar visible
 * (ticket 12). It sits as a [CoordinatorLayout.Behavior] on the toolbar view, observes every touch
 * in the browser layout without consuming it, translates the whole toolbar view with the finger
 * over the touched pane's engine view, and snaps it hidden/shown with Fenix's own animation.
 * Fenix's single-tab scrolling behavior on the toolbar and the EngineViewClippingBehavior on
 * swipeRefresh are saved and taken out of the loop while active, then restored.
 */
class SplitToolbarMotion(
    private val swipeRefresh: View,
    private val animations: () -> AnimationLevel,
    private val paneUnderTouch: (Float, Float) -> Int?,
    private val canScrollPane: (Int) -> Boolean,
    private val onChanged: () -> Unit,
) {
    var toolbarView: View? = null
        private set

    var position: SplitToolbarPosition = SplitToolbarPosition.Top
        private set

    var toolbarHeight: Int = 0
        private set

    var translationY: Float = 0f
        private set

    val isActive: Boolean get() = toolbarView != null

    private var behavior: SplitToolbarBehavior? = null
    private var savedToolbarBehavior: CoordinatorLayout.Behavior<View>? = null
    private var savedSwipeBehavior: CoordinatorLayout.Behavior<View>? = null
    private var savedSwipeBehaviorPresent = false
    private var animator: ValueAnimator? = null
    private var gestureDetector: GestureDetector? = null
    private var observing = false
    private var activePane: Int? = null
    private var scrolled = false
    private var resumePane: Int? = null

    /** Makes [view] the driven toolbar, replacing any previous one. Returns false if it has no CoordinatorLayout params. */
    fun activate(
        view: View,
        toolbar: ScrollableToolbar,
        newPosition: SplitToolbarPosition,
        newHeight: Int,
    ): Boolean {
        if (isActive) deactivate(restoreSwipeBehavior = true)
        val params = view.layoutParams as? CoordinatorLayout.LayoutParams ?: return false
        val swipeParams = swipeRefresh.layoutParams as? CoordinatorLayout.LayoutParams ?: return false
        toolbarView = view
        position = newPosition
        toolbarHeight = newHeight
        translationY = 0f
        savedToolbarBehavior = params.behavior
        // Stop Fenix's own expansion animation, then take its behavior out of the loop. The
        // toolbar stays expanded at rest for the split layout.
        if (savedToolbarBehavior is EngineViewScrollingBehavior) toolbar.expand()
        view.translationY = 0f
        val newBehavior = SplitToolbarBehavior(view.context)
        behavior = newBehavior
        params.behavior = newBehavior
        view.layoutParams = params

        savedSwipeBehavior = swipeParams.behavior
        savedSwipeBehaviorPresent = true
        swipeParams.behavior = null
        swipeRefresh.layoutParams = swipeParams

        gestureDetector = createGestureDetector(view.context)
        observing = false
        activePane = null
        scrolled = false
        resumePane = null
        onChanged()
        return true
    }

    /**
     * Ensures the current dynamic toolbar is driven. Returns true while active. [restoreSwipeBehavior]
     * false when the toolbar is hidden in the Sidebar layout, where Fenix keeps swipeRefresh's
     * behavior null itself.
     */
    fun sync(
        view: View?,
        toolbar: ScrollableToolbar?,
        newPosition: SplitToolbarPosition,
        newHeight: Int,
        restoreSwipeBehavior: Boolean = true,
    ): Boolean {
        if (view == null || toolbar == null || newHeight <= 0) {
            deactivate(restoreSwipeBehavior)
            return false
        }
        val current = toolbarView
        if (isActive && current === view && position == newPosition && toolbarHeight == newHeight) {
            val params = view.layoutParams as? CoordinatorLayout.LayoutParams
            if (params == null) {
                deactivate(restoreSwipeBehavior)
                return false
            }
            if (params.behavior !== behavior) {
                // Fenix replaced the toolbar behavior underneath us: save the new one and reattach.
                savedToolbarBehavior = params.behavior
                params.behavior = behavior
                view.layoutParams = params
            }
            ensureSwipeBehaviorNull()
            return true
        }
        return activate(view, toolbar, newPosition, newHeight)
    }

    private fun ensureSwipeBehaviorNull() {
        val params = swipeRefresh.layoutParams as? CoordinatorLayout.LayoutParams ?: return
        if (params.behavior != null) {
            savedSwipeBehavior = params.behavior
            savedSwipeBehaviorPresent = true
            params.behavior = null
            swipeRefresh.layoutParams = params
        }
    }

    /**
     * Releases the driven toolbar. [restoreSwipeBehavior] true puts Fenix's EngineViewClippingBehavior
     * back on swipeRefresh; false leaves it null (the Sidebar layout hides the toolbar).
     */
    fun deactivate(restoreSwipeBehavior: Boolean) {
        if (!isActive) return
        cancelAnimator()
        observing = false
        activePane = null
        scrolled = false
        resumePane = null
        gestureDetector = null
        val view = toolbarView
        if (view != null) {
            view.translationY = 0f
            val params = view.layoutParams as? CoordinatorLayout.LayoutParams
            if (params != null) {
                params.behavior = savedToolbarBehavior
                view.layoutParams = params
            }
        }
        val swipeParams = swipeRefresh.layoutParams as? CoordinatorLayout.LayoutParams
        if (swipeParams != null) {
            swipeParams.behavior =
                if (restoreSwipeBehavior && savedSwipeBehaviorPresent) savedSwipeBehavior else null
            swipeRefresh.layoutParams = swipeParams
        }
        toolbarView = null
        behavior = null
        savedToolbarBehavior = null
        savedSwipeBehavior = null
        savedSwipeBehaviorPresent = false
        toolbarHeight = 0
        translationY = 0f
        onChanged()
    }

    /** The geometry for the current translation, or null while inactive. */
    fun geometry(): SplitToolbarGeometry? {
        if (!isActive) return null
        return splitToolbarGeometry(
            position = position,
            topToolbarHeight = if (position == SplitToolbarPosition.Top) toolbarHeight else 0,
            bottomToolbarHeight = if (position == SplitToolbarPosition.Bottom) toolbarHeight else 0,
            translationY = translationY,
        )
    }

    internal fun onTouchEvent(
        event: MotionEvent,
        forwardedPane: Int? = null,
    ) {
        if (toolbarView == null) return
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                observing = false
                activePane = null
                scrolled = false
                resumePane = null
                val pane = splitToolbarTouchPane(forwardedPane, event.x, event.y, paneUnderTouch) ?: return
                activePane = pane
                observing = true
                gestureDetector?.onTouchEvent(event)
            }

            MotionEvent.ACTION_MOVE -> {
                if (!observing || event.pointerCount > 1) return
                gestureDetector?.onTouchEvent(event)
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                if (!observing) return
                val pane = activePane
                observing = false
                activePane = null
                resumePane = pane
                if (scrolled) {
                    scrolled = false
                    snapImmediately()
                }
            }

            MotionEvent.ACTION_POINTER_UP -> {
                val pane = resumePane ?: return
                resumePane = null
                val view = toolbarView ?: return
                if (event.pointerCount != 2) return
                val remaining = if (event.actionIndex == 0) 1 else 0
                if (remaining >= event.pointerCount) return
                // The second finger lifted: restart the gesture with the remaining finger so it can
                // keep driving the toolbar without waiting for a fresh touch.
                gestureDetector = createGestureDetector(view.context)
                val down =
                    MotionEvent.obtain(
                        event.downTime,
                        event.eventTime,
                        MotionEvent.ACTION_DOWN,
                        event.getX(remaining),
                        event.getY(remaining),
                        event.metaState,
                    )
                gestureDetector?.onTouchEvent(down)
                down.recycle()
                activePane = pane
                observing = true
                scrolled = false
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                resumePane = null
                if (!observing) return
                observing = false
                activePane = null
                if (scrolled) {
                    scrolled = false
                    snapWithAnimation()
                }
            }
        }
    }

    private fun createGestureDetector(context: Context): GestureDetector =
        GestureDetector(
            context,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onDown(e: MotionEvent): Boolean = true

                override fun onScroll(
                    e1: MotionEvent?,
                    e2: MotionEvent,
                    distanceX: Float,
                    distanceY: Float,
                ): Boolean {
                    if (abs(distanceY) >= abs(distanceX)) scrollBy(distanceY)
                    return true
                }
            },
        )

    private fun scrollBy(distanceY: Float) {
        if (!isActive || toolbarHeight <= 0) return
        val pane = activePane ?: return
        if (!canScrollPane(pane)) return
        cancelAnimator()
        scrolled = true
        val next = SplitToolbarTranslation(position, toolbarHeight).translate(translationY, distanceY)
        if (next != translationY) setTranslation(next)
    }

    private fun snapWithAnimation() {
        val view = toolbarView ?: return
        val target = SplitToolbarTranslation(position, toolbarHeight).snapTarget(translationY)
        if (target == translationY) return
        cancelAnimator()
        if (!splitToolbarSnapAnimates(animations())) {
            setTranslation(target)
            return
        }
        val animation =
            ValueAnimator.ofFloat(translationY, target).apply {
                interpolator = DecelerateInterpolator()
                duration = SPLIT_TOOLBAR_SNAP_DURATION_MS
                addUpdateListener {
                    setTranslation(it.animatedValue as Float)
                }
            }
        animator = animation
        animation.start()
        view.translationY = translationY
    }

    private fun snapImmediately() {
        val target = SplitToolbarTranslation(position, toolbarHeight).snapTarget(translationY)
        if (target != translationY) setTranslation(target)
    }

    private fun setTranslation(value: Float) {
        translationY = value
        toolbarView?.translationY = value
        onChanged()
    }

    private fun cancelAnimator() {
        animator?.cancel()
        animator = null
    }

    /** Replaces Fenix's EngineViewScrollingBehavior on the toolbar so its single-tab paths stay out of the loop. */
    private class SplitToolbarBehavior(context: Context) : CoordinatorLayout.Behavior<View>(context, null)
}
