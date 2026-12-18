/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import mozilla.components.browser.state.action.EngineAction
import mozilla.components.browser.state.selector.findTab
import mozilla.components.browser.state.store.BrowserStore
import mozilla.components.concept.engine.EngineSession

/**
 * The page shown in one split pane view (Stage A): per-pane binding for N panes. A page can only be
 * shown by one view at a time, so no two views ever hold one session. [release] detaches the
 * view's current EngineSession only; destroying/removing an engine view belongs to its owner.
 */
interface PaneView {
    fun release()
    fun render(session: EngineSession)
}

/** Runs a bind retry after [delayMs]; returns the way to cancel the pending retry. */
fun interface RetryScheduler {
    fun post(
        delayMs: Long,
        retry: () -> Unit,
    ): () -> Unit
}

/**
 * Binds split pane views to their tabs, following Dejavu's protocol (ticket 05): a tab without an
 * engine session asks for one first; a tab whose session another view still holds is waited for
 * (quick retries, then slow ones); only then does the view let go of its page and show the new one.
 * Each pane is bound independently, so N panes each keep their own tab and view.
 */
class SplitPaneBinder(
    private val store: BrowserStore,
    private val paneViews: List<PaneView>,
    private val scheduler: RetryScheduler,
    private val onCreateSession: (String) -> Unit = { tabId ->
        store.dispatch(EngineAction.CreateEngineSessionAction(tabId))
    },
    private val onShown: (Int) -> Unit = {},
) {
    init {
        require(paneViews.isNotEmpty()) { "a split binder needs at least one pane view" }
    }

    private val shownTabIds = arrayOfNulls<String>(paneViews.size)
    private val shownSessions = arrayOfNulls<EngineSession>(paneViews.size)
    private val pendingTargets = arrayOfNulls<String>(paneViews.size)
    private val attempts = IntArray(paneViews.size)
    private val cancelRetries = arrayOfNulls<() -> Unit>(paneViews.size)

    /** The tab [index] currently shows, or null while it shows nothing. */
    fun shownTabId(index: Int): String? = shownTabIds[index]

    /** The session [index] currently holds, or null. */
    fun shownSession(index: Int): EngineSession? = shownSessions[index]

    fun bind(
        index: Int,
        tabId: String,
    ) {
        cancelRetries[index]?.invoke()
        cancelRetries[index] = null
        val session = store.state.findTab(tabId)?.engineState?.engineSession
        if (shownTabIds[index] == tabId && shownSessions[index] === session) return
        if (tabId != pendingTargets[index]) {
            pendingTargets[index] = tabId
            attempts[index] = 0
        }
        if (session == null) {
            releaseSlot(index)
            onCreateSession(tabId)
            return
        }
        val holder = holderOf(session, except = index)
        if (holder != null) {
            // Another view still shows this session; try again once it has let go of it.
            // After the quick tries, a slow one keeps the pane from staying empty when the other
            // view takes long.
            val wait = if (attempts[index]++ < MAX_QUICK_RETRIES) QUICK_RETRY_MS else SLOW_RETRY_MS
            cancelRetries[index] = scheduler.post(wait) { bind(index, tabId) }
            return
        }
        releaseSlot(index)
        paneViews[index].render(session)
        shownTabIds[index] = tabId
        shownSessions[index] = session
        attempts[index] = 0
        onShown(index)
    }

    /** Invalidates one pane's tracked view without leaving its session behind. */
    fun invalidate(index: Int) {
        cancelRetries[index]?.invoke()
        cancelRetries[index] = null
        pendingTargets[index] = null
        attempts[index] = 0
        releaseSlot(index)
    }

    /** Releases one pane view and stops its pending retry. */
    fun release(index: Int) {
        cancelRetries[index]?.invoke()
        cancelRetries[index] = null
        pendingTargets[index] = null
        attempts[index] = 0
        releaseSlot(index)
    }

    /** Releases every pane view and stops all pending retries. */
    fun release() {
        for (index in paneViews.indices) release(index)
    }

    private fun holderOf(
        session: EngineSession,
        except: Int,
    ): Int? {
        for (index in paneViews.indices) {
            if (index != except && shownSessions[index] === session) return index
        }
        return null
    }

    private fun releaseSlot(index: Int) {
        if (shownTabIds[index] != null) paneViews[index].release()
        shownTabIds[index] = null
        shownSessions[index] = null
    }

    companion object {
        const val QUICK_RETRY_MS = 50L
        const val SLOW_RETRY_MS = 1_000L
        private const val MAX_QUICK_RETRIES = 20
    }
}
