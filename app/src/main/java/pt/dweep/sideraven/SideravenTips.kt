/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.content.Context
import android.graphics.RectF
import android.os.SystemClock
import android.view.MotionEvent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.mozilla.fenix.R

/** The five first-use coach-mark tips (ticket 35). Their keys persist in local prefs. */
enum class SideravenTip(
    val key: String,
    val messageRes: Int,
) {
    SplitDivider("split_divider", R.string.sideraven_tip_split_divider),
    DividerMenu("divider_menu", R.string.sideraven_tip_divider_menu),
    CanvasSliver("canvas_sliver", R.string.sideraven_tip_canvas_sliver),
    MenuCustomise("menu_customise", R.string.sideraven_tip_menu_customise),
    TabScrub("tab_scrub", R.string.sideraven_tip_tab_scrub),
}

/** A target control's rectangle in window pixels (left/top/right/bottom). */
data class TipAnchor(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
    val centerX: Int get() = (left + right) / 2
    val centerY: Int get() = (top + bottom) / 2
    val isValid: Boolean get() = right > left && bottom > top
}

/** Which window hosts the tip bubble: the main frame overlay or the 3-dot menu sheet. */
enum class TipSurface { Main, Menu }

/** A tip to show and the control it points at. */
data class TipRequest(
    val tip: SideravenTip,
    val anchor: TipAnchor,
    val surface: TipSurface = TipSurface.Main,
)

/**
 * The state a tip is requested in. Onboarding (the first-run tour / What's New) and the tips
 * switch are global; the rest say whether the tip's feature is actually on screen.
 */
data class TipContext(
    val splitActive: Boolean = false,
    val canvasActive: Boolean = false,
    val tabScrubAvailable: Boolean = false,
    val menuCustomiseAvailable: Boolean = false,
    val tipsEnabled: Boolean = true,
    val tourShowing: Boolean = false,
    val whatsNewShowing: Boolean = false,
)

/** Whether [tip] makes sense in this context (e.g. no canvas tip when canvas is off). */
fun tipApplies(
    tip: SideravenTip,
    context: TipContext,
): Boolean =
    when (tip) {
        SideravenTip.SplitDivider, SideravenTip.DividerMenu -> context.splitActive
        SideravenTip.CanvasSliver -> context.splitActive && context.canvasActive
        SideravenTip.MenuCustomise -> context.menuCustomiseAvailable
        SideravenTip.TabScrub -> context.tabScrubAvailable
    }

/** Short pause after a tip is dismissed so tips never stack one after another. */
const val TIP_COOLDOWN_MS = 5000L

/** How long a tip stays up if the user does not dismiss it. */
const val TIP_AUTO_DISMISS_MS = 9000L

/**
 * Pure one-at-a-time tip gate: each tip shows once (seen set), respects cooldown after a dismissal,
 * and skips onboarding / inapplicable contexts.
 */
class TipScheduler(
    initialSeen: Set<SideravenTip> = emptySet(),
    private val now: () -> Long = { 0L },
    private val cooldownMs: Long = TIP_COOLDOWN_MS,
) {
    private val seen = initialSeen.toMutableSet()
    private var lastDismissedAt: Long? = null

    var active: TipRequest? = null
        private set

    fun seenTips(): Set<SideravenTip> = seen.toSet()

    fun canShow(
        request: TipRequest,
        context: TipContext,
    ): Boolean {
        if (active != null) return false
        if (request.tip in seen) return false
        if (!context.tipsEnabled || context.tourShowing || context.whatsNewShowing) return false
        if (!tipApplies(request.tip, context)) return false
        val dismissedAt = lastDismissedAt
        if (dismissedAt != null && now() - dismissedAt < cooldownMs) return false
        return true
    }

    fun request(
        request: TipRequest,
        context: TipContext,
    ): Boolean {
        if (!canShow(request, context)) return false
        seen += request.tip
        active = request
        return true
    }

    fun dismiss(): TipRequest? {
        val current = active ?: return null
        active = null
        lastDismissedAt = now()
        return current
    }

    /** Replay tips: forget every seen tip and end any cooldown. */
    fun resetSeen() {
        seen.clear()
        active = null
        lastDismissedAt = null
    }
}

/** Where a tip bubble sits relative to its anchor, and which edge the pointer is on. */
enum class CoachMarkSide { Above, Below, Left, Right }

/** Top-left of the tip bubble in its host window, the side it is on, and the pointer offset on that edge. */
data class CoachMarkPlacement(
    val x: Int,
    val y: Int,
    val side: CoachMarkSide,
    val pointerOffset: Int,
)

/**
 * Places a tip bubble near [anchor] inside a [screenWidth] x [screenHeight] window: below/above
 * when there is room, otherwise beside it (for example a full-height canvas sliver), clamped to
 * [marginPx] and with the pointer clamped onto the bubble's edge. [gapPx] is the space between the
 * anchor and the bubble (including the pointer).
 */
fun coachMarkPlacement(
    anchor: TipAnchor,
    bubbleWidth: Int,
    bubbleHeight: Int,
    screenWidth: Int,
    screenHeight: Int,
    marginPx: Int,
    gapPx: Int,
    pointerSizePx: Int,
): CoachMarkPlacement {
    val margin = marginPx.coerceAtLeast(0)
    val maxX = (screenWidth - bubbleWidth - margin).coerceAtLeast(margin)
    val maxY = (screenHeight - bubbleHeight - margin).coerceAtLeast(margin)
    val fitsAbove = anchor.top - gapPx - bubbleHeight >= margin
    val fitsBelow = anchor.bottom + gapPx + bubbleHeight <= screenHeight - margin
    val fitsLeft = anchor.left - gapPx - bubbleWidth >= margin
    val fitsRight = anchor.right + gapPx + bubbleWidth <= screenWidth - margin
    val preferAbove = anchor.centerY > screenHeight / 2
    val preferRight = anchor.centerX <= screenWidth / 2
    val side =
        when {
            preferAbove && fitsAbove -> CoachMarkSide.Above
            !preferAbove && fitsBelow -> CoachMarkSide.Below
            fitsAbove -> CoachMarkSide.Above
            fitsBelow -> CoachMarkSide.Below
            preferRight && fitsRight -> CoachMarkSide.Right
            !preferRight && fitsLeft -> CoachMarkSide.Left
            fitsRight -> CoachMarkSide.Right
            fitsLeft -> CoachMarkSide.Left
            else ->
                listOf(
                    CoachMarkSide.Above to anchor.top - margin,
                    CoachMarkSide.Below to screenHeight - margin - anchor.bottom,
                    CoachMarkSide.Left to anchor.left - margin,
                    CoachMarkSide.Right to screenWidth - margin - anchor.right,
                ).maxByOrNull { it.second }?.first ?: CoachMarkSide.Below
        }
    val rawX =
        when (side) {
            CoachMarkSide.Above, CoachMarkSide.Below -> anchor.centerX - bubbleWidth / 2
            CoachMarkSide.Left -> anchor.left - gapPx - bubbleWidth
            CoachMarkSide.Right -> anchor.right + gapPx
        }
    val rawY =
        when (side) {
            CoachMarkSide.Above -> anchor.top - gapPx - bubbleHeight
            CoachMarkSide.Below -> anchor.bottom + gapPx
            CoachMarkSide.Left, CoachMarkSide.Right -> anchor.centerY - bubbleHeight / 2
        }
    val x = rawX.coerceIn(margin, maxX)
    val y = rawY.coerceIn(margin, maxY)

    fun clampPointer(
        raw: Int,
        size: Int,
    ): Int {
        val inset = (pointerSizePx * 2).coerceAtMost(size / 2).coerceAtLeast(0)
        return raw.coerceIn(inset, (size - inset).coerceAtLeast(inset))
    }

    val pointerOffset =
        when (side) {
            CoachMarkSide.Above, CoachMarkSide.Below -> clampPointer(anchor.centerX - x, bubbleWidth)
            CoachMarkSide.Left, CoachMarkSide.Right -> clampPointer(anchor.centerY - y, bubbleHeight)
        }
    return CoachMarkPlacement(x, y, side, pointerOffset)
}

/** Local persistence of which tips were shown (ticket 35). Call from a background dispatcher. */
interface TipSeenStore {
    fun load(): Set<SideravenTip>

    fun markSeen(tip: SideravenTip)

    fun reset()
}

/** In-memory [TipSeenStore] for tests. */
class InMemoryTipSeenStore(initial: Set<SideravenTip> = emptySet()) : TipSeenStore {
    private val seen = initial.toMutableSet()

    override fun load(): Set<SideravenTip> = seen.toSet()

    override fun markSeen(tip: SideravenTip) {
        seen += tip
    }

    override fun reset() {
        seen.clear()
    }

    fun seen(): Set<SideravenTip> = seen.toSet()
}

/**
 * SharedPreferences-backed seen-tip store; only called from [SideravenTipsController]'s IO work.
 * The preference file is opened lazily so constructing the store on the main thread touches no
 * disk (the debug StrictMode policy kills the app for a main-thread read).
 */
class PrefsTipSeenStore(context: Context) : TipSeenStore {
    private val appContext = context.applicationContext
    private val prefs by lazy { appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }

    override fun load(): Set<SideravenTip> {
        val keys = prefs.getStringSet(SEEN, emptySet()).orEmpty()
        return SideravenTip.entries.filterTo(mutableSetOf()) { it.key in keys }
    }

    override fun markSeen(tip: SideravenTip) {
        val next = load() + tip
        prefs.edit().putStringSet(SEEN, next.mapTo(mutableSetOf()) { it.key }).apply()
    }

    override fun reset() {
        prefs.edit().remove(SEEN).apply()
    }

    companion object {
        const val PREFS = "sideraven_tips"
        const val SEEN = "seen"
    }
}

/**
 * The live tip controller: loads seen state off-main, gates requests with [TipScheduler], persists
 * seen/reset off-main, and publishes the single visible [active] tip.
 */
class SideravenTipsController(
    private val store: TipSeenStore,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Long = { SystemClock.elapsedRealtime() },
    private val onboardingBlocked: () -> Boolean = { false },
) {
    private val _active = MutableStateFlow<TipRequest?>(null)
    val active: StateFlow<TipRequest?> = _active.asStateFlow()

    private var scheduler: TipScheduler? = null
    private var pending: Pair<TipRequest, TipContext>? = null

    init {
        scope.launch {
            val loaded = withContext(ioDispatcher) { store.load() }
            scheduler = TipScheduler(initialSeen = loaded, now = clock)
            val waiting = pending
            pending = null
            if (waiting != null) apply(waiting.first, waiting.second)
        }
    }

    fun request(
        tip: SideravenTip,
        anchor: TipAnchor,
        surface: TipSurface = TipSurface.Main,
        context: TipContext = TipContext(),
    ) {
        if (!anchor.isValid) return
        val request = TipRequest(tip, anchor, surface)
        val effective =
            context.copy(
                tourShowing = context.tourShowing || onboardingBlocked(),
            )
        val current = scheduler
        if (current == null) {
            if (pending == null) pending = request to effective
            return
        }
        apply(request, effective, current)
    }

    private fun apply(
        request: TipRequest,
        context: TipContext,
        current: TipScheduler? = scheduler,
    ) {
        val activeScheduler = current ?: return
        if (!activeScheduler.request(request, context)) return
        _active.value = request
        scope.launch(ioDispatcher) { store.markSeen(request.tip) }
    }

    fun dismiss() {
        val dismissed = scheduler?.dismiss()
        if (dismissed != null) _active.value = null
    }

    fun dismissIfActive(tip: SideravenTip) {
        if (_active.value?.tip == tip) dismiss()
    }

    /** Replay tips: clear seen state and cooldown, and forget it on disk off-main. */
    fun resetSeen() {
        scheduler?.resetSeen()
        _active.value = null
        if (scheduler == null) pending = null
        scope.launch(ioDispatcher) { store.reset() }
    }
}

/** The app-wide tip seam: SidebarHost installs the controller; UI hosts and view chrome request tips. */
object SideravenTips {
    @Volatile
    var controller: SideravenTipsController? = null
        private set

    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision.asStateFlow()

    fun attach(controller: SideravenTipsController) {
        this.controller = controller
        _revision.value++
    }

    fun detach(controller: SideravenTipsController?) {
        if (controller != null && this.controller === controller) {
            this.controller = null
            _revision.value++
        }
    }

    fun request(
        tip: SideravenTip,
        anchor: TipAnchor,
        surface: TipSurface = TipSurface.Main,
        context: TipContext = TipContext(),
    ) {
        controller?.request(tip, anchor, surface, context)
    }

    fun dismiss() {
        controller?.dismiss()
    }

    fun dismissIfActive(tip: SideravenTip) {
        controller?.dismissIfActive(tip)
    }

    fun resetSeen(context: Context) {
        val current = controller
        if (current != null) {
            current.resetSeen()
            _revision.value++
        } else {
            val app = context.applicationContext
            _revision.value++
            CoroutineScope(Dispatchers.IO).launch { PrefsTipSeenStore(app).reset() }
        }
    }
}

/**
 * Guards a full-window tip overlay: events whose DOWN starts outside the bubble pass through to
 * the views underneath; a gesture that starts on the bubble stays with it until it lifts.
 */
class TipTouchGate {
    var bubble: RectF? = null
    private var tracking = false

    fun shouldDispatch(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val bounds = bubble
                val inside = bounds != null && bounds.contains(event.x, event.y)
                tracking = inside
                return inside
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!tracking) return false
                tracking = false
                return true
            }
            else -> return tracking
        }
    }
}
