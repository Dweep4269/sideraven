/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import mozilla.components.browser.state.state.BrowserState

/** A pane's fullscreen suspension: the group stays intact so layout and focus return on exit. */
data class SplitFullscreenSuspension(
    val paneIndex: Int,
    val group: SplitGroup,
    val focusedTabId: String?,
)

/** What the split shows again after fullscreen exits. */
data class SplitFullscreenRestore(
    val group: SplitGroup,
    val focusedTabId: String?,
)

/**
 * The suspended state for [group] when one of its pane tabs is fullscreen, or null when no pane
 * of the group is fullscreen (or there is no group).
 */
fun splitFullscreenSuspension(
    group: SplitGroup?,
    focusedTabId: String?,
    fullScreenTabIds: Set<String>,
): SplitFullscreenSuspension? {
    if (group == null || fullScreenTabIds.isEmpty()) return null
    val index = group.paneIds.indexOfFirst { it in fullScreenTabIds }
    if (index < 0) return null
    return SplitFullscreenSuspension(paneIndex = index, group = group, focusedTabId = focusedTabId)
}

/**
 * Restores the untouched group and focus after fullscreen; if the old focus's tab no longer
 * exists, the first valid pane takes focus instead.
 */
fun SplitFullscreenSuspension.restore(availableTabIds: Set<String>): SplitFullscreenRestore {
    val focus =
        focusedTabId?.takeIf { it in group.paneIds && it in availableTabIds }
            ?: group.paneIds.firstOrNull { it in availableTabIds }
    return SplitFullscreenRestore(group = group, focusedTabId = focus)
}

/** What the controller should do with fullscreen for the currently displayed split. */
sealed interface SplitFullscreenStep {
    /** Enter fullscreen suspension for [index] with the captured [suspension]. */
    data class Enter(
        val index: Int,
        val suspension: SplitFullscreenSuspension,
    ) : SplitFullscreenStep

    /** Exit fullscreen suspension and restore the split chrome/focus. */
    data object Exit : SplitFullscreenStep

    /** Nothing changed: stay as is. */
    data object None : SplitFullscreenStep
}

/**
 * Pure controller decision for fullscreen, safe to re-evaluate after the split shows/hides:
 * fullscreen starting before the split is shown does nothing until [shownGroup] exists, then
 * enters; ending it exits; an unchanged active pane is a no-op.
 */
fun splitFullscreenStep(
    shownGroup: SplitGroup?,
    state: BrowserState,
    fullScreen: Boolean,
    currentIndex: Int?,
): SplitFullscreenStep {
    val suspension =
        if (fullScreen && shownGroup != null) {
            val fullScreenTabIds = state.tabs.filter { it.content.fullScreen }.map { it.id }.toSet()
            splitFullscreenSuspension(shownGroup, state.selectedTabId, fullScreenTabIds)
        } else {
            null
        }
    val index = suspension?.paneIndex
    return when {
        index != null && index != currentIndex -> SplitFullscreenStep.Enter(index, suspension)
        index == null && currentIndex != null -> SplitFullscreenStep.Exit
        else -> SplitFullscreenStep.None
    }
}
