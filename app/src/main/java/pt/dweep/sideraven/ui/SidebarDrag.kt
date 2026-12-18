/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import org.mozilla.fenix.tabstray.browser.compose.ListReorderState

/** One visible Tab List row while classifying a tab drop. */
data class SidebarDropRow(
    val tabId: String,
    val inactive: Boolean,
    val offset: Float,
    val size: Float,
)

/** What a released Tab Drag should do (ticket 15's drop classification). */
sealed interface SidebarTabDrop {
    /** An inactive tab dropped on an active row starts a split with that active row first. */
    data class Split(val inactiveTabId: String, val activeTabId: String) : SidebarTabDrop

    /** An active tab dropped on another active row stays a reorder. */
    data class Reorder(val draggedTabId: String, val targetTabId: String, val movedDown: Boolean) : SidebarTabDrop

    /** An inactive tab dropped out into the active area becomes active again, as before. */
    data class Reactivate(val tabId: String) : SidebarTabDrop

    data object None : SidebarTabDrop
}

/**
 * Classifies a Tab Drag release. Dragging an inactive tab onto an active tab row starts a split
 * (the active row first, the inactive tab second); dropping it elsewhere in the active area keeps
 * reactivating it. Dragging an active tab stays a reorder; an active tab dropped on the inactive
 * section does nothing here.
 */
fun classifySidebarTabDrop(
    draggedTabId: String,
    draggedInactive: Boolean,
    droppedY: Float,
    rows: List<SidebarDropRow>,
    inactiveHeaderY: Float?,
    inactiveEndY: Float?,
    bottomUp: Boolean,
): SidebarTabDrop {
    val hit = rows.firstOrNull { droppedY >= it.offset && droppedY <= it.offset + it.size }
    if (draggedInactive) {
        if (hit != null && !hit.inactive) {
            return SidebarTabDrop.Split(inactiveTabId = draggedTabId, activeTabId = hit.tabId)
        }
        if (!bottomUp && inactiveHeaderY != null && droppedY < inactiveHeaderY) {
            return SidebarTabDrop.Reactivate(draggedTabId)
        }
        if (bottomUp && inactiveEndY != null && droppedY > inactiveEndY) {
            return SidebarTabDrop.Reactivate(draggedTabId)
        }
        return SidebarTabDrop.None
    }
    if (hit != null && !hit.inactive && hit.tabId != draggedTabId) {
        val fromIndex = rows.indexOfFirst { !it.inactive && it.tabId == draggedTabId }
        val toIndex = rows.indexOfFirst { it === hit }
        val draggedRow = rows.firstOrNull { !it.inactive && it.tabId == draggedTabId }
        val movedDown = if (fromIndex >= 0 && toIndex >= 0) toIndex > fromIndex else hit.offset > (draggedRow?.offset ?: hit.offset)
        return SidebarTabDrop.Reorder(draggedTabId = draggedTabId, targetTabId = hit.tabId, movedDown = movedDown)
    }
    return SidebarTabDrop.None
}

/** Where a Tab Drag would drop if released now. */
enum class DropTarget {
    None,

    /** Over the Essentials Section, and pinning is allowed: accent outline. */
    PinAccepted,

    /** Over the Essentials Section, but pinning is blocked (cap / private): disabled outline. */
    PinRejected,
}

/**
 * Long-press then drag in the Tab List, like Fenix's `detectListPressAndDrag`, but also reporting
 * the pointer's vertical position (in list coordinates) so drops can land outside the list:
 * above it (the Essentials Section) or above the Inactive Tabs Section header.
 *
 * @param canStartLongPress Whether a press at this list position may start a long-press menu or
 * Tab Drag; false near the scrub pill keeps those gestures off its trigger area.
 * @param onDragMove Called with the pointer's position (list coordinates) while dragging.
 * @param onDragFinished Called on release with the dragged item's key and the final position
 * (key is null when the drag was cancelled).
 */
fun Modifier.sidebarListPressAndDrag(
    listState: LazyListState,
    reorderState: ListReorderState,
    canStartLongPress: (Offset) -> Boolean = { true },
    onDragMove: (position: Offset) -> Unit,
    onDragFinished: (key: String?, position: Offset) -> Unit,
): Modifier =
    composed {
        // The gesture outlives recompositions; it must call the latest callbacks, which see the
        // latest tabs.
        val currentCanStartLongPress by rememberUpdatedState(canStartLongPress)
        val currentOnDragMove by rememberUpdatedState(onDragMove)
        val currentOnDragFinished by rememberUpdatedState(onDragFinished)
        this then
            dragGesture(
                listState = listState,
                reorderState = reorderState,
                canStartLongPress = { currentCanStartLongPress(it) },
                onDragMove = { currentOnDragMove(it) },
                onDragFinished = { key, position -> currentOnDragFinished(key, position) },
            )
    }

private fun dragGesture(
    listState: LazyListState,
    reorderState: ListReorderState,
    canStartLongPress: (Offset) -> Boolean,
    onDragMove: (Offset) -> Unit,
    onDragFinished: (key: String?, position: Offset) -> Unit,
): Modifier =
    Modifier.pointerInput(listState) {
        var position = Offset.Zero
        var key: String? = null
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (!canStartLongPress(down.position)) {
                // Reserved around the scrub pill: let the gesture finish without letting the
                // Tab List open a row menu or start a Tab Drag. Taps and swipes stay unconsumed.
                var event = awaitPointerEvent()
                while (event.changes.any { it.pressed }) {
                    event = awaitPointerEvent()
                }
                return@awaitEachGesture
            }
            val dragStart = awaitLongPressOrCancellation(down.id)
            if (dragStart != null) {
                position = dragStart.position
                reorderState.onTouchSlopPassed(position.y, true)
                key = reorderState.draggingItemKey as? String
                onDragMove(position)
                val completed =
                    drag(dragStart.id) { change ->
                        val amount = change.positionChange()
                        if (amount != Offset.Zero) {
                            change.consume()
                            // Absolute list-local position: the panel may slide away while the
                            // drag runs, so accumulated deltas could drift across frames.
                            position = change.position
                            reorderState.onDrag(amount.y)
                            onDragMove(position)
                        }
                    }
                if (completed) {
                    val dropped = key
                    reorderState.onDragInterrupted()
                    key = null
                    onDragFinished(dropped, position)
                } else {
                    reorderState.onDragInterrupted()
                    key = null
                    onDragFinished(null, position)
                }
            }
        }
    }
