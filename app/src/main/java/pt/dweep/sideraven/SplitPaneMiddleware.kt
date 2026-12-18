/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.os.Looper
import mozilla.components.browser.state.action.BrowserAction
import mozilla.components.browser.state.action.ContentAction
import mozilla.components.browser.state.action.EngineAction
import mozilla.components.browser.state.action.TabListAction
import mozilla.components.browser.state.selector.findTab
import mozilla.components.browser.state.state.BrowserState
import mozilla.components.browser.state.store.BrowserStore
import mozilla.components.concept.engine.EngineSession.SessionPriority.HIGH
import mozilla.components.lib.state.Middleware
import mozilla.components.lib.state.Store

/** What the split panes do when the store's tabs and selection change around them. */
interface SplitPaneListener {
    /** Called before the selection enters the group: pin the panes to their pane tabs now. */
    fun pinPanes(group: SplitGroup)

    /** Called before the selection leaves the group: unpin and release the panes now. */
    fun unpinPanes()

    /** Called before the tabs [tabIds] are closed, suspended or killed. */
    fun onTabsLeaving(tabIds: Collection<String>)

    /** Called after the store applied an action, so a deferred main-view restore can run. */
    fun onActionApplied()

    /** Whether the split controller is driving Fenix's dynamic toolbar itself (ticket 12). */
    fun isDrivingToolbar(): Boolean = false

    /** Loads [url] in the existing pane tab [tabId] (a same-site target=_blank routed here). */
    fun loadUrlInPane(
        tabId: String,
        url: String,
    ) = Unit

    /** A tab row is dragged over window point ([windowX], [windowY]): show snap targets over content. */
    fun onSidebarTabDrag(
        tabId: String,
        windowX: Float,
        windowY: Float,
    ): Boolean = false

    /** The tab drag was released: drop into the content snap target when one is under the finger. */
    fun onSidebarTabDrop(
        tabId: String,
        windowX: Float,
        windowY: Float,
    ): Boolean = false

    /** The tab drag ended or was cancelled: hide the content snap overlay. */
    fun onSidebarTabDragEnd() = Unit
}

/** The split panes of the browser screen that is shown, if any. */
object SplitPanes {
    @Volatile
    var active: SplitPaneListener? = null

    /** Whether split is driving Fenix's dynamic toolbar, keeping Fenix's single-tab layout hooks out. */
    fun isDrivingToolbar(): Boolean = active?.isDrivingToolbar() == true
}

/**
 * Tells the split panes about tab changes while they happen, before the browser reacts to them, and
 * keeps both pane sessions' priority up (ticket 05's must-fixes): the pane shows a tab that is not
 * selected, and the priority middleware only keeps the selected tab's session high.
 *
 * Selection changes are pre-empted: before [TabListAction.SelectTabAction] reaches the store, the
 * split pins the panes when the selection enters the group and unpins them when it leaves, so the
 * main SessionFeature never briefly renders the wrong tab.
 */
class SplitPaneMiddleware(
    private val isMainThread: () -> Boolean = { Looper.myLooper() == Looper.getMainLooper() },
) : Middleware<BrowserState, BrowserAction> {
    override fun invoke(
        store: Store<BrowserState, BrowserAction>,
        next: (BrowserAction) -> Unit,
        action: BrowserAction,
    ) {
        val pane = SplitPanes.active
        if (action is ContentAction.UpdateWindowRequestAction && pane != null && isMainThread()) {
            if (routeWindowRequestToPane(store, pane, action)) return
        }
        if (pane == null || !isMainThread()) {
            next(action)
            return
        }
        when (action) {
            is TabListAction.SelectTabAction -> preemptSelection(store, pane, action.tabId)
            is TabListAction.RemoveTabAction -> pane.onTabsLeaving(listOf(action.tabId))
            is TabListAction.RemoveTabsAction -> pane.onTabsLeaving(action.tabIds)
            is TabListAction.RemoveAllTabsAction, TabListAction.RemoveAllNormalTabsAction ->
                pane.onTabsLeaving(store.state.tabs.map { it.id })
            is EngineAction.SuspendEngineSessionAction ->
                // CrashMiddleware suspends a crashed tab right after marking it crashed: that keeps
                // the split pane (with its crash cover) instead of treating it as Unload/leaving.
                if (store.state.findTab(action.tabId)?.engineState?.crashed != true) {
                    pane.onTabsLeaving(listOf(action.tabId))
                }
            // A killed engine process is not a closed tab: the pane stays in the split (and reloads
            // or shows its crash cover). Removing/suspending a tab still reaches onTabsLeaving.
            is EngineAction.KillEngineSessionAction -> Unit
            else -> Unit
        }
        val before = store.state.selectedTabId
        next(action)
        pane.onActionApplied()
        val after = store.state.selectedTabId
        if (before != after) boostGroup(store)
        // A pane tab is not selected, so the priority middleware drops it back to default as soon as
        // anything lowers it (form-data checks, timeouts): both panes go straight back up.
        when (action) {
            is ContentAction.UpdateHasFormDataAction -> if (action.tabId in SplitView.tabIds()) boostGroup(store)
            is ContentAction.UpdatePriorityToDefaultAfterTimeoutAction -> if (action.tabId in SplitView.tabIds()) boostGroup(store)
            else -> Unit
        }
    }

    /**
     * Handles a same-site target=_blank request from a displayed split pane by loading the URL
     * in that pane's existing tab instead of letting Fenix open another tab.
     */
    private fun routeWindowRequestToPane(
        store: Store<BrowserState, BrowserAction>,
        pane: SplitPaneListener,
        action: ContentAction.UpdateWindowRequestAction,
    ): Boolean {
        val group = SplitView.group.value ?: return false
        val state = store.state
        val sourceUrl = state.findTab(action.sessionId)?.content?.url
        val route =
            splitNewWindowRoute(
                requestTabId = action.sessionId,
                requestType = action.windowRequest.type,
                requestUrl = action.windowRequest.url,
                sourceUrl = sourceUrl,
                paneIds = group.paneIds,
                splitDisplayed = SplitView.isDisplayed(group, state),
            )
        if (route != SplitNewWindowRoute.InPane) return false
        // The popup's prepared EngineSession is not used when the link stays in the pane; close it.
        runCatching { action.windowRequest.prepare().close() }
        pane.loadUrlInPane(action.sessionId, action.windowRequest.url)
        return true
    }

    private fun preemptSelection(
        store: Store<BrowserState, BrowserAction>,
        pane: SplitPaneListener,
        selectedTabId: String,
    ) {
        val group = SplitView.group.value ?: return
        val wasDisplayed = SplitView.isDisplayed(group, store.state)
        val willBeDisplayed =
            selectedTabId in group.paneIds &&
                group.paneIds.all { paneId -> store.state.tabs.any { it.id == paneId } }
        if (!wasDisplayed && willBeDisplayed) {
            pane.pinPanes(group)
        } else if (wasDisplayed && !willBeDisplayed) {
            pane.unpinPanes()
        }
    }

    private fun boostGroup(store: Store<BrowserState, BrowserAction>) {
        SplitView.tabIds().forEach { tabId ->
            store.state.findTab(tabId)?.engineState?.engineSession?.updateSessionPriority(HIGH)
        }
    }
}
