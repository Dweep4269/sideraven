/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

/**
 * Owns one divider drag's pre-gesture origin snapshot and live dissolve edge. Starting a drag
 * unconditionally captures the current group (clearing any previous edge); cancelling or
 * detaching clears both so a later edge drag can never reuse a stale snapshot. Releasing at an
 * edge detaches the edge pane from the split, keeping its tab open: with three panes the split
 * controller removes it against the origin snapshot; with two panes the split dissolves and the
 * surviving pane is shown.
 */
internal class SplitDividerDragController(
    private val detachPane: (index: Int, splitBefore: SplitGroup?) -> Unit,
    private val dissolve: () -> Unit,
) {
    private var edge: SplitDividerEdge? = null
    private var origin: SplitGroup? = null

    fun onDragStart(group: SplitGroup?) {
        edge = null
        origin = group
    }

    fun onDrag(ratio: Float) {
        edge = splitDividerDissolveEdge(ratio)
    }

    /** The handle reports the edge computed from the release position, including fast flings. */
    fun onReleaseEdge(releaseEdge: SplitDividerEdge?) {
        edge = releaseEdge
    }

    /** Clears the gesture state; returns the origin snapshot so the caller may restore it. */
    fun onDragCancel(): SplitGroup? {
        val cancelledOrigin = origin
        clear()
        return cancelledOrigin
    }

    /**
     * Handles a divider release. A [SplitDividerRelease.Settle] returns false after clearing the
     * gesture so the caller applies the ratio; a Dissolve returns true after detaching the edge
     * pane (with the origin snapshot) or dissolving the split.
     */
    fun onRelease(
        group: SplitGroup?,
        branch: SplitBranchGeometry?,
        release: SplitDividerRelease,
        releaseEdge: SplitDividerEdge? = null,
    ): Boolean {
        if (release is SplitDividerRelease.Settle) {
            clear()
            return false
        }
        val originSnapshot = origin
        val effectiveEdge = releaseEdge ?: edge
        clear()
        if (group == null) return true
        val paneId = splitEdgeDragPaneToDetach(group, branch, effectiveEdge)
        val index = paneId?.let { group.paneIds.indexOf(it) } ?: -1
        if (index >= 0) {
            detachPane(index, originSnapshot)
            return true
        }
        dissolve()
        return true
    }

    private fun clear() {
        edge = null
        origin = null
    }
}
