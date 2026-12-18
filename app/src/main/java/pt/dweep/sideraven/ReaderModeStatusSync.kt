/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import mozilla.components.browser.state.selector.selectedTab
import mozilla.components.browser.state.state.ReaderState
import mozilla.components.browser.state.store.BrowserStore
import org.mozilla.fenix.browser.ReaderModeStatus
import org.mozilla.fenix.browser.store.BrowserScreenAction.ReaderModeStatusUpdated
import org.mozilla.fenix.browser.store.BrowserScreenStore

/** The toolbar's reader-mode status for one tab's [readerState]. */
fun readerModeStatusOf(readerState: ReaderState): ReaderModeStatus =
    ReaderModeStatus(
        isAvailable = readerState.readerable,
        isActive = readerState.active,
    )

/**
 * Keeps the browser toolbar's reader-mode option on the focused pane (ticket 13). Fenix's
 * ReaderViewFeature only reports when the selected tab's reader state itself changes, so
 * switching focus between split panes keeps the previous pane's availability. This observes the
 * browser store's selected tab and dispatches [ReaderModeStatusUpdated] when the (available,
 * active) pair actually changed, skipping work the existing feature callback already dispatched.
 */
class ReaderModeStatusSync(
    private val browserStore: BrowserStore,
    private val screenStore: BrowserScreenStore,
) {
    /** Observes the selected tab and its reader state while [owner] is started. */
    fun observe(owner: LifecycleOwner) {
        owner.lifecycleScope.launch {
            owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                browserStore.stateFlow
                    .map { state -> state.selectedTab?.readerState }
                    .distinctUntilChanged()
                    .collect { readerState -> sync(readerState) }
            }
        }
    }

    /** Dispatches [readerState]'s status if it differs from the screen store's current one; returns whether it dispatched. */
    fun sync(readerState: ReaderState?): Boolean {
        val status = readerState?.let(::readerModeStatusOf) ?: ReaderModeStatus.UNKNOWN
        // Compare against the store itself, not a local cache: Fenix's ReaderViewFeature callback
        // dispatches ReaderModeStatusUpdated directly and must not be outweighed by stale sync state.
        if (status == screenStore.state.readerModeStatus) return false
        screenStore.dispatch(ReaderModeStatusUpdated(status))
        return true
    }
}
