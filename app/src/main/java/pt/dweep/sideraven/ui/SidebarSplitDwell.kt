/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui

import pt.dweep.sideraven.splitMaxPanes

/** How long a dragged tab row has to dwell over a target before the split/tap haptic fires. */
const val SIDEBAR_SPLIT_DWELL_MS = 400L

/** What dwelling a dragged tab over the Sidebar would do. */
sealed interface SidebarDwellTarget {
    /**
     * Start a two-pane split with [firstTabId] on the left and the other pane on the right;
     * [secondTabId] overrides the dragged tab when the focused dragged tab is first and the
     * active target row is second.
     */
    data class RowSplit(val firstTabId: String, val secondTabId: String? = null) : SidebarDwellTarget

    /** Add the dragged tab as the third pane of the existing two-pane split group. */
    data class AddPane(val groupPaneIds: List<String>) : SidebarDwellTarget
}

/**
 * Classifies what holding the dragged tab at [draggedY] (in list coordinates) over a Sidebar row
 * would do: holding over the linked rows of the existing two-pane tablet split group adds the tab
 * as its third pane; otherwise holding over another active tab row starts a two-pane split with
 * the focused tab first. Inactive rows are never targets.
 *
 * [activeTargetOverride] is the active row the live reorder has just swapped with while the
 * dragged row is active (the dragged slot follows the finger then); it is used only while the
 * finger is still inside the active row band.
 */
fun sidebarSplitDwellTarget(
    draggedTabId: String,
    draggedY: Float,
    rows: List<SidebarDropRow>,
    splitPaneIds: List<String>,
    selectedTabId: String?,
    phone: Boolean = false,
    activeTargetOverride: String? = null,
): SidebarDwellTarget? {
    if (draggedTabId.isBlank()) return null
    val activeRows = rows.filter { !it.inactive }
    if (activeRows.isEmpty()) return null
    val phoneMax = splitMaxPanes(phone)
    if (splitPaneIds.size in 2 until phoneMax && draggedTabId !in splitPaneIds) {
        val groupRows = activeRows.filter { it.tabId in splitPaneIds }
        if (groupRows.size == splitPaneIds.size) {
            val top = groupRows.minOf { it.offset }
            val bottom = groupRows.maxOf { it.offset + it.size }
            if (draggedY in top..bottom) return SidebarDwellTarget.AddPane(splitPaneIds)
        }
    }
    if (splitPaneIds.size > phoneMax) return null
    val overrideHit =
        activeTargetOverride?.let { id ->
            activeRows
                .firstOrNull { row -> row.tabId == id && draggedY >= row.offset && draggedY < row.offset + row.size }
                ?.tabId
                ?.takeIf { it != draggedTabId }
        }
    val hit =
        overrideHit
            ?: activeRows.firstOrNull { row ->
                row.tabId != draggedTabId && draggedY >= row.offset && draggedY < row.offset + row.size
            }?.tabId
            ?: return null
    if (hit == draggedTabId) return null
    if (hit in splitPaneIds) return null
    return if (selectedTabId == draggedTabId) {
        SidebarDwellTarget.RowSplit(firstTabId = draggedTabId, secondTabId = hit)
    } else {
        SidebarDwellTarget.RowSplit(firstTabId = hit)
    }
}
