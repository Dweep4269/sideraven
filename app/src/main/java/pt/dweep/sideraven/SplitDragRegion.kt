/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

/** The horizontal region a Sidebar tab drag is over. */
enum class SidebarTabDragRegion {
    /** Over the visible Sidebar panel: row dwells may resolve, content targets may not. */
    Panel,

    /** Outside the panel over browser content: content snap targets may resolve, row dwells may not. */
    Content,

    /** Over an Auto-Hide or revealed Collapsed overlay outside the panel: neither target resolves. */
    Blocked,
}

/**
 * Which drag target region [x] (in root/window pixels) falls in for a panel spanning [panelLeft,
 * panelRight). Once a phone tab drag has been latched into content targeting (ticket 52), the old
 * panel bounds no longer capture it and content targets resolve across the full content area.
 */
fun sidebarTabDragRegion(
    x: Float,
    panelLeft: Float,
    panelRight: Float,
    overlayCoversContent: Boolean,
    contentLatched: Boolean = false,
): SidebarTabDragRegion =
    when {
        contentLatched -> SidebarTabDragRegion.Content
        panelRight > panelLeft && x >= panelLeft && x < panelRight -> SidebarTabDragRegion.Panel
        overlayCoversContent -> SidebarTabDragRegion.Blocked
        else -> SidebarTabDragRegion.Content
    }

/** Whether an open Auto-Hide/Collapsed reveal overlay covers the browser content behind it. */
fun sidebarTabDragOverlayCoversContent(
    mode: SidebarMode,
    isVisible: Boolean,
    isRevealed: Boolean,
): Boolean = isVisible && isRevealed && (mode == SidebarMode.AutoHide || mode == SidebarMode.Collapsed)

/**
 * Whether a tab dragged at [x] has left the visible Sidebar panel while a reveal overlay covers
 * content: the overlay tucks away and the drag resolves Content instead of Blocked (ticket 45).
 */
fun sidebarTabDragTucksOverlay(
    x: Float,
    panelLeft: Float,
    panelRight: Float,
    overlayCoversContent: Boolean,
    alreadyTucked: Boolean = false,
): Boolean =
    alreadyTucked ||
        (
            overlayCoversContent &&
                sidebarTabDragRegion(x, panelLeft, panelRight, overlayCoversContent = false) == SidebarTabDragRegion.Content
        )

/**
 * The visible Sidebar panel's window-space horizontal bounds, published by the Sidebar Compose
 * host so the split controller can reject content targets behind a docked panel or reveal overlay.
 */
object SidebarTabDragGate {
    @Volatile private var hasPanel: Boolean = false
    @Volatile private var panelLeft: Float = 0f
    @Volatile private var panelRight: Float = 0f
    @Volatile private var overlayCoversContent: Boolean = false
    @Volatile private var contentLatched: Boolean = false

    fun updatePanel(
        left: Float,
        right: Float,
        overlay: Boolean,
    ) {
        panelLeft = left
        panelRight = right
        hasPanel = right > left
        overlayCoversContent = overlay
    }

    fun updateOverlay(overlay: Boolean) {
        overlayCoversContent = overlay
    }

    /** Latches a phone drag into content targeting after it tucked the reveal overlay (ticket 52). */
    fun updateContentLatched(latched: Boolean) {
        contentLatched = latched
    }

    fun clear() {
        hasPanel = false
        panelLeft = 0f
        panelRight = 0f
        overlayCoversContent = false
        contentLatched = false
    }

    fun regionAtWindowX(windowX: Float): SidebarTabDragRegion =
        if (contentLatched) {
            SidebarTabDragRegion.Content
        } else if (hasPanel) {
            sidebarTabDragRegion(windowX, panelLeft, panelRight, overlayCoversContent)
        } else if (overlayCoversContent) {
            SidebarTabDragRegion.Blocked
        } else {
            SidebarTabDragRegion.Content
        }
}
