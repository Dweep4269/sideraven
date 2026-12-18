/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentCallbacks
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.appcompat.R as appcompatR
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.view.ViewCompat
import androidx.core.view.children
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.R as materialR
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mozilla.components.browser.state.action.CrashAction
import mozilla.components.browser.state.selector.findTab
import mozilla.components.browser.state.store.BrowserStore
import mozilla.components.concept.engine.Engine
import mozilla.components.concept.engine.EngineSession
import mozilla.components.concept.engine.EngineSession.SessionPriority.HIGH
import mozilla.components.concept.engine.EngineView
import mozilla.components.concept.toolbar.ScrollableToolbar
import mozilla.components.support.ktx.android.content.getColorFromAttr
import mozilla.components.ui.widgets.behavior.EngineViewScrollingBehavior
import org.mozilla.fenix.R
import org.mozilla.geckoview.GeckoView

/**
 * Split View (Stage A, N panes in Stage E), on Dejavu's protocol: the browser's own page view is
 * never re-parented — the main view is pane 0 and extra panes are added beside it in
 * [browserLayout], so the main surface survives. While the split is displayed the main view is
 * pinned to the group's first pane and each extra view to its pane: selection moves focus only and
 * never swaps their content. The main SessionFeature is stopped while split and the main view is
 * bound manually through the same [SplitPaneBinder] as the panes. Split protocol adapted from
 * Dejavu (by-architect/Dejavu), MPL-2.0.
 */
class SplitViewController(
    private val context: Context,
    private val store: BrowserStore,
    private val engine: Engine,
    private val engineView: EngineView,
    private val browserLayout: CoordinatorLayout,
    private val swipeRefresh: View,
    private val lifecycleOwner: LifecycleOwner,
    private val selectTab: (String) -> Unit,
    private val closeTab: (String) -> Unit,
    private val goBack: (String) -> Unit,
    private val goForward: (String) -> Unit,
    private val restoreEngineView: () -> Unit,
    private val pauseMainSession: () -> Unit,
    private val resumeMainSession: () -> Unit,
    private val activityContext: Context?,
    private val arrangeAddedPane: (tabId: String, afterPaneId: String) -> Unit = { _, _ -> },
    private val loadUrlInTab: (tabId: String, url: String) -> Unit = { _, _ -> },
    /** After a pane's header/divider close removed [tabId]; [splitBefore] is the group before it. */
    private val onPaneClosed: (tabId: String, splitBefore: SplitGroup?) -> Unit = { _, _ -> },
) : SplitPaneListener {
    private var shownGroup: SplitGroup? = null
    private var fullscreenPaneIndex: Int? = null
    private var fullscreenSuspension: SplitFullscreenSuspension? = null
    private var dividerMenu: SplitDividerMenuPopup? = null
    private var panePickerPopup: SplitAddPanePickerPopup? = null
    private var panePickerIconsJob: Job? = null
    private var snapOverlay: SplitSnapOverlayView? = null
    private var adjustPaneId: String? = null
    private var tabDragOverlay: SplitSnapOverlayView? = null
    private var tabDragContentTarget: TabDragContentTarget? = null
    private val dividerDrag =
        SplitDividerDragController(
            detachPane = { index, splitBefore -> detachPane(index, splitBeforeOverride = splitBefore) },
            dissolve = { SplitView.dissolve() },
        )

    private data class TabDragContentTarget(
        val area: SplitPaneBounds,
        val corners: Boolean,
        val zone: SplitSnapZone,
    )
    private data class CanvasParams(
        val group: SplitGroup,
        val areaLeft: Int,
        val areaTop: Int,
        val areaWidth: Int,
        val areaHeight: Int,
        val gutterWidth: Int,
        val headerHeight: Int,
        val minPaneMainSizePx: Int,
        val horizontalCanvas: Boolean,
        val verticalCanvas: Boolean,
    )

    private data class CanvasLayoutKey(
        val tree: SplitNode,
        val area: SplitPaneBounds,
        val headerHeight: Int,
        val horizontal: Boolean,
        val vertical: Boolean,
    )

    private data class SliverDragState(
        val sliver: SplitCanvasSliver,
        val targetTranslations: Map<String, SplitCanvasTranslation>,
        val paneExtentPx: Float,
        var fraction: Float = 0f,
    )

    private val extraPanes = mutableListOf<ExtraPane>()
    private val dividerHandles = mutableListOf<SplitDividerHandleView>()
    private val sliverViews = mutableListOf<SplitCanvasSliverView>()
    private val crashViews = mutableMapOf<String, SplitPaneCrashView>()
    private var canvasParams: CanvasParams? = null
    private var canvasLayoutKey: CanvasLayoutKey? = null
    private var canvasFocusTabId: String? = null
    private var canvasTranslations: Map<String, SplitCanvasTranslation> = emptyMap()
    private var canvasTargetTranslations: Map<String, SplitCanvasTranslation> = emptyMap()
    private var canvasAnimator: ValueAnimator? = null
    private var sliverDrag: SliverDragState? = null
    private var binder: SplitPaneBinder? = null
    private var savedSwipeWidth: Int? = null
    private var savedSwipeHeight: Int? = null
    private var savedSwipeTopMargin = 0
    private var savedSwipeBottomMargin = 0
    private var savedBrowserBackground: Drawable? = null
    private var paneAreaTop = 0
    private var mainPageFrame = Frame(0, 0, 0, 0)
    private var mainHeader: SplitPaneHeaderView? = null
    private var mainChrome: SplitPaneChromeView? = null
    private var phonePresentation = isSplitPhone(context.resources.configuration.smallestScreenWidthDp)
    private val headerMode: SplitPaneHeaderMode
        get() = if (phonePresentation) SplitPaneHeaderMode.Compact else SplitPaneHeaderMode.Tablet
    private var headersShown = splitPaneHeadersShown(SidebarGate.toolbarHidden.value, phonePresentation)
    private var cornerRadiusDp: Float = PreferencesSidebarModeStore.get(context).frameCornerRadius.value
    private var chromeColors: SideravenChromeColors = SidebarGate.chromeColors.value ?: fallbackChromeColors(context)
    private var currentSplitLayout: SplitLayout? = null
    private val toolbarMotion =
        SplitToolbarMotion(
            swipeRefresh = swipeRefresh,
            animations = { PreferencesSidebarModeStore.get(context).animations.value },
            paneUnderTouch = { x, y -> currentSplitLayout?.let { splitPaneUnderTouch(x, y, it) } },
            canScrollPane = ::paneCanScroll,
            onChanged = ::applyMotionToViews,
        )
    private val mainEngineClipping =
        SplitEngineClippingApplier(
            setMaxHeight = { engineView.setDynamicToolbarMaxHeight(it) },
            setClipping = { engineView.setVerticalClipping(it) },
        )
    private var mainPaused = false
    private var awaitingMainResume = false
    private var paneReady = false
    private val shownSlots = mutableSetOf<Int>()
    private var pendingFocusTabId: String? = null
    private var mainTapTarget: View? = null

    private val jobs = mutableListOf<Job>()

    private val covers = mutableListOf<ImageView>()
    private val dropCovers = Runnable { removeCovers() }
    private val configurationCallbacks =
        object : ComponentCallbacks {
            @Deprecated("ComponentCallbacks.onConfigurationChanged is deprecated by the framework")
            override fun onConfigurationChanged(newConfig: Configuration) {
                dismissPanePicker()
                finishAdjustOverlay()
                updatePhonePresentation(isSplitPhone(newConfig.smallestScreenWidthDp))
            }

            @Deprecated("ComponentCallbacks.onLowMemory is deprecated by the framework")
            override fun onLowMemory() = Unit
        }

    private val retryScheduler =
        object : RetryScheduler {
            override fun post(
                delayMs: Long,
                retry: () -> Unit,
            ): () -> Unit {
                val task = Runnable { retry() }
                browserLayout.postDelayed(task, delayMs)
                return { browserLayout.removeCallbacks(task) }
            }
        }

    /** The gutter width between the pages; the handle sits centred in it over the frame colour. */
    private val dividerThickness = (8 * context.resources.displayMetrics.density).roundToInt()

    /** Re-places the panes when the page area, the toolbars or the page view change size or place. */
    private val layoutListener =
        View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            browserLayout.post { applyPanes() }
        }

    fun start() {
        SplitPanes.active = this
        context.applicationContext.registerComponentCallbacks(configurationCallbacks)
        SplitView.attach(PreferencesSplitGroupStore.get(context))
        jobs += lifecycleOwner.lifecycleScope.launch {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                SplitPairWatcher(
                    store,
                    onShown = { group ->
                        showGroup(group, store.state)
                        refreshFullscreenState()
                    },
                    onHidden = { syncHidden() },
                    onEnded = {
                        val selected = store.state.selectedTabId
                        val fallback = splitSelectionAfterRestore(selected, store.state.tabs.map { it.id })
                        SplitView.dissolve()
                        if (fallback != null && fallback != selected) selectTab(fallback)
                    },
                ).watch(this)
            }
        }
        // While any pane's page is fullscreen, suspend the split for that pane and restore the
        // untouched group, focus, orientation and ratios when fullscreen exits.
        jobs += lifecycleOwner.lifecycleScope.launch {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(SidebarGate.fullScreen, store.stateFlow, SplitView.group) { _, _, _ -> Unit }
                    .collect { refreshFullscreenState() }
            }
        }
        // The pane cards follow the Corner radius setting and the app's resolved theme colours live;
        // the pane headers show only while Fenix's toolbar is hidden (the Sidebar Address Bar layout).
        // Divider-menu Canvas split and Dynamic canvas split changes re-lay a displayed split live.
        jobs += lifecycleOwner.lifecycleScope.launch {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                val modeStore = PreferencesSidebarModeStore.get(context)
                combine(modeStore.canvasSplitMode.flow, modeStore.dynamicCanvasSplit.flow) { _, _ -> Unit }.collect {
                    if (shownGroup != null) applyPanes()
                }
            }
        }
        jobs += lifecycleOwner.lifecycleScope.launch {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(
                    SidebarGate.chromeColors,
                    PreferencesSidebarModeStore.get(context).frameCornerRadius.flow,
                    SidebarGate.toolbarHidden,
                ) { colors, radiusDp, toolbarHidden -> Triple(colors, radiusDp, toolbarHidden) }
                    .collect { (colors, radiusDp, toolbarHidden) ->
                        chromeColors = colors ?: fallbackChromeColors(context)
                        cornerRadiusDp = radiusDp
                        applyChromeStyle()
                        val showHeaders = splitPaneHeadersShown(toolbarHidden, phonePresentation)
                        if (showHeaders != headersShown) {
                            if (!showHeaders) finishAdjustOverlay()
                            headersShown = showHeaders
                            syncToolbarMotion()
                            applyHeaderVisibility()
                        } else if (phonePresentation && shownGroup != null) {
                            applyPanes()
                        }
                    }
            }
        }
    }

    fun stop() {
        if (SplitPanes.active === this) SplitPanes.active = null
        context.applicationContext.unregisterComponentCallbacks(configurationCallbacks)
        jobs.forEach { it.cancel() }
        jobs.clear()
        panePickerIconsJob?.cancel()
        panePickerIconsJob = null
        cancelCanvasAnimator()
        sliverDrag = null
        hide(keepMainPaused = true)
        awaitingMainResume = false
        if (mainPaused) {
            mainPaused = false
        }
    }

    private fun showGroup(
        group: SplitGroup,
        state: mozilla.components.browser.state.state.BrowserState,
    ) {
        if (group.paneIds.size !in 2..SPLIT_MAX_PANES) return
        if (group.paneIds.any { paneId -> state.tabs.none { it.id == paneId } }) {
            syncHidden()
            return
        }
        if (group.paneIds.size !in 2..splitMaxPanes(phonePresentation)) return
        val shown = shownGroup
        if (shown != null && shown.paneIds != group.paneIds) {
            dismissPanePicker()
            finishAdjustOverlay()
        }
        if (shown != null) {
            val sameIds = shown.paneIds == group.paneIds
            val appendOnly =
                group.paneIds.size > shown.paneIds.size &&
                    group.paneIds.take(shown.paneIds.size) == shown.paneIds
            if (sameIds) {
                // Orientation or ratio changes need no rebind, only the new geometry and chrome.
                shownGroup = group
                bindPanes()
            } else if (appendOnly) {
                // Add pane appends the third pane: keep the existing views and add the new one.
                shownGroup = group
                reconcileExtras(group.paneIds.size)
                reconcileHandles(group.paneIds.size - 1)
                bringSplitViewsToFront()
                bindPanes()
            } else {
                // Destroy any removed extra view first (its detach releases its session once),
                // then let the remaining slots go before binding the new pane list so no view waits
                // behind another for a session.
                reconcileExtras(group.paneIds.size)
                invalidatePanes()
                shownGroup = group
                reconcileHandles(group.paneIds.size - 1)
                bringSplitViewsToFront()
                bindPanes()
            }
            updateChrome()
            applyPanes()
            boostGroup()
            return
        }
        createPanes(group)
    }

    private fun createPanes(group: SplitGroup) {
        shownGroup = group
        awaitingMainResume = false
        paneReady = false
        shownSlots.clear()

        // Sibling layout: the main page is only resized, never re-parented.
        val swipeParams = swipeRefresh.layoutParams as CoordinatorLayout.LayoutParams
        savedSwipeWidth = swipeParams.width
        savedSwipeHeight = swipeParams.height
        savedSwipeTopMargin = swipeParams.topMargin
        savedSwipeBottomMargin = swipeParams.bottomMargin
        paneAreaTop = swipeParams.topMargin
        savedBrowserBackground = browserLayout.background

        mainEngineClipping.reset()
        val density = context.resources.displayMetrics.density
        val radiusPx = splitPaneCornerRadiusPx(cornerRadiusDp, density)
        val newMainHeader = createHeader(0, radiusPx)
        newMainHeader.visibility = if (headersShown) View.VISIBLE else View.GONE
        val newMainChrome = createChrome(radiusPx)
        mainHeader = newMainHeader
        mainChrome = newMainChrome
        browserLayout.addView(newMainHeader, CoordinatorLayout.LayoutParams(0, 0))
        browserLayout.addView(newMainChrome, CoordinatorLayout.LayoutParams(0, 0))
        reconcileExtras(group.paneIds.size)
        reconcileHandles(group.paneIds.size - 1)
        val overlay =
            SplitSnapOverlayView(context).apply {
                style(chromeColors, radiusPx)
                setPhoneMode(phonePresentation)
                visibility = View.GONE
                onZoneTapped = { zone -> applyAdjustZone(zone) }
                onDismissed = { finishAdjustOverlay() }
            }
        snapOverlay = overlay
        browserLayout.addView(overlay, CoordinatorLayout.LayoutParams(0, 0))

        // Keep Fenix's toolbar above the split cards so it stays visible and touchable when it
        // overlays them at the bottom (ticket 12).
        bringSplitViewsToFront()
        browserLayout.addOnLayoutChangeListener(layoutListener)
        swipeRefresh.addOnLayoutChangeListener(layoutListener)
        toolbarViews().forEach { it.addOnLayoutChangeListener(layoutListener) }
        mainGeckoView()?.let { geckoView ->
            mainTapTarget = geckoView
            val tapDetector = PaneTapDetector(context) { focusPane(0) }
            geckoView.setOnTouchListener { view, event ->
                toolbarMotion.onTouchEvent(event, forwardedPane = 0)
                tapDetector.onTouch(view, event)
            }
        }
        applyChromeStyle()
        applyPanes()

        captureMainCover()

        // Stop the browser's own SessionFeature before the binder drives the main view, so its
        // presenter cannot re-render the main view on selection changes while the split is pinned.
        if (!mainPaused) {
            pauseMainSession()
            mainPaused = true
        }
        // The paused SessionFeature leaves its page on the main view; release it before the binder
        // pins pane 0 there, so an old session (even one of the pane tabs on restore) can never be
        // held by two views.
        engineView.release()
        binder =
            SplitPaneBinder(
                store,
                paneViews = listOf(MainRender(), ExtraRender(0), ExtraRender(1)),
                scheduler = retryScheduler,
                onShown = ::afterPaneShown,
            )
        bindPanes()
    }

    private fun createHeader(
        index: Int,
        radiusPx: Float,
    ): SplitPaneHeaderView =
        SplitPaneHeaderView(context, headerMode).apply {
            onFocus = { focusPane(index) }
            onClose = { closePane(index) }
            onBack = { goBackPane(index) }
            onForward = { goForwardPane(index) }
            onCopy = { url -> copyUrl(index, url) }
            onSnapTarget = { zone -> snapFromHeader(index, zone) }
            style(chromeColors, radiusPx)
        }

    private fun createChrome(radiusPx: Float): SplitPaneChromeView =
        SplitPaneChromeView(context).apply {
            style(radiusPx, chromeColors)
        }

    /** Creates or removes the extra pane views so the group's [paneCount] has one view per extra pane. */
    private fun reconcileExtras(paneCount: Int) {
        val targetExtras = (paneCount - 1).coerceAtLeast(0)
        val density = context.resources.displayMetrics.density
        val headerHeight = (splitPaneHeaderHeightDp(headerMode, headersShown) * density).roundToInt()
        val radiusPx = splitPaneCornerRadiusPx(cornerRadiusDp, density)
        while (extraPanes.size < targetExtras) {
            val index = extraPanes.size + 1
            val created =
                engine.createView(context).also { createdView ->
                    createdView.setActivityContext(activityContext)
                    createdView.asView().findGeckoView()?.let { geckoView ->
                        // Drawn as a normal view, so the pane composites above the page next to it, and
                        // its scrolling does not move the bars.
                        geckoView.setViewBackend(GeckoView.BACKEND_TEXTURE_VIEW)
                        ViewCompat.setNestedScrollingEnabled(geckoView, false)
                    }
                }
            val clipping =
                SplitEngineClippingApplier(
                    setMaxHeight = { created.setDynamicToolbarMaxHeight(it) },
                    setClipping = { created.setVerticalClipping(it) },
                )
            val header = createHeader(index, radiusPx)
            val chrome = createChrome(radiusPx)
            val container =
                SplitPaneView(
                    context,
                    created,
                    header,
                    chrome,
                    headersShown,
                    headerHeight,
                    onPageTapped = { focusPane(index) },
                    onTouch = { event -> toolbarMotion.onTouchEvent(event, forwardedPane = index) },
                )
            browserLayout.addView(container, CoordinatorLayout.LayoutParams(0, 0))
            extraPanes += ExtraPane(created, clipping, container, header, chrome)
        }
        while (extraPanes.size > targetExtras) {
            val extra = extraPanes.removeAt(extraPanes.lastIndex)
            extra.destroyed = true
            browserLayout.removeView(extra.container)
            extra.engineView.setActivityContext(null)
        }
    }

    /** Creates or removes the divider handles so a group with [paneCount] panes has one per gutter. */
    private fun reconcileHandles(targetHandles: Int) {
        val target = targetHandles.coerceAtLeast(0)
        val density = context.resources.displayMetrics.density
        val radiusPx = splitPaneCornerRadiusPx(cornerRadiusDp, density)
        val handleSize = (SPLIT_DIVIDER_HANDLE_TOUCH_DP * density).roundToInt()
        while (dividerHandles.size < target) {
            val boundary = dividerHandles.size
            val handle =
                SplitDividerHandleView(context).apply {
                    geometry = { dividerDragGeometry(boundary) }
                    onDragStart = { dividerDrag.onDragStart(shownGroup) }
                    onDrag = { ratio -> dragDivider(boundary, ratio) }
                    onDragCancel = { cancelDividerDrag() }
                    onReleaseEdge = { edge -> dividerDrag.onReleaseEdge(edge) }
                    onRelease = { release -> releaseDivider(boundary, release) }
                    onOpenMenu = { anchor -> showDividerMenu(anchor) }
                    onResize = { direction -> resizeDivider(boundary, direction) }
                    haptic = { haptic -> performDividerHaptic(this, haptic) }
                    style(radiusPx, chromeColors)
                }
            browserLayout.addView(handle, CoordinatorLayout.LayoutParams(handleSize, handleSize))
            dividerHandles += handle
        }
        while (dividerHandles.size > target) {
            val handle = dividerHandles.removeAt(dividerHandles.lastIndex)
            browserLayout.removeView(handle)
        }
    }

    private fun bringSplitViewsToFront() {
        crashViews.values.forEach { it.bringToFront() }
        sliverViews.forEach { it.bringToFront() }
        dividerHandles.forEach { it.bringToFront() }
        snapOverlay?.bringToFront()
        toolbarViews().forEach { it.bringToFront() }
    }

    private fun bindPanes() {
        val group = shownGroup ?: return
        group.paneIds.forEachIndexed { index, tabId ->
            binder?.bind(index, tabId)
        }
    }

    private fun invalidatePanes() {
        for (index in 0 until SPLIT_MAX_PANES) binder?.invalidate(index)
    }

    private fun hide(keepMainPaused: Boolean) {
        SideravenTips.dismissIfActive(SideravenTip.SplitDivider)
        SideravenTips.dismissIfActive(SideravenTip.CanvasSliver)
        SideravenTips.dismissIfActive(SideravenTip.DividerMenu)
        dismissPanePicker()
        if (fullscreenPaneIndex != null) {
            exitFullscreen(restoreFocus = false, relayout = false)
        } else {
            fullscreenSuspension = null
        }
        removeAllCrashViews()
        swipeRefresh.visibility = View.VISIBLE
        if (shownGroup == null && mainHeader == null && mainChrome == null && extraPanes.isEmpty() &&
            dividerHandles.isEmpty() && !keepMainPaused
        ) {
            if (mainPaused && !awaitingMainResume) {
                mainPaused = false
                resumeMainSession()
            }
            return
        }
        finishAdjustOverlay()
        cancelCanvasAnimator()
        sliverDrag = null
        canvasLayoutKey = null
        canvasFocusTabId = null
        canvasParams = null
        canvasTranslations = emptyMap()
        canvasTargetTranslations = emptyMap()
        shownGroup = null
        paneReady = false
        shownSlots.clear()
        pendingFocusTabId = null
        toolbarMotion.deactivate(restoreSwipeBehavior = splitToolbarRestoreSwipeBehavior(SidebarGate.toolbarHidden.value))
        browserLayout.removeCallbacks(dropCovers)
        removeCovers()
        browserLayout.removeOnLayoutChangeListener(layoutListener)
        swipeRefresh.removeOnLayoutChangeListener(layoutListener)
        toolbarViews().forEach { it.removeOnLayoutChangeListener(layoutListener) }
        mainTapTarget?.setOnTouchListener(null)
        mainTapTarget = null
        dividerMenu?.dismiss()
        dividerMenu = null
        mainHeader?.let(browserLayout::removeView)
        mainChrome?.let(browserLayout::removeView)
        dividerHandles.forEach { handle -> browserLayout.removeView(handle) }
        dividerHandles.clear()
        clearCanvasSliverViews()
        swipeRefresh.translationX = 0f
        swipeRefresh.translationY = 0f
        mainChrome?.translationX = 0f
        mainChrome?.translationY = 0f
        mainHeader?.translationX = 0f
        mainHeader?.translationY = 0f
        snapOverlay?.let(browserLayout::removeView)
        snapOverlay = null
        tabDragOverlay?.let(browserLayout::removeView)
        tabDragOverlay = null
        tabDragContentTarget = null
        mainHeader = null
        mainChrome = null
        currentSplitLayout = null
        browserLayout.background = savedBrowserBackground
        savedBrowserBackground = null
        mainPageFrame = Frame(0, 0, 0, 0)
        // The extras are about to leave the layout: mark them dead so the binder does not
        // detach them too, and let removing each view release/destroy its engine view once.
        extraPanes.forEach { it.destroyed = true }
        binder?.release()
        binder = null
        extraPanes.forEach { extra ->
            browserLayout.removeView(extra.container)
            extra.engineView.setActivityContext(null)
        }
        extraPanes.clear()
        savedSwipeWidth?.let { width ->
            val params = swipeRefresh.layoutParams as CoordinatorLayout.LayoutParams
            params.width = width
            params.height = savedSwipeHeight ?: params.height
            params.topMargin = savedSwipeTopMargin
            params.bottomMargin = savedSwipeBottomMargin
            swipeRefresh.layoutParams = params
        }
        savedSwipeWidth = null
        savedSwipeHeight = null
        savedSwipeTopMargin = 0
        savedSwipeBottomMargin = 0
        paneAreaTop = 0
        restoreEngineView()
        // Fenix's initializeEngineView (through restoreEngineView) restored the main engine's
        // single-tab max height; clear split's last clipping so the restored behavior starts at rest.
        engineView.setVerticalClipping(0)
        mainEngineClipping.reset()
        if (mainPaused) {
            if (keepMainPaused) {
                awaitingMainResume = true
            } else {
                awaitingMainResume = false
                mainPaused = false
                resumeMainSession()
            }
        }
    }

    /** The watcher says the split is no longer displayed: tear the panes down and follow selection again. */
    private fun syncHidden() {
        if (shownGroup != null || mainHeader != null || mainChrome != null || extraPanes.isNotEmpty() ||
            dividerHandles.isNotEmpty()
        ) {
            hide(keepMainPaused = false)
        }
    }

    /** Focus only: all views stay pinned to their pane; selection moves to the tapped pane's tab. */
    private fun focusPane(index: Int) {
        val group = shownGroup ?: return
        val paneId = group.paneIds.getOrNull(index) ?: return
        if (store.state.selectedTabId != paneId) selectTab(paneId)
    }

    /** Opens the tap-to-apply snap overlay for the focused pane from the divider menu. */
    private fun openAdjustOverlay() {
        if (fullscreenPaneIndex != null) return
        val group = shownGroup ?: return
        val focusedId = store.state.selectedTabId?.takeIf { it in group.paneIds } ?: return
        val layout = currentSplitLayout ?: return
        val overlay = snapOverlay ?: return
        finishAdjustOverlay()
        adjustPaneId = focusedId
        overlay.setCornerZones(group.paneIds.size >= 3)
        overlay.show(layout.area)
        place(overlay, 0, 0, browserLayout.width, browserLayout.height)
        overlay.bringToFront()
        toolbarViews().forEach { it.bringToFront() }
    }

    private fun applyAdjustZone(zone: SplitSnapZone) {
        val paneId = adjustPaneId ?: return
        finishAdjustOverlay()
        if (SplitView.applySnapTarget(zone, paneId, phonePresentation)) performSnapConfirm()
    }

    private fun finishAdjustOverlay() {
        adjustPaneId = null
        snapOverlay?.hide()
    }

    /** Back dismisses the open adjust overlay; returns true when it consumed the press. */
    fun dismissAdjustOverlay(): Boolean {
        if (adjustPaneId == null) return false
        finishAdjustOverlay()
        return true
    }

    private fun snapFromHeader(
        index: Int,
        zone: SplitSnapZone,
    ) {
        val group = shownGroup ?: return
        val paneId = group.paneIds.getOrNull(index) ?: return
        if (store.state.selectedTabId != paneId) selectTab(paneId)
        if (SplitView.applySnapTarget(zone, paneId, phonePresentation)) performSnapConfirm()
    }

    /**
     * Closes the tab of pane [index] through the host's remove-tab use case. Closing one of three
     * panes keeps the split on the remaining two, focusing an adjacent pane first when the closed
     * pane was focused; closing one of two dissolves the split.
     */
    private fun closePane(
        index: Int,
        splitBeforeOverride: SplitGroup? = null,
    ) {
        val group = shownGroup ?: return
        val tabId = group.paneIds.getOrNull(index) ?: return
        val splitBefore = splitBeforeOverride ?: SplitView.group.value
        if (group.paneIds.size == 3) {
            val remaining = group.paneIds.filterIndexed { paneIndex, _ -> paneIndex != index }
            if (store.state.selectedTabId !in remaining) {
                val focus = SplitView.paneToFocusAfterRemoving(group.paneIds, tabId) ?: remaining.first()
                if (store.state.selectedTabId != focus) selectTab(focus)
            }
            SplitView.removePane(tabId, from = splitBeforeOverride)
        }
        if (store.state.findTab(tabId) != null) {
            closeTab(tabId)
            onPaneClosed(tabId, splitBefore)
        }
    }

    /**
     * Detaches pane [index] from a split after a divider edge drag, keeping its tab open as an
     * ordinary tab. The pane with the larger area stays in view: on three panes the two survivors
     * stay split with their pre-drag shares and the largest surviving pane gets focus; on two panes
     * the split dissolves and the surviving (other) pane is shown.
     */
    private fun detachPane(
        index: Int,
        splitBeforeOverride: SplitGroup? = null,
    ) {
        val group = shownGroup ?: return
        val tabId = group.paneIds.getOrNull(index) ?: return
        val source = if (group.paneIds.size >= 3) splitBeforeOverride ?: group else group
        val focus = detachFocusPane(source, tabId) ?: return
        if (store.state.selectedTabId != focus) selectTab(focus)
        if (group.paneIds.size >= 3) {
            SplitView.removePane(tabId, from = splitBeforeOverride)
        } else {
            SplitView.dissolve()
        }
    }

    /** Closes the tab of the pane with [tabId] through the normal pane-removal rules. */
    private fun closePaneByTabId(tabId: String) {
        val index = shownGroup?.paneIds?.indexOf(tabId) ?: return
        closePane(index)
    }

    /** Restores a crashed pane in place: clear its crashed flag and rebind a fresh engine session. */
    private fun restoreCrashedPane(tabId: String) {
        if (shownGroup?.paneIds?.contains(tabId) != true) return
        store.dispatch(CrashAction.RestoreCrashedSessionAction(tabId))
        syncCrashCovers()
        val index = shownGroup?.paneIds?.indexOf(tabId) ?: return
        binder?.bind(index, tabId)
    }

    /** Keeps one crash cover view per crashed pane, otherwise leaving the other pane(s) free. */
    private fun syncCrashCovers() {
        val group = shownGroup
        if (group == null) {
            removeAllCrashViews()
            return
        }
        val covered = splitCrashedTabIds(group, store.state)
        val stale = crashViews.keys.filter { it !in covered }
        stale.forEach { tabId -> crashViews.remove(tabId)?.let(browserLayout::removeView) }
        if (covered.isEmpty()) return
        var added = false
        covered.forEach { tabId ->
            val view =
                crashViews.getOrPut(tabId) {
                    added = true
                    SplitPaneCrashView(context).apply {
                        style(chromeColors)
                        onRestore = { restoreCrashedPane(tabId) }
                        onClose = { closePaneByTabId(tabId) }
                    }.also { browserLayout.addView(it, CoordinatorLayout.LayoutParams(0, 0)) }
                }
            view.style(chromeColors)
            view.onRestore = { restoreCrashedPane(tabId) }
            view.onClose = { closePaneByTabId(tabId) }
            if (fullscreenPaneIndex == null) view.visibility = View.VISIBLE
        }
        if (added) {
            crashViews.values.forEach { it.bringToFront() }
            bringSplitViewsToFront()
        }
    }

    private fun removeAllCrashViews() {
        crashViews.values.forEach(browserLayout::removeView)
        crashViews.clear()
    }

    private fun placeCrashCovers(layout: SplitLayout) {
        val group = shownGroup ?: return
        crashViews.forEach { (tabId, view) ->
            val index = group.paneIds.indexOf(tabId)
            val pane = layout.panes.getOrNull(index)
            if (pane == null) {
                view.visibility = View.GONE
                return@forEach
            }
            val bounds = pane.page
            place(view, bounds.left, bounds.top, bounds.width, bounds.height)
            view.visibility = View.VISIBLE
        }
    }

    /** Goes back in pane [index]'s own tab when it has back history. */
    private fun goBackPane(index: Int) {
        val tabId = shownGroup?.paneIds?.getOrNull(index) ?: return
        if (store.state.findTab(tabId)?.content?.canGoBack == true) goBack(tabId)
    }

    /** Goes forward in pane [index]'s own tab when it has forward history. */
    private fun goForwardPane(index: Int) {
        val tabId = shownGroup?.paneIds?.getOrNull(index) ?: return
        if (store.state.findTab(tabId)?.content?.canGoForward == true) goForward(tabId)
    }

    /** Puts the pane's [url] on the clipboard and always confirms it, from either pane header. */
    private fun copyUrl(
        paneIndex: Int,
        url: String,
    ) {
        val feedback = splitCopyFeedback(paneIndex, url) ?: return
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.sideraven_copy_link), feedback.url))
    }

    override fun loadUrlInPane(
        tabId: String,
        url: String,
    ) {
        loadUrlInTab(tabId, url)
    }

    /** Re-evaluates fullscreen against the current displayed group/state. */
    private fun refreshFullscreenState() {
        when (
            val step =
                splitFullscreenStep(
                    shownGroup = shownGroup,
                    state = store.state,
                    fullScreen = SidebarGate.fullScreen.value,
                    currentIndex = fullscreenPaneIndex,
                )
        ) {
            is SplitFullscreenStep.Enter -> {
                fullscreenSuspension = step.suspension
                enterFullscreen(step.index)
            }
            SplitFullscreenStep.Exit -> exitFullscreen()
            SplitFullscreenStep.None -> Unit
        }
    }

    /** Enters fullscreen suspension for pane [index]: overlays close and only that pane shows. */
    private fun enterFullscreen(index: Int) {
        val group = shownGroup ?: return
        if (index !in group.paneIds.indices) return
        dismissPanePicker()
        dividerMenu?.dismiss()
        dividerMenu = null
        finishAdjustOverlay()
        toolbarMotion.deactivate(restoreSwipeBehavior = false)
        fullscreenPaneIndex = index
        applyPanes()
    }

    /** Restores the split chrome and lays every pane out again after fullscreen exits. */
    private fun exitFullscreen(
        restoreFocus: Boolean = true,
        relayout: Boolean = true,
    ) {
        val suspension = fullscreenSuspension
        fullscreenSuspension = null
        fullscreenPaneIndex = null
        finishAdjustOverlay()
        swipeRefresh.visibility = View.VISIBLE
        mainChrome?.visibility = View.VISIBLE
        mainHeader?.visibility = if (headersShown) View.VISIBLE else View.GONE
        val density = context.resources.displayMetrics.density
        val headerHeight = (splitPaneHeaderHeightDp(headerMode, headersShown) * density).roundToInt()
        extraPanes.forEach { extra ->
            extra.container.visibility = View.VISIBLE
            extra.container.translationY = 0f
            extra.chrome.visibility = View.VISIBLE
            extra.header.visibility = if (headersShown) View.VISIBLE else View.GONE
            extra.container.setHeader(headersShown, headerHeight)
        }
        dividerHandles.forEach { it.visibility = View.VISIBLE }
        bringSplitViewsToFront()
        if (relayout) applyPanes()
        if (restoreFocus && suspension != null) {
            val available = store.state.tabs.map { it.id }.toSet()
            val restored = suspension.restore(available)
            val focus = restored.focusedTabId
            val group = shownGroup
            if (focus != null && focus != store.state.selectedTabId && group != null && focus in group.paneIds) {
                selectTab(focus)
            }
        }
    }

    /** Binds every header to its pane tab and moves the focus outline to the selected pane. */
    private fun updateChrome() {
        val group = shownGroup ?: return
        group.paneIds.forEachIndexed { index, tabId ->
            updateHeader(headerAt(index), tabId)
        }
        val focused = focusedPaneIndex(group.paneIds, store.state.selectedTabId)
        allChromes().forEachIndexed { index, chrome ->
            chrome.setFocused(focused == index)
        }
    }

    private fun updateHeader(
        header: SplitPaneHeaderView?,
        tabId: String?,
    ) {
        header ?: return
        val tab = tabId?.let { store.state.findTab(it) }
        header.update(
            title = tab?.content?.title,
            url = tab?.content?.url,
            canGoBack = tab?.content?.canGoBack == true,
            canGoForward = tab?.content?.canGoForward == true,
        )
    }

    private fun headerAt(index: Int): SplitPaneHeaderView? =
        if (index == 0) mainHeader else extraPanes.getOrNull(index - 1)?.header

    private fun allChromes(): List<SplitPaneChromeView> =
        if (mainChrome != null) {
            listOf(mainChrome!!) + extraPanes.map { it.chrome }
        } else {
            extraPanes.map { it.chrome }
        }

    /** Applies the resolved theme colours and Corner radius to every pane card, header and divider handle. */
    private fun applyChromeStyle() {
        val density = context.resources.displayMetrics.density
        val radiusPx = splitPaneCornerRadiusPx(cornerRadiusDp, density)
        mainHeader?.style(chromeColors, radiusPx)
        mainChrome?.style(radiusPx, chromeColors)
        extraPanes.forEach { extra ->
            extra.header.style(chromeColors, radiusPx)
            extra.chrome.style(radiusPx, chromeColors)
        }
        dividerHandles.forEach { it.style(radiusPx, chromeColors) }
        crashViews.values.forEach { it.style(chromeColors) }
        snapOverlay?.style(chromeColors, radiusPx)
        tabDragOverlay?.style(chromeColors, radiusPx)
        if (shownGroup != null || mainChrome != null) {
            browserLayout.background =
                GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(chromeColors.frameTop, chromeColors.frameBottom),
                )
        }
    }

    private fun afterPaneShown(index: Int) {
        if (index == 0) return
        shownSlots += index
        val group = shownGroup
        val ready =
            group != null && (1 until group.paneIds.size).all { paneIndex -> paneIndex in shownSlots }
        if (ready) {
            paneReady = true
            // The panes draw their pages within a few frames; the pictures can go then.
            if (covers.isNotEmpty()) {
                browserLayout.removeCallbacks(dropCovers)
                browserLayout.postDelayed(dropCovers, COVER_AFTER_BIND_MS)
            }
        }
        boostGroup()
    }

    private fun captureMainCover() {
        val callback: (Bitmap?) -> Unit = { picture ->
            if (picture != null) {
                browserLayout.post {
                    if (shownGroup == null) return@post
                    val frame = mainPageFrame
                    if (frame.width > 0 && frame.height > 0) {
                        showCover(picture, frame)
                        browserLayout.removeCallbacks(dropCovers)
                        browserLayout.postDelayed(dropCovers, if (paneReady) COVER_AFTER_BIND_MS else COVER_TIMEOUT_MS)
                    }
                }
            }
        }
        runCatching { engineView.captureThumbnail(callback) }.onFailure { }
    }

    private fun showCover(
        picture: Bitmap,
        frame: Frame,
    ) {
        val view =
            ImageView(context).apply {
                scaleType = ImageView.ScaleType.FIT_XY
                setImageBitmap(picture)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                translationY = toolbarMotion.geometry()?.cardTranslationY ?: 0f
            }
        browserLayout.addView(
            view,
            CoordinatorLayout.LayoutParams(frame.width, frame.height).apply { setMargins(frame.left, frame.top, 0, 0) },
        )
        covers += view
    }

    private fun removeCovers() {
        browserLayout.removeCallbacks(dropCovers)
        covers.forEach(browserLayout::removeView)
        covers.clear()
    }

    /** Where boundary [boundaryIndex]'s divider handle is now: its branch region, gutter and centre. */
    private fun dividerDragGeometry(boundaryIndex: Int): SplitDividerDragGeometry? {
        val layout = currentSplitLayout ?: return null
        val group = shownGroup ?: return null
        val density = context.resources.displayMetrics.density
        val minSize = (splitMinPaneMainDp(phonePresentation) * density).roundToInt()
        return splitDividerDragGeometryFor(group, layout, boundaryIndex, dividerThickness, minSize)
    }

    /** Applies a divider ratio: flat runs keep sibling boundaries adjacent-only; nested trees set the branch weight. */
    private fun applyDividerRatio(
        boundaryIndex: Int,
        branch: SplitBranchGeometry,
        ratio: Float,
        persist: Boolean,
    ) {
        val group = shownGroup ?: return
        if (group.tree.isFlatLinear()) {
            SplitView.setBoundaryRatio(boundaryIndex, ratio, persist)
        } else {
            SplitView.setBranchWeight(branch.path, ratio, persist)
        }
    }

    /** The handle moved: update the live branch weight (not persisted) and re-lay out the panes. */
    private fun dragDivider(
        boundaryIndex: Int,
        ratio: Float,
    ) {
        val branch = currentSplitLayout?.branches?.getOrNull(boundaryIndex) ?: return
        val group = shownGroup ?: return
        dividerDrag.onDrag(ratio)
        if (group.tree.isFlatLinear()) {
            if (group.ratios.getOrNull(boundaryIndex) == ratio) return
        } else if (branchNodeWeight(group, branch.path) == ratio) {
            return
        }
        applyDividerRatio(boundaryIndex, branch, ratio, persist = false)
        val updated = SplitView.group.value ?: return
        shownGroup = updated
        applyPanes()
    }

    private fun branchNodeWeight(
        group: SplitGroup,
        path: List<Int>,
    ): Float? = group.tree.branchAt(path)?.weight

    /** The handle was released: dissolve at an edge, otherwise settle and persist the branch weight. */
    private fun releaseDivider(
        boundaryIndex: Int,
        release: SplitDividerRelease,
    ) {
        val branch = currentSplitLayout?.branches?.getOrNull(boundaryIndex)
        if (dividerDrag.onRelease(shownGroup, branch, release)) return
        val settle = release as? SplitDividerRelease.Settle ?: return
        val target = branch ?: return
        applyDividerRatio(boundaryIndex, target, settle.ratio, persist = true)
        val updated = SplitView.group.value ?: return
        shownGroup = updated
        applyPanes()
    }

    /** A cancelled or detached divider drag clears its origin and puts the live share back. */
    private fun cancelDividerDrag() {
        val origin = dividerDrag.onDragCancel() ?: return
        val current = SplitView.group.value ?: return
        if (current.paneIds != origin.paneIds) return
        SplitView.setTree(origin.tree, persist = false)
        if (shownGroup == null) return
        val restored = SplitView.group.value ?: return
        shownGroup = restored
        applyPanes()
    }

    /** A TalkBack resize action: move boundary [boundaryIndex] in a step and persist the branch weight. */
    private fun resizeDivider(
        boundaryIndex: Int,
        direction: SplitDividerResizeDirection,
    ) {
        val group = shownGroup ?: return
        val layout = currentSplitLayout ?: return
        val branch = layout.branches.getOrNull(boundaryIndex) ?: return
        val density = context.resources.displayMetrics.density
        val minSize = (splitMinPaneMainDp(phonePresentation) * density).roundToInt()
        if (group.tree.isFlatLinear()) {
            val vertical = group.orientation == SplitOrientation.Vertical
            val mainLength = if (vertical) layout.area.height else layout.area.width
            val usable = mainLength - (group.paneIds.size - 1) * dividerThickness
            val minFraction = if (usable > 0) minSize.toFloat() / usable else 0f
            val next = splitDividerResizedRatios(group.ratios, boundaryIndex, direction, minFraction) ?: return
            if (next == group.ratios) return
            SplitView.setRatios(next)
            val updated = SplitView.group.value ?: return
            shownGroup = updated
            applyPanes()
            return
        }
        val branchNode = group.tree.branchAt(branch.path) ?: return
        val vertical = branch.orientation == SplitOrientation.Vertical
        val mainLength = if (vertical) branch.region.height else branch.region.width
        val usable = mainLength - branch.gutterCount * dividerThickness
        val minFirst = minLeafBudgetAlong(branchNode.first, branch.orientation, minSize)
        val minSecond = minLeafBudgetAlong(branchNode.second, branch.orientation, minSize)
        val canClamp = minSize > 0 && usable > 0 && minFirst.toLong() + minSecond.toLong() <= usable.toLong()
        val minLow = if (canClamp) minFirst.toFloat() / usable else 0f
        val minHigh = if (canClamp) minSecond.toFloat() / usable else 0f
        val lower = maxOf(minLow, SPLIT_DIVIDER_MIN_RATIO, 0.0001f)
        val upper = minOf(1f - minHigh, SPLIT_DIVIDER_MAX_RATIO, 0.9999f)
        if (lower > upper) return
        val delta = if (direction == SplitDividerResizeDirection.Left) -SPLIT_DIVIDER_RESIZE_STEP else SPLIT_DIVIDER_RESIZE_STEP
        val next = (branchNode.weight + delta).coerceIn(lower, upper)
        SplitView.setBranchWeight(branch.path, next)
        val updated = SplitView.group.value ?: return
        shownGroup = updated
        applyPanes()
    }

    /** The divider's haptic ticks through the shared vocabulary and Haptic feedback setting. */
    private fun performDividerHaptic(
        anchor: View,
        haptic: SplitDividerHaptic,
    ) {
        SideravenHaptics.perform(anchor, haptic.toSideravenHaptic())
    }

    /** Confirms a snap zone that changed the split, silent when Haptic feedback is off. */
    private fun performSnapConfirm(anchor: View = browserLayout) {
        SideravenHaptics.perform(anchor, SideravenHaptic.Confirm)
    }

    /** Opens the compact divider menu anchored to the handle: actions depend on the pane count. */
    private fun hideTabDragOverlay() {
        tabDragContentTarget = null
        tabDragOverlay?.hide()
    }

    private fun resolveTabDragTarget(
        tabId: String,
        windowX: Float,
        windowY: Float,
    ): TabDragContentTarget? {
        if (SidebarTabDragGate.regionAtWindowX(windowX) != SidebarTabDragRegion.Content) return null
        val location = IntArray(2)
        browserLayout.getLocationInWindow(location)
        val x = windowX - location[0]
        val y = windowY - location[1]
        val phone = phonePresentation
        val displayedGroup = SplitView.group.value?.takeIf { SplitView.isDisplayed(it, store.state) }
        if (displayedGroup != null) {
            val area = currentSplitLayout?.area ?: return null
            if (x < area.left || x >= area.left + area.width || y < area.top || y >= area.top + area.height) return null
            val group = displayedGroup
            val adding = tabId !in group.paneIds
            if (group.paneIds.size > splitMaxPanes(phone)) return null
            if (adding && group.paneIds.size >= splitMaxPanes(phone)) return null
            if (adding && group.paneIds.size != 2) return null
            val corners = (adding && group.paneIds.size == 2) || (!adding && group.paneIds.size == 3)
            val zone = splitSnapZoneAt(x, y, area, phone, corners) ?: return null
            return TabDragContentTarget(area, corners, zone)
        }
        val current = store.state.selectedTabId ?: return null
        if (current == tabId) return null
        val area = SplitPaneBounds(swipeRefresh.left, swipeRefresh.top, swipeRefresh.width, swipeRefresh.height)
        if (area.width < 2 || area.height < 2) return null
        val zone = splitSnapZoneAt(x, y, area, phone, corners = false) ?: return null
        return TabDragContentTarget(area, corners = false, zone = zone)
    }

    override fun onSidebarTabDrag(
        tabId: String,
        windowX: Float,
        windowY: Float,
    ): Boolean {
        if (fullscreenPaneIndex != null) {
            hideTabDragOverlay()
            return false
        }
        val target = resolveTabDragTarget(tabId, windowX, windowY)
        if (target == null) {
            hideTabDragOverlay()
            return false
        }
        val overlay =
            tabDragOverlay
                ?: SplitSnapOverlayView(context).also { created ->
                    val density = context.resources.displayMetrics.density
                    created.style(chromeColors, splitPaneCornerRadiusPx(cornerRadiusDp, density))
                    created.visibility = View.GONE
                    browserLayout.addView(created, CoordinatorLayout.LayoutParams(0, 0))
                    tabDragOverlay = created
                }
        overlay.setPhoneMode(phonePresentation)
        overlay.setCornerZones(target.corners)
        place(overlay, 0, 0, browserLayout.width, browserLayout.height)
        overlay.show(target.area)
        overlay.setActiveZone(target.zone)
        overlay.bringToFront()
        toolbarViews().forEach { it.bringToFront() }
        tabDragContentTarget = target
        return true
    }

    override fun onSidebarTabDragEnd() {
        hideTabDragOverlay()
    }

    override fun onSidebarTabDrop(
        tabId: String,
        windowX: Float,
        windowY: Float,
    ): Boolean {
        val target = resolveTabDragTarget(tabId, windowX, windowY)
        hideTabDragOverlay()
        if (target == null) return false
        if (store.state.findTab(tabId) == null) return false
        val phone = phonePresentation
        val displayedGroup = SplitView.group.value?.takeIf { SplitView.isDisplayed(it, store.state) }
        val selected = store.state.selectedTabId
        if (displayedGroup != null) {
            val group = displayedGroup
            if (tabId in group.paneIds) {
                val applied = SplitView.applySnapTarget(target.zone, tabId, phone)
                if (applied) performSnapConfirm()
                return applied
            }
            if (group.paneIds.size != 2) return false
            val afterPaneId = group.paneIds.lastOrNull() ?: return false
            if (!SplitView.addPane(tabId, phone)) return false
            arrangeAddedPane(tabId, afterPaneId)
            SplitView.applySnapTarget(target.zone, tabId, phone)
            selectTab(tabId)
            performSnapConfirm()
            return true
        }
        if (selected == null || selected == tabId) return false
        val orientation = splitOrientationForZone(target.zone)
        if (phone) {
            val start = phoneContentDropStart(selected, tabId, target.zone) ?: return false
            SplitView.start(start.first, start.second, phone = true, orientation = orientation)
            selectTab(tabId)
            performSnapConfirm()
            return true
        }
        val paneIds =
            when (target.zone) {
                SplitSnapZone.Left, SplitSnapZone.Top -> listOf(tabId, selected)
                SplitSnapZone.Right, SplitSnapZone.Bottom, SplitSnapZone.Center -> listOf(selected, tabId)
                else -> return false
            }
        SplitView.replaceGroup(SplitGroup(paneIds, orientation, equalSplitRatios(2)))
        selectTab(tabId)
        performSnapConfirm()
        return true
    }

    private fun showDividerMenu(anchor: View) {
        val group = shownGroup ?: return
        dividerMenu?.dismiss()
        val boundary = dividerHandles.indexOf(anchor)
        val branchOrientation =
            currentSplitLayout?.branches?.getOrNull(boundary)?.orientation
                ?: group.orientation
        val modeStore = PreferencesSidebarModeStore.get(context)
        val canvasOn =
            if (branchOrientation == SplitOrientation.Vertical) {
                modeStore.dynamicCanvasSplit.value
            } else {
                modeStore.canvasSplitMode.value
            }
        val popup =
            SplitDividerMenuPopup(
                context = context,
                colors = chromeColors,
                paneCount = group.paneIds.size,
                phone = phonePresentation,
                branchOrientation = branchOrientation,
                canvasOn = canvasOn,
            ) { action ->
                val current = shownGroup
                if (current != null) {
                    when (
                        val command =
                            splitDividerMenuCommand(
                                action = action,
                                paneIds = current.paneIds,
                                selectedTabId = store.state.selectedTabId,
                                phone = phonePresentation,
                                branchOrientation = branchOrientation,
                                canvasOn = canvasOn,
                            )
                    ) {
                        SplitDividerMenuCommand.Dissolve -> SplitView.dissolve()
                        is SplitDividerMenuCommand.CloseTab -> {
                            val index = current.paneIds.indexOf(command.tabId)
                            if (index >= 0) closePane(index)
                        }
                        SplitDividerMenuCommand.Adjust -> openAdjustOverlay()
                        SplitDividerMenuCommand.AddPane -> showAddPanePicker(anchor)
                        is SplitDividerMenuCommand.ToggleCanvas -> {
                            if (command.orientation == SplitOrientation.Horizontal) {
                                modeStore.canvasSplitMode.set(command.enabled)
                            } else {
                                modeStore.dynamicCanvasSplit.set(command.enabled)
                            }
                            applyPanes()
                        }
                        SplitDividerMenuCommand.None -> Unit
                    }
                }
            }
        popup.onDismiss = {
            if (dividerMenu === popup) dividerMenu = null
            SideravenTips.dismissIfActive(SideravenTip.DividerMenu)
        }
        dividerMenu = popup
        popup.show(anchor) { bounds ->
            SideravenTips.request(
                tip = SideravenTip.DividerMenu,
                anchor = bounds,
                surface = TipSurface.Main,
                context = TipContext(splitActive = true),
            )
        }
    }

    /** Lets the user choose another same-Space tab and adds it as the focused third pane. */
    private fun showAddPanePicker(anchor: View) {
        val group = shownGroup ?: return
        val spaces = runCatching { Spaces.get(context) }.getOrNull()
        val spacesData = spaces?.data
        val excludedTabIds =
            buildSet {
                addAll(runCatching { spaces?.pinnedLinks?.value?.values }.getOrNull().orEmpty())
                addAll(Essentials.processLinks.value.values)
            }
        val candidates =
            splitAddPaneCandidates(
                tabs = store.state.tabs.sortedByDescending { it.lastAccess },
                paneIds = group.paneIds,
                excludedTabIds = excludedTabIds,
                phone = phonePresentation,
            ) { tabId -> spacesData?.spaceOf(tabId) }
        val rows = splitAddPaneRows(candidates)
        dismissPanePicker()
        val popup =
            SplitAddPanePickerPopup(context, chromeColors, rows) { row ->
                addThirdPane(row.tabId)
            }
        popup.onDismiss = {
            if (panePickerPopup === popup) {
                panePickerPopup = null
                panePickerIconsJob?.cancel()
                panePickerIconsJob = null
            }
        }
        panePickerPopup = popup
        popup.show(anchor)
        startPanePickerIcons(popup, rows)
    }

    /** Resolves stored favicons off the main thread, cancelling when the picker closes or stops. */
    private fun startPanePickerIcons(
        popup: SplitAddPanePickerPopup,
        rows: List<SplitAddPaneRow>,
    ) {
        panePickerIconsJob?.cancel()
        panePickerIconsJob =
            lifecycleOwner.lifecycleScope.launch {
                loadSplitAddPaneIcons(
                    rows = rows,
                    isActive = { panePickerPopup === popup && popup.isShowing() },
                    tabExists = { tabId -> store.state.findTab(tabId) != null },
                    loadIcon = { url ->
                        withContext(Dispatchers.IO) {
                            runCatching { IconStore.get(context).get(url) }.getOrNull()
                        }
                    },
                    bindIcon = { tabId, icon -> popup.bindRowIcon(tabId, icon) },
                )
            }
    }

    private fun addThirdPane(tabId: String) {
        val group = shownGroup ?: return
        if (store.state.findTab(tabId) == null) return
        if (group.paneIds.size >= splitMaxPanes(phonePresentation)) return
        val afterPaneId = group.paneIds.lastOrNull() ?: return
        if (!SplitView.addPane(tabId, phonePresentation)) return
        arrangeAddedPane(tabId, afterPaneId)
        selectTab(tabId)
    }

    private fun dismissPanePicker() {
        panePickerIconsJob?.cancel()
        panePickerIconsJob = null
        val popup = panePickerPopup ?: return
        panePickerPopup = null
        popup.onDismiss = null
        popup.dismiss()
    }

    /** Switches between compact phone and tablet headers/layouts when the smallest width changes. */
    private fun updatePhonePresentation(phone: Boolean) {
        if (phone == phonePresentation) return
        phonePresentation = phone
        headersShown = splitPaneHeadersShown(SidebarGate.toolbarHidden.value, phonePresentation)
        val density = context.resources.displayMetrics.density
        val headerHeight = (splitPaneHeaderHeightDp(headerMode, headersShown) * density).roundToInt()
        mainHeader?.setMode(headerMode)
        extraPanes.forEach { extra ->
            extra.header.setMode(headerMode)
            extra.container.setHeader(headersShown, headerHeight)
        }
        snapOverlay?.setPhoneMode(phonePresentation)
        applyChromeStyle()
        applyHeaderVisibility()
    }

    private fun canvasSplitActive(): Boolean =
        splitCanvasEnabled(phonePresentation, PreferencesSidebarModeStore.get(context).canvasSplitMode.value)

    private fun dynamicCanvasActive(): Boolean =
        dynamicCanvasSplitEnabled(setting = PreferencesSidebarModeStore.get(context).dynamicCanvasSplit.value)

    private fun applyPaneTransforms() {
        val group = shownGroup
        val toolbarY = toolbarMotion.geometry()?.cardTranslationY ?: 0f
        val mainTranslation =
            group?.paneIds?.getOrNull(0)?.let { canvasTranslations[it] } ?: SplitCanvasTranslation.Zero
        swipeRefresh.translationX = mainTranslation.dx
        swipeRefresh.translationY = toolbarY + mainTranslation.dy
        mainChrome?.let {
            it.translationX = mainTranslation.dx
            it.translationY = toolbarY + mainTranslation.dy
        }
        mainHeader?.let {
            it.translationX = mainTranslation.dx
            it.translationY = toolbarY + mainTranslation.dy
        }
        extraPanes.forEachIndexed { index, extra ->
            val tabId = group?.paneIds?.getOrNull(index + 1)
            val translation = tabId?.let { canvasTranslations[it] } ?: SplitCanvasTranslation.Zero
            extra.container.translationX = translation.dx
            extra.container.translationY = toolbarY + translation.dy
        }
        applyCanvasOverlayTransforms(toolbarY)
    }

    /** Keeps handles, crash covers and slivers moving with the canvas spring and sliver-drag preview. */
    private fun applyCanvasOverlayTransforms(toolbarY: Float) {
        val current = canvasTranslations
        val target = canvasTargetTranslations
        val layout = currentSplitLayout
        dividerHandles.forEachIndexed { boundary, handle ->
            val branch = layout?.branches?.getOrNull(boundary)
            val delta = splitCanvasOverlayTranslation(branch?.anchorTabId, current, target)
            handle.translationX = delta.dx
            handle.translationY = toolbarY + delta.dy
        }
        crashViews.forEach { (tabId, view) ->
            val delta = splitCanvasOverlayTranslation(tabId, current, target)
            view.translationX = delta.dx
            view.translationY = toolbarY + delta.dy
        }
        sliverViews.forEach { view ->
            val delta = splitCanvasOverlayTranslation(view.currentSliver?.targetTabId, current, target)
            view.translationX = delta.dx
            view.translationY = toolbarY + delta.dy
        }
        val mainTabId = shownGroup?.paneIds?.getOrNull(0)
        val coverDelta = splitCanvasOverlayTranslation(mainTabId, current, target)
        covers.forEach { cover ->
            cover.translationX = coverDelta.dx
            cover.translationY = toolbarY + coverDelta.dy
        }
    }

    private fun cancelCanvasAnimator() {
        val running = canvasAnimator
        canvasAnimator = null
        running?.cancel()
    }

    private fun animateCanvasTo(
        start: Map<String, SplitCanvasTranslation>,
        target: Map<String, SplitCanvasTranslation>,
    ) {
        cancelCanvasAnimator()
        if (!splitCanvasAnimates(PreferencesSidebarModeStore.get(context).animations.value)) {
            canvasTranslations = target
            applyPaneTransforms()
            return
        }
        val animator =
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = SPLIT_CANVAS_SPRING_DURATION_MS
                interpolator = SplitCanvasSpringInterpolator()
                addUpdateListener { animation ->
                    val progress = animation.animatedValue as Float
                    canvasTranslations = splitCanvasLerpTranslations(start, target, progress)
                    applyPaneTransforms()
                }
                addListener(
                    object : AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: Animator) {
                            if (canvasAnimator === animation) {
                                canvasAnimator = null
                                canvasTranslations = target
                                applyPaneTransforms()
                            }
                        }
                    },
                )
            }
        canvasAnimator = animator
        animator.start()
    }

    private fun syncCanvasSliverViews(slivers: List<SplitCanvasSliver>) {
        while (sliverViews.size < slivers.size) {
            val view = SplitCanvasSliverView(context)
            browserLayout.addView(view, CoordinatorLayout.LayoutParams(0, 0))
            sliverViews += view
        }
        while (sliverViews.size > slivers.size) {
            val view = sliverViews.removeAt(sliverViews.lastIndex)
            browserLayout.removeView(view)
        }
        slivers.forEachIndexed { index, sliver ->
            val view = sliverViews[index]
            val tab = store.state.findTab(sliver.targetTabId)
            val text = splitPaneDisplayText(tab?.content?.title, tab?.content?.url, headerMode).takeIf { it.isNotBlank() }
            val label =
                if (text != null) {
                    context.getString(R.string.sideraven_split_focus_pane_of, text)
                } else {
                    context.getString(R.string.sideraven_split_focus_pane)
                }
            view.bind(sliver, label)
            view.onTap = {
                val current = shownGroup
                if (current != null) {
                    val targetIndex = current.paneIds.indexOf(sliver.targetTabId)
                    if (targetIndex >= 0) focusPane(targetIndex)
                }
            }
            view.onDragStart = { startSliverDrag(sliver) }
            view.onDrag = { delta -> updateSliverDrag(delta) }
            view.onDragEnd = { endSliverDrag() }
            view.onDragCancel = { cancelSliverDrag() }
            place(view, sliver.bounds.left, sliver.bounds.top, sliver.bounds.width, sliver.bounds.height)
            view.visibility = View.VISIBLE
        }
    }

    private fun clearCanvasSliverViews() {
        sliverViews.forEach(browserLayout::removeView)
        sliverViews.clear()
        SideravenTips.dismissIfActive(SideravenTip.CanvasSliver)
    }

    private fun startSliverDrag(sliver: SplitCanvasSliver) {
        val params = canvasParams ?: return
        cancelCanvasAnimator()
        canvasTranslations = canvasTargetTranslations
        applyPaneTransforms()
        val targetLayout =
            splitCanvasLayout(
                group = params.group,
                focusedTabId = sliver.targetTabId,
                areaLeft = params.areaLeft,
                areaTop = params.areaTop,
                areaWidth = params.areaWidth,
                areaHeight = params.areaHeight,
                gutterWidth = params.gutterWidth,
                headerHeight = params.headerHeight,
                minPaneMainSizePx = params.minPaneMainSizePx,
                horizontalCanvas = params.horizontalCanvas,
                verticalCanvas = params.verticalCanvas,
            ) ?: return
        val targetPane = targetLayout.layout.panes.getOrNull(sliver.targetPaneIndex) ?: return
        val horizontal = sliver.edge == SplitCanvasSliverEdge.Left || sliver.edge == SplitCanvasSliverEdge.Right
        val extent = (if (horizontal) targetPane.card.width else targetPane.card.height).toFloat()
        if (extent <= 0f) return
        sliverDrag = SliverDragState(sliver = sliver, targetTranslations = targetLayout.translations, paneExtentPx = extent)
    }

    private fun updateSliverDrag(deltaPx: Float) {
        val drag = sliverDrag ?: return
        drag.fraction = splitCanvasPreviewFraction(drag.sliver, deltaPx, drag.paneExtentPx)
        canvasTranslations = splitCanvasLerpTranslations(canvasTargetTranslations, drag.targetTranslations, drag.fraction)
        applyPaneTransforms()
    }

    private fun endSliverDrag() {
        val drag = sliverDrag ?: return
        sliverDrag = null
        val current = shownGroup ?: return
        val targetIndex = current.paneIds.indexOf(drag.sliver.targetTabId)
        if (splitCanvasDragCommits(drag.fraction) && targetIndex >= 0) {
            focusPane(targetIndex)
        } else {
            animateCanvasTo(canvasTranslations, canvasTargetTranslations)
        }
    }

    private fun cancelSliverDrag() {
        if (sliverDrag == null) return
        sliverDrag = null
        animateCanvasTo(canvasTranslations, canvasTargetTranslations)
    }

    /**
     * The pane cards sized to their shares, headers on top (when Fenix's toolbar is hidden) and a
     * gutter between each adjacent pair. With the dynamic toolbar shown the split area lies at
     * full content height and its cards translate with the toolbar (a top toolbar) or stay put
     * while the toolbar overlays at the bottom; fixed or hidden toolbars keep their own margins.
     * With Canvas split mode active the layout's canvas branches slide as a fixed-size strip: the
     * views are placed from the stable base geometry and only translated on focus changes.
     */
    private fun applyPanes() {
        val group = shownGroup ?: return
        val paneCount = group.paneIds.size
        val expectedExtras = (paneCount - 1).coerceAtLeast(0)
        if (extraPanes.size != expectedExtras) return
        syncCrashCovers()
        val fullscreenIndex = fullscreenPaneIndex
        if (fullscreenIndex != null) {
            if (fullscreenIndex in 0 until paneCount) {
                crashViews.values.forEach { it.visibility = View.GONE }
                cancelCanvasAnimator()
                sliverDrag = null
                applyFullscreenPane(fullscreenIndex)
                return
            }
            exitFullscreen(restoreFocus = false, relayout = false)
        }
        val width = browserLayout.width
        if (width <= 0) return
        val phone = phonePresentation
        syncToolbarMotion()
        val geometry = toolbarMotion.geometry()
        val density = context.resources.displayMetrics.density
        val headerHeight = (splitPaneHeaderHeightDp(headerMode, headersShown) * density).roundToInt()
        val horizontalCanvas = canvasSplitActive()
        val verticalCanvas = dynamicCanvasActive()
        val toolbarHidden = SidebarGate.toolbarHidden.value
        val (fixedTop, fixedBottom) =
            if (geometry == null && !toolbarHidden) fixedToolbarAreaInsets() else 0 to 0
        val insets =
            splitPaneAreaInsets(
                dynamicToolbar = geometry != null,
                toolbarHidden = toolbarHidden,
                headerOnlyTop = paneAreaTop,
                headerOnlyBottom = savedSwipeBottomMargin,
                fixedTop = fixedTop,
                fixedBottom = fixedBottom,
            )
        val areaTop = insets.top
        val bottomSpace = insets.bottom
        val areaHeight =
            browserLayout.height - browserLayout.paddingTop - browserLayout.paddingBottom - areaTop - bottomSpace
        if (areaHeight <= 0) return
        val minPaneMainSizePx = (splitMinPaneMainDp(phone) * density).roundToInt()
        val canvas =
            splitCanvasLayout(
                group = group,
                focusedTabId = store.state.selectedTabId,
                areaLeft = 0,
                areaTop = areaTop,
                areaWidth = width,
                areaHeight = areaHeight,
                gutterWidth = dividerThickness,
                headerHeight = headerHeight,
                minPaneMainSizePx = minPaneMainSizePx,
                horizontalCanvas = horizontalCanvas,
                verticalCanvas = verticalCanvas,
            )
        val placementPanes: List<SplitPaneGeometry>
        val layout: SplitLayout
        if (canvas != null) {
            canvasParams =
                CanvasParams(
                    group = group,
                    areaLeft = 0,
                    areaTop = areaTop,
                    areaWidth = width,
                    areaHeight = areaHeight,
                    gutterWidth = dividerThickness,
                    headerHeight = headerHeight,
                    minPaneMainSizePx = minPaneMainSizePx,
                    horizontalCanvas = horizontalCanvas,
                    verticalCanvas = verticalCanvas,
                )
            placementPanes = canvas.basePanes
            layout = canvas.layout
            canvasTargetTranslations = canvas.translations
            if (sliverDrag == null) {
                val key = CanvasLayoutKey(group.tree, layout.area, headerHeight, horizontalCanvas, verticalCanvas)
                val focused = canvas.focusedTabId
                if (canvasLayoutKey == key && canvasFocusTabId == focused) {
                    if (canvasAnimator?.isRunning != true) {
                        canvasTranslations = canvas.translations
                    }
                } else if (canvasLayoutKey == key && canvasFocusTabId != null) {
                    canvasLayoutKey = key
                    canvasFocusTabId = focused
                    animateCanvasTo(canvasTranslations, canvas.translations)
                } else {
                    cancelCanvasAnimator()
                    canvasLayoutKey = key
                    canvasFocusTabId = focused
                    canvasTranslations = canvas.translations
                }
            }
            syncCanvasSliverViews(canvas.slivers)
        } else {
            if (canvasLayoutKey != null || sliverViews.isNotEmpty()) {
                cancelCanvasAnimator()
                sliverDrag = null
                canvasLayoutKey = null
                canvasFocusTabId = null
                canvasParams = null
                canvasTranslations = emptyMap()
                canvasTargetTranslations = emptyMap()
                clearCanvasSliverViews()
            }
            val normal =
                splitTreeLayout(
                    tree = group.tree,
                    areaLeft = 0,
                    areaTop = areaTop,
                    areaWidth = width,
                    areaHeight = areaHeight,
                    gutterWidth = dividerThickness,
                    headerHeight = headerHeight,
                    minPaneMainSizePx = minPaneMainSizePx,
                ) ?: return
            placementPanes = normal.panes
            layout = normal
        }
        currentSplitLayout = layout
        val mainPane = placementPanes[0]
        val swipeParams = swipeRefresh.layoutParams as CoordinatorLayout.LayoutParams
        // The dynamic top toolbar moves the split area with translationY; the main page's margin
        // only supplies the rest of the distance to the pane's top.
        val desiredTranslation = geometry?.cardTranslationY ?: 0f
        val pageLeftMargin = mainPane.page.left
        val pageTopMargin = (mainPane.page.top - desiredTranslation.roundToInt()).coerceAtLeast(0)
        val pageWidth = mainPane.page.width
        val pageHeight = mainPane.page.height
        if (swipeParams.width != pageWidth ||
            swipeParams.height != pageHeight ||
            swipeParams.leftMargin != pageLeftMargin ||
            swipeParams.topMargin != pageTopMargin ||
            swipeParams.rightMargin != 0 ||
            swipeParams.bottomMargin != 0
        ) {
            swipeParams.width = pageWidth
            swipeParams.height = pageHeight
            swipeParams.setMargins(pageLeftMargin, pageTopMargin, 0, 0)
            swipeRefresh.layoutParams = swipeParams
        }
        val mainPage = layout.panes.getOrNull(0)?.page ?: mainPane.page
        mainPageFrame = Frame(mainPage.left, mainPage.top, mainPage.width, mainPage.height)
        mainHeader?.let { place(it, mainPane.header.left, mainPane.header.top, mainPane.header.width, mainPane.header.height) }
        mainChrome?.let { place(it, mainPane.card.left, mainPane.card.top, mainPane.card.width, mainPane.card.height) }
        extraPanes.forEachIndexed { extraIndex, extra ->
            val pane = placementPanes.getOrNull(extraIndex + 1) ?: return@forEachIndexed
            place(extra.container, pane.card.left, pane.card.top, pane.card.width, pane.card.height)
        }
        dividerHandles.forEachIndexed { boundary, handle ->
            val branch = layout.branches.getOrNull(boundary) ?: return@forEachIndexed
            val placement =
                splitDividerHandlePlacement(
                    gutter = branch.gutter,
                    density = density,
                    verticalSplit = branch.orientation == SplitOrientation.Vertical,
                    canvasSliverEdge = branch.canvasSliverEdge,
                )
            handle.seamOffsetPx = placement.seamOffsetPx
            handle.canvasSliverEdge = placement.canvasSliverEdge
            val activeLeft = (placement.activeBounds.left - placement.bounds.left).toFloat()
            val activeTop = (placement.activeBounds.top - placement.bounds.top).toFloat()
            handle.setActiveTouchBounds(
                left = activeLeft,
                top = activeTop,
                right = activeLeft + placement.activeBounds.width,
                bottom = activeTop + placement.activeBounds.height,
            )
            place(handle, placement.bounds.left, placement.bounds.top, placement.bounds.width, placement.bounds.height)
            handle.invalidate()
            val seamX = branch.gutter.left + branch.gutter.width / 2f
            val seamY = branch.gutter.top + branch.gutter.height / 2f
            val visible =
                if (canvas == null) {
                    true
                } else {
                    seamX >= 0f && seamX <= width.toFloat() &&
                        seamY >= areaTop.toFloat() && seamY <= (areaTop + areaHeight).toFloat()
                }
            handle.visibility = if (visible) View.VISIBLE else View.GONE
        }
        snapOverlay?.let { overlay ->
            place(overlay, 0, 0, width, browserLayout.height)
            if (adjustPaneId != null) overlay.setArea(layout.area)
        }
        placeCrashCovers(layout)
        applyMotionToViews()
        if (canvas != null) bringSplitViewsToFront()
        // Ticket 35: first-use tips near the divider handle and, when sliding canvas is active,
        // near the exposed sliver. The controller gates them (seen, cooldown, onboarding).
        dividerHandles.firstOrNull { it.visibility == View.VISIBLE }?.let { handle ->
            requestTipForView(handle, SideravenTip.SplitDivider, TipContext(splitActive = true, canvasActive = canvas != null))
        }
        if (canvas != null) {
            sliverViews.firstOrNull { it.visibility == View.VISIBLE }?.let { sliver ->
                requestTipForView(sliver, SideravenTip.CanvasSliver, TipContext(splitActive = true, canvasActive = true))
            }
        }
    }

    private fun requestTipForView(
        view: View,
        tip: SideravenTip,
        context: TipContext,
    ) {
        view.post {
            if (!view.isAttachedToWindow || view.visibility != View.VISIBLE || view.width <= 0 || view.height <= 0) {
                return@post
            }
            val location = IntArray(2)
            view.getLocationInWindow(location)
            SideravenTips.request(
                tip = tip,
                anchor = TipAnchor(location[0], location[1], location[0] + view.width, location[1] + view.height),
                surface = TipSurface.Main,
                context = context,
            )
        }
    }

    /** Lays the fullscreen pane [index] across the whole browser layout, hiding split chrome. */
    private fun applyFullscreenPane(index: Int) {
        val width = browserLayout.width
        val height = browserLayout.height
        if (width <= 0 || height <= 0) return
        mainHeader?.visibility = View.GONE
        mainChrome?.visibility = View.GONE
        mainChrome?.translationX = 0f
        mainChrome?.translationY = 0f
        mainHeader?.translationX = 0f
        mainHeader?.translationY = 0f
        dividerHandles.forEach { it.visibility = View.GONE }
        sliverViews.forEach { it.visibility = View.GONE }
        snapOverlay?.hide()
        extraPanes.forEach { extra ->
            extra.header.visibility = View.GONE
            extra.chrome.visibility = View.GONE
            extra.container.translationX = 0f
        }
        if (index == 0) {
            swipeRefresh.visibility = View.VISIBLE
            swipeRefresh.translationX = 0f
            extraPanes.forEach { it.container.visibility = View.GONE }
            val params = swipeRefresh.layoutParams as? CoordinatorLayout.LayoutParams
            if (params != null &&
                (params.width != width || params.height != height || params.topMargin != 0 || params.bottomMargin != 0)
            ) {
                params.width = width
                params.height = height
                params.topMargin = 0
                params.bottomMargin = 0
                swipeRefresh.layoutParams = params
            }
            swipeRefresh.translationY = 0f
        } else {
            val extra = extraPanes.getOrNull(index - 1) ?: return
            swipeRefresh.visibility = View.GONE
            extraPanes.forEachIndexed { extraIndex, pane ->
                pane.container.visibility = if (extraIndex == index - 1) View.VISIBLE else View.GONE
            }
            extra.container.visibility = View.VISIBLE
            extra.container.setHeader(false, 0)
            extra.container.translationY = 0f
            place(extra.container, 0, 0, width, height)
            extra.container.bringToFront()
        }
        mainEngineClipping.apply(maxHeight = 0, clipping = 0)
        extraPanes.forEach { it.clipping.apply(maxHeight = 0, clipping = 0) }
    }

    /** Shows or hides every pane header and re-lays the panes around the remaining header height. */
    private fun applyHeaderVisibility() {
        mainHeader?.visibility = if (headersShown) View.VISIBLE else View.GONE
        val density = context.resources.displayMetrics.density
        val headerHeight = (splitPaneHeaderHeightDp(headerMode, headersShown) * density).roundToInt()
        extraPanes.forEach { extra ->
            extra.header.visibility = if (headersShown) View.VISIBLE else View.GONE
            extra.container.setHeader(headersShown, headerHeight)
        }
        if (mainHeader != null || extraPanes.isNotEmpty()) applyPanes()
    }

    /**
     * Activates Sideraven's toolbar driver only while split with Fenix's dynamic toolbar visible;
     * otherwise releases it (and restores Fenix's own behavior) so single-tab scrolling works.
     */
    private fun syncToolbarMotion() {
        val wasDriving = toolbarMotion.isActive
        val chrome = splitPhoneChromePlan(phonePresentation, SidebarGate.toolbarHidden.value)
        if (shownGroup == null || !chrome.dynamicToolbar) {
            toolbarMotion.sync(
                view = null,
                toolbar = null,
                newPosition = SplitToolbarPosition.Top,
                newHeight = 0,
                restoreSwipeBehavior = false,
            )
        } else {
            val dynamic = dynamicToolbar()
            toolbarMotion.sync(
                view = dynamic?.view,
                toolbar = dynamic?.toolbar,
                newPosition = dynamic?.position ?: SplitToolbarPosition.Top,
                newHeight = dynamic?.height ?: 0,
                restoreSwipeBehavior = true,
            )
        }
        if (wasDriving != toolbarMotion.isActive) {
            mainEngineClipping.reset()
            extraPanes.forEach { it.clipping.reset() }
        }
    }

    /** The visible fixed toolbar bands in browserLayout coordinates, plus the saved page margins. */
    private fun fixedToolbarAreaInsets(): Pair<Int, Int> {
        val contentTop = browserLayout.paddingTop
        val contentBottom = browserLayout.height - browserLayout.paddingBottom
        val bands =
            toolbars().mapNotNull { toolbar ->
                val view = toolbar as? View ?: return@mapNotNull null
                if (!view.isShown || view.height <= 0) return@mapNotNull null
                val offset = view.translationY.roundToInt()
                SplitToolbarBand(
                    top = view.top + offset,
                    bottom = view.bottom + offset,
                )
            }
        return splitFixedToolbarInsets(
            contentTop = contentTop,
            contentBottom = contentBottom,
            savedTop = savedSwipeTopMargin,
            savedBottom = savedSwipeBottomMargin,
            toolbars = bands,
        )
    }

    private data class DynamicToolbar(
        val view: View,
        val toolbar: ScrollableToolbar,
        val position: SplitToolbarPosition,
        val height: Int,
    )

    private fun dynamicToolbar(): DynamicToolbar? {
        for (toolbar in toolbars()) {
            val view = toolbar as? View ?: continue
            if (!view.isShown || view.height <= 0) continue
            val params = view.layoutParams as? CoordinatorLayout.LayoutParams ?: continue
            val driven = toolbarMotion.isActive && toolbarMotion.toolbarView === view
            if (params.behavior !is EngineViewScrollingBehavior && !driven) continue
            val position =
                splitToolbarPositionForGravity(
                    gravity = params.gravity,
                    top = view.top,
                    height = view.height,
                    parentHeight = browserLayout.height,
                )
            return DynamicToolbar(view, toolbar, position, view.height)
        }
        return null
    }

    private fun paneCanScroll(index: Int): Boolean {
        val view = if (index == 0) engineView else extraPanes.getOrNull(index - 1)?.engineView ?: return false
        val detail = runCatching { view.getInputResultDetail() }.getOrNull() ?: return false
        return splitPaneScrolls(detail.canScrollToTop(), detail.canScrollToBottom())
    }

    /**
     * Applies the toolbar's translation to the whole split area and every engine view without a
     * layout pass: a top toolbar moves the main page, pane cards, chrome and covers together;
     * every pane gets Fenix's vertical clipping and dynamic toolbar max height.
     */
    private fun applyMotionToViews() {
        val geometry = toolbarMotion.geometry()
        val translation = geometry?.cardTranslationY ?: 0f
        applyPaneTransforms()
        snapOverlay?.translationY = translation
        val maxHeight = geometry?.maxHeight ?: 0
        val clipping = geometry?.verticalClipping ?: 0
        mainEngineClipping.apply(maxHeight = maxHeight, clipping = clipping)
        extraPanes.forEach { it.clipping.apply(maxHeight = maxHeight, clipping = clipping) }
    }

    private fun place(
        view: View,
        left: Int,
        top: Int,
        width: Int,
        height: Int,
    ) {
        val params = view.layoutParams as CoordinatorLayout.LayoutParams
        if (params.width == width && params.height == height && params.leftMargin == left && params.topMargin == top) {
            return
        }
        params.width = width
        params.height = height
        params.setMargins(left, top, 0, 0)
        view.layoutParams = params
    }

    private fun toolbars(): List<ScrollableToolbar> = browserLayout.children.filterIsInstance<ScrollableToolbar>().toList()

    private fun toolbarViews(): List<View> = toolbars().filterIsInstance<View>()

    private fun mainGeckoView(): GeckoView? = engineView.asView().findGeckoView()

    private fun boostGroup() {
        SplitView.tabIds().forEach { tabId ->
            store.state.findTab(tabId)?.engineState?.engineSession?.updateSessionPriority(HIGH)
        }
    }

    override fun isDrivingToolbar(): Boolean = toolbarMotion.isActive

    override fun pinPanes(group: SplitGroup) {
        val normalized =
            if (phonePresentation) {
                phonePinGroup(group, store.state.selectedTabId, store.state.tabs.map { it.id }.toSet()) ?: return
            } else {
                if (group.paneIds.size !in 2..splitMaxPanes(phonePresentation)) return
                if (group.paneIds.any { paneId -> store.state.tabs.none { it.id == paneId } }) return
                group
            }
        if (normalized != group) SplitView.replaceGroup(normalized)
        showGroup(normalized, store.state)
    }

    override fun unpinPanes() {
        if (shownGroup != null || mainHeader != null || extraPanes.isNotEmpty()) hide(keepMainPaused = true)
    }

    override fun onTabsLeaving(tabIds: Collection<String>) {
        val group = SplitView.group.value ?: return
        val leaving = tabIds.filter { it in group.paneIds }.toSet()
        if (leaving.isEmpty()) return
        val remaining = group.paneIds.filterNot { it in leaving }
        if (group.paneIds.size == 3 && leaving.size == 1 && remaining.size == 2) {
            val removedTabId = leaving.single()
            val selected = store.state.selectedTabId
            val focusId = SplitView.paneToFocusAfterRemoving(group.paneIds, removedTabId)
            if (selected != null && selected in leaving) {
                pendingFocusTabId = focusId ?: remaining.first()
            }
            SplitView.removePane(removedTabId)
            return
        }
        if (shownGroup != null || mainHeader != null || extraPanes.isNotEmpty()) hide(keepMainPaused = true)
        pendingFocusTabId = null
        SplitView.dissolve()
    }

    override fun onActionApplied() {
        if (awaitingMainResume && shownGroup == null && mainHeader == null && extraPanes.isEmpty()) {
            awaitingMainResume = false
            if (mainPaused) {
                mainPaused = false
                resumeMainSession()
            }
        }
        val focusTabId = pendingFocusTabId ?: return
        pendingFocusTabId = null
        val group = SplitView.group.value
        if (group != null &&
            focusTabId in group.paneIds &&
            store.state.selectedTabId != focusTabId &&
            store.state.findTab(focusTabId) != null
        ) {
            selectTab(focusTabId)
        }
    }

    private inner class MainRender : PaneView {
        override fun release() {
            engineView.release()
        }

        override fun render(session: EngineSession) {
            engineView.render(session)
        }
    }

    private inner class ExtraRender(
        private val extraIndex: Int,
    ) : PaneView {
        override fun release() {
            extraPanes.getOrNull(extraIndex)?.takeUnless { it.destroyed }?.engineView?.release()
        }

        override fun render(session: EngineSession) {
            extraPanes.getOrNull(extraIndex)?.takeUnless { it.destroyed }?.engineView?.render(session)
        }
    }

    private class ExtraPane(
        val engineView: EngineView,
        val clipping: SplitEngineClippingApplier,
        val container: SplitPaneView,
        val header: SplitPaneHeaderView,
        val chrome: SplitPaneChromeView,
    ) {
        /** Set before the controller removes this view; stale binder callbacks then skip it. */
        var destroyed: Boolean = false
    }

    /** The card of the tab in an extra split pane: its header on top (when shown), its page below, chrome above both. */
    @SuppressLint("ViewConstructor")
    private class SplitPaneView(
        context: Context,
        val engineView: EngineView,
        private val header: View,
        chrome: View,
        headerVisible: Boolean,
        initialHeaderHeightPx: Int,
        private val onPageTapped: () -> Unit,
        private val onTouch: ((MotionEvent) -> Unit)? = null,
    ) : FrameLayout(context) {
        private val slop = ViewConfiguration.get(context).scaledTouchSlop
        private val longPress = ViewConfiguration.getLongPressTimeout()
        private var downX = 0f
        private var downY = 0f
        private var tapping = false
        private var headerHeightPx = initialHeaderHeightPx

        init {
            header.visibility = if (headerVisible) VISIBLE else GONE
            addView(header, LayoutParams(LayoutParams.MATCH_PARENT, initialHeaderHeightPx))
            addView(
                engineView.asView(),
                LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT).apply { topMargin = initialHeaderHeightPx },
            )
            addView(chrome, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        }

        /** Shows or hides the header strip and resizes the page area to match. */
        fun setHeader(
            visible: Boolean,
            heightPx: Int,
        ) {
            val visibility = if (visible) VISIBLE else GONE
            var changed = false
            if (header.visibility != visibility) {
                header.visibility = visibility
                changed = true
            }
            if (headerHeightPx != heightPx) {
                headerHeightPx = heightPx
                val headerParams = header.layoutParams as LayoutParams
                headerParams.height = heightPx
                header.layoutParams = headerParams
                val page = engineView.asView()
                val pageParams = page.layoutParams as LayoutParams
                pageParams.topMargin = heightPx
                page.layoutParams = pageParams
                changed = true
            }
            if (changed) requestLayout()
        }

        override fun dispatchTouchEvent(event: MotionEvent): Boolean {
            onTouch?.invoke(event)
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.x
                    downY = event.y
                    // Header taps belong to the header (focus/copy/close); only the page focuses the pane.
                    tapping = event.y >= headerHeightPx
                }
                MotionEvent.ACTION_MOVE -> if (tapping && (abs(event.x - downX) > slop || abs(event.y - downY) > slop)) tapping = false
                MotionEvent.ACTION_UP -> if (tapping && event.eventTime - event.downTime < longPress) post(onPageTapped)
                MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL -> tapping = false
            }
            return super.dispatchTouchEvent(event)
        }
    }

    /**
     * Detects a tap on the main page without consuming the touch, so GeckoView still handles it
     * normally; a tap only focuses pane 0.
     */
    private class PaneTapDetector(
        context: Context,
        private val onTap: () -> Unit,
    ) : View.OnTouchListener {
        private val slop = ViewConfiguration.get(context).scaledTouchSlop
        private val longPress = ViewConfiguration.getLongPressTimeout()
        private var downX = 0f
        private var downY = 0f
        private var tapping = false

        override fun onTouch(
            view: View,
            event: MotionEvent,
        ): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.x
                    downY = event.y
                    tapping = true
                }
                MotionEvent.ACTION_MOVE -> if (abs(event.x - downX) > slop || abs(event.y - downY) > slop) tapping = false
                MotionEvent.ACTION_UP -> if (tapping && event.eventTime - event.downTime < longPress) view.post(onTap)
                MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL -> tapping = false
            }
            return false
        }
    }

    private data class Frame(
        val left: Int,
        val top: Int,
        val width: Int,
        val height: Int,
    )

    private fun View.findGeckoView(): GeckoView? =
        when (this) {
            is GeckoView -> this
            is ViewGroup -> children.firstNotNullOfOrNull { it.findGeckoView() }
            else -> null
        }

    companion object {
        private const val COVER_AFTER_BIND_MS = 120L
        private const val COVER_TIMEOUT_MS = 1_500L
    }
}

/** Fallback chrome colours from the Android theme, until the Sidebar host publishes the Zen palette. */
private fun fallbackChromeColors(context: Context): SideravenChromeColors =
    SideravenChromeColors(
        frameTop = context.getColorFromAttr(materialR.attr.colorSurface),
        frameBottom = context.getColorFromAttr(materialR.attr.colorSurface),
        headerBackground = context.getColorFromAttr(materialR.attr.colorSurfaceContainer),
        headerText = context.getColorFromAttr(materialR.attr.colorOnSurface),
        accent = context.getColorFromAttr(appcompatR.attr.colorPrimary),
        outline = context.getColorFromAttr(materialR.attr.colorOutlineVariant),
        divider = context.getColorFromAttr(materialR.attr.colorOutline),
    )
