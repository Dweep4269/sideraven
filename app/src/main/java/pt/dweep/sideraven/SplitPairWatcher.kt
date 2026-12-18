/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import mozilla.components.browser.state.store.BrowserStore

/**
 * Watches the split group (Stage A): tells the controller when the split is displayed or hidden,
 * and ends a group whose pane tab is genuinely missing after session restore completes.
 *
 * Selection outside the group only hides the split; the group waits. Tabs absent before restore
 * completes are not missing yet, so the group is kept until restore has produced them.
 *
 * @param onShown The split is displayed: the group and the current store state changed.
 * @param onHidden The split stopped being displayed (selection left the group, the group was
 *   dissolved, or its tabs are not available yet).
 * @param onEnded The group has a pane tab missing after restore; the caller dissolves it.
 */
class SplitPairWatcher(
    private val store: BrowserStore,
    private val onShown: (SplitGroup) -> Unit,
    private val onHidden: () -> Unit,
    private val onEnded: () -> Unit,
) {
    fun watch(scope: CoroutineScope) =
        scope.launch {
            var shown = false
            combine(store.stateFlow, SplitView.group) { _, group -> group }
                .collect { group ->
                    // Read the store's latest state here rather than the state the combine
                    // collected: a group restored synchronously from an undo tab restore can
                    // arrive before the combine's state collector sees the restored tab, and
                    // pairing the new group with the older state would wrongly end it.
                    val state = store.state
                    val panesExist =
                        group != null && group.paneIds.all { paneId -> state.tabs.any { it.id == paneId } }
                    if (group != null && !panesExist && state.restoreComplete) {
                        if (shown) {
                            shown = false
                            onHidden()
                        }
                        onEnded()
                        return@collect
                    }
                    if (SplitView.isDisplayed(group, state)) {
                        shown = true
                        onShown(group!!)
                    } else if (shown) {
                        shown = false
                        onHidden()
                    }
                }
        }
}
