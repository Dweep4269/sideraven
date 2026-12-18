/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import mozilla.components.browser.state.state.BrowserState

/** The pane tabs of [group] whose content process is crashed in [state]. */
fun splitCrashedTabIds(
    group: SplitGroup?,
    state: BrowserState,
): Set<String> {
    if (group == null) return emptySet()
    val crashed = state.tabs.filter { it.engineState.crashed }.map { it.id }.toSet()
    return group.paneIds.filterTo(mutableSetOf()) { it in crashed }
}

/**
 * Which panes of a split show the per-pane crash cover: only a crashed pane tab is covered, and
 * the group's pane list keeps the cover attached to its pane through reload, close and removal.
 */
data class SplitCrashCovers(
    val paneIds: List<String> = emptyList(),
    val crashedTabIds: Set<String> = emptySet(),
) {
    /** The pane tab IDs currently covered by a crash cover. */
    val coveredTabIds: Set<String>
        get() = paneIds.filterTo(mutableSetOf()) { it in crashedTabIds }

    /** Whether pane [index]'s tab is crashed and covered. */
    fun paneIsCovered(index: Int): Boolean = paneIds.getOrNull(index)?.let { it in crashedTabIds } == true

    /** A pane crashed: cover that pane only. */
    fun crashed(tabId: String): SplitCrashCovers =
        if (tabId in paneIds) copy(crashedTabIds = crashedTabIds + tabId) else this

    /** A pane reloaded/restored: remove its cover. */
    fun restored(tabId: String): SplitCrashCovers = copy(crashedTabIds = crashedTabIds - tabId)

    /** A pane was removed from the group: drop its pane and cover. */
    fun removed(tabId: String): SplitCrashCovers =
        copy(paneIds = paneIds - tabId, crashedTabIds = crashedTabIds - tabId)

    companion object {
        /** The cover state for [group] from the tab crash flags in [state]. */
        fun forState(
            group: SplitGroup?,
            state: BrowserState,
        ): SplitCrashCovers =
            SplitCrashCovers(
                paneIds = group?.paneIds.orEmpty(),
                crashedTabIds = splitCrashedTabIds(group, state),
            )
    }
}

/**
 * Whether Fenix's global crash banner stays hidden because the displayed split owns the crash UI
 * with its per-pane covers. Re-evaluated when the group/selection changes so the banner returns
 * once the split hides or dissolves (ticket 27).
 */
fun splitCrashBannerHidden(
    splitActive: Boolean,
    group: SplitGroup?,
    state: BrowserState,
): Boolean = splitActive && SplitView.isDisplayed(group, state)
