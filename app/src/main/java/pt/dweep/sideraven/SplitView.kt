/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import mozilla.components.browser.state.state.BrowserState
import mozilla.components.browser.state.store.BrowserStore

/**
 * Split View's group state (Stage A, pane list in Stage E): one persistent tab group, its pane
 * tabs ordered (first = left/top pane), orientation and per-boundary ratios. Selecting a tab
 * outside the group hides the split but keeps the group waiting; selecting a group tab brings it
 * back. Only an explicit close, suspend, divider-to-edge or Close split dissolves the group; a
 * three-pane group losing one pane keeps the two-pane split.
 */
object SplitView {
    private val state = MutableStateFlow<SplitGroup?>(null)

    /** The group, or null when there is no split. */
    val group: StateFlow<SplitGroup?> = state.asStateFlow()

    private var store: SplitGroupStore? = null

    /** Attaches the persisted store, loading its saved group once. */
    fun attach(store: SplitGroupStore) {
        if (this.store === store) return
        this.store = store
        state.value = store.group.value
    }

    /**
     * Starts a split with [firstTabId] on the left/top and [secondTabId] on the right/bottom, in
     * [orientation]. [firstTabId] is the currently selected tab. Same-tab splits are ignored. On
     * a phone, [splitStartGroup] puts the narrow secondary pane left and the main tab right for
     * horizontal splits, or the main tab top and the secondary pane below for vertical splits.
     */
    fun start(
        firstTabId: String,
        secondTabId: String,
        phone: Boolean = false,
        orientation: SplitOrientation = SplitOrientation.Horizontal,
    ) {
        update(splitStartGroup(firstTabId, secondTabId, phone, orientation) ?: return)
    }

    /** Replaces the current group without changing its selection (phone normalisation/restore). */
    internal fun replaceGroup(group: SplitGroup) = update(group)

    /**
     * Restores the [group] snapshot of a closed split after its pane tabs are back in [store].
     * Tab-close undo restores tabs asynchronously (UndoMiddleware), so the snapshot must wait for
     * them before becoming the group; restoring it while a pane tab is still missing makes the
     * watcher dissolve it as an ended group and never display the split.
     */
    suspend fun restoreGroupWhenReady(
        group: SplitGroup,
        store: BrowserStore,
        timeoutMs: Long = TAB_CLOSE_UNDO_TIMEOUT_MS,
    ) {
        val panesPresent = { state: BrowserState -> group.paneIds.all { paneId -> state.tabs.any { it.id == paneId } } }
        if (panesPresent(store.state)) {
            replaceGroup(group)
            return
        }
        val restored =
            withTimeoutOrNull(timeoutMs) {
                store.stateFlow.first(panesPresent)
                true
            } == true
        if (restored) replaceGroup(group)
    }

    /** Explicitly dissolves the group and saves that there is none. */
    fun dissolve() = update(null)

    /** Explicitly dissolves the group; kept for the prototype's callers. */
    fun stop() = dissolve()

    /**
     * Adds [tabId] as the next pane, up to [SPLIT_MAX_PANES] panes. The new pane gets an equal
     * share of the split (the same default equal splits as a fresh group). Returns whether the
     * group changed.
     */
    fun addPane(
        tabId: String,
        phone: Boolean = false,
    ): Boolean {
        val current = state.value ?: return false
        if (current.paneIds.size >= splitMaxPanes(phone)) return false
        if (tabId in current.paneIds) return false
        val tree = addSplitPane(current, tabId) ?: return false
        update(SplitGroup(tree))
        return true
    }

    /**
     * Removes [tabId] from the group: a three-pane split keeps its remaining two panes with
     * normalised ratios; a two-pane split dissolves. [from] supplies the pre-gesture group whose
     * tree and weights the survivors keep (a live edge drag mutates the current tree first);
     * otherwise the current group is used. Returns whether [tabId] was a pane.
     */
    fun removePane(
        tabId: String,
        from: SplitGroup? = null,
    ): Boolean {
        if (state.value == null) return false
        val source = from ?: state.value ?: return false
        val index = source.paneIds.indexOf(tabId)
        if (index < 0) return false
        if (source.paneIds.size <= 2) {
            dissolve()
            return true
        }
        val remaining = source.tree.withoutPane(tabId) ?: return false
        update(SplitGroup(remaining))
        return true
    }

    /** Changes the first divider ratio; [persist] false updates the live state while a drag is moving. */
    fun setRatio(
        ratio: Float,
        persist: Boolean = true,
    ) = setBoundaryRatio(0, ratio, persist)

    /** Changes boundary [index]'s cumulative ratio; other boundaries stay fixed. */
    fun setBoundaryRatio(
        index: Int,
        ratio: Float,
        persist: Boolean = true,
    ) {
        val current = state.value ?: return
        if (index !in current.ratios.indices) return
        setRatios(current.ratios.toMutableList().also { it[index] = ratio }, persist)
    }

    /** Replaces the group's per-boundary ratios for a flat linear layout (legacy callers). */
    fun setRatios(
        ratios: List<Float>,
        persist: Boolean = true,
    ) {
        val current = state.value ?: return
        if (!current.tree.isFlatLinear()) return
        if (ratios.size != current.paneIds.size - 1) return
        if (ratios.any { !it.isFinite() || it <= 0f || it >= 1f }) return
        if (ratios.zipWithNext().any { (left, right) -> left >= right }) return
        val updated = SplitGroup(linearSplitTree(current.paneIds, current.orientation, ratios))
        if (updated == current) {
            if (persist) store?.group?.set(current)
            return
        }
        state.value = updated
        if (persist) store?.group?.set(updated)
    }

    /**
     * Updates the weight of the internal branch at [path] (the recursive tree's divider drag),
     * persisting unless this is a live drag update.
     */
    fun setBranchWeight(
        path: List<Int>,
        weight: Float,
        persist: Boolean = true,
    ) {
        val current = state.value ?: return
        if (!weight.isFinite() || weight <= 0f || weight >= 1f) return
        if (current.tree.branchAt(path) == null) return
        val updated = SplitGroup(current.tree.replaceWeight(path, weight))
        if (updated == current) {
            if (persist) store?.group?.set(current)
            return
        }
        state.value = updated
        if (persist) store?.group?.set(updated)
    }

    /** Changes the split orientation (row or column), keeping pane order and shares. */
    fun setOrientation(orientation: SplitOrientation) {
        val current = state.value ?: return
        if (current.orientation == orientation && current.tree.isFlatLinear()) return
        val updated =
            if (current.tree.isFlatLinear()) {
                SplitGroup(linearSplitTree(current.paneIds, orientation, current.ratios))
            } else {
                SplitGroup(linearSplitTreeFromFractions(current.paneIds, orientation, current.tree.areaFractions()))
            }
        update(updated)
    }

    /** Swaps the group's pane sides (reverses pane order), keeping focus and ratio, and saves it. */
    fun swapPanes() {
        val current = state.value ?: return
        update(current.copy(paneIds = current.paneIds.reversed()))
    }

    /**
     * Applies a snap-rearrange [zone] to [draggedPaneId], persisting the new group. Returns false
     * when the mapping is invalid or leaves the group unchanged.
     */
    fun applySnapTarget(
        zone: SplitSnapZone?,
        draggedPaneId: String,
        phone: Boolean = false,
    ): Boolean {
        val current = state.value ?: return false
        val updated = snapTarget(zone, draggedPaneId, current, phone) ?: return false
        if (updated == current) return false
        update(updated)
        return true
    }

    /** Applies the live tree of a divider drag (used to render immediate feedback). */
    internal fun setTree(
        tree: SplitNode,
        persist: Boolean,
    ) {
        val current = state.value ?: return
        val updated = SplitGroup(tree)
        if (updated == current) {
            if (persist) store?.group?.set(current)
            return
        }
        state.value = updated
        if (persist) store?.group?.set(updated)
    }

    /**
     * Swaps the panes [firstTabId] and [secondTabId] in place (the 3-pane Move target chooser),
     * keeping orientation and ratios, and persists it. Invalid or identical swaps are ignored.
     */
    fun swapPaneWith(
        firstTabId: String,
        secondTabId: String,
    ): Boolean {
        val current = state.value ?: return false
        val updated = swapSplitPanes(current, firstTabId, secondTabId) ?: return false
        if (updated == current) return false
        update(updated)
        return true
    }

    /**
     * Which remaining pane should take focus when [removedTabId] leaves [paneIds]: the next
     * remaining pane, or the previous one when the last pane was removed.
     */
    fun paneToFocusAfterRemoving(
        paneIds: List<String>,
        removedTabId: String,
    ): String? {
        val index = paneIds.indexOf(removedTabId)
        if (index < 0) return null
        val remaining = paneIds.filterNot { it == removedTabId }
        return remaining.getOrNull(index) ?: remaining.getOrNull(index - 1)
    }

    /** The pane tabs of the group, even while the split is hidden and waiting. */
    fun tabIds(): Set<String> = state.value?.paneIds?.toSet().orEmpty()

    /** True iff a group exists, all its pane tabs exist in [state], and the selected tab is one of them. */
    fun displayed(state: BrowserState): Boolean = isDisplayed(this.state.value, state)

    /** The displayed rule for an explicit [group] and browser [state]. */
    fun isDisplayed(
        group: SplitGroup?,
        state: BrowserState,
    ): Boolean {
        if (group == null) return false
        if (state.selectedTabId == null || state.selectedTabId !in group.paneIds) return false
        return group.paneIds.all { paneId -> state.tabs.any { it.id == paneId } }
    }

    /** The index of the focused pane in the group's ordered pane tabs, or null; selection never reorders them. */
    fun focusedPane(selectedTabId: String?): Int? = focusedPaneIndex(state.value?.paneIds.orEmpty(), selectedTabId)

    /**
     * Whether reordering [tabId] onto [targetTabId] in the Tab List dissolves [group]: any reorder
     * of a two-pane group's tab leaves the group (dragging it out or swapping the two rows onto
     * each other). A three-pane group instead removes just the dragged pane via
     * [reorderRemovesPane]; moving a tab outside the group never changes it.
     */
    fun reorderDissolves(
        group: SplitGroup?,
        tabId: String,
        targetTabId: String,
    ): Boolean = group != null && group.paneIds.size == 2 && tabId != targetTabId && tabId in group.paneIds

    /**
     * Whether reordering [tabId] onto [targetTabId] in the Tab List removes just that pane from a
     * three-pane [group] (dragging its row out of the group, or onto another group row, keeps the
     * other two panes split). Two-pane drags use [reorderDissolves] instead.
     */
    fun reorderRemovesPane(
        group: SplitGroup?,
        tabId: String,
        targetTabId: String,
    ): Boolean = group != null && group.paneIds.size == 3 && tabId != targetTabId && tabId in group.paneIds

    private fun update(group: SplitGroup?) {
        if (state.value == group) return
        state.value = group
        // Re-read the state after assigning: a synchronous collector (Main.immediate) may have
        // replaced the group (for example, the watcher ending a group whose pane tab is absent).
        store?.group?.set(state.value)
    }
}

/**
 * The selected tab after a restored split dissolves because a pane tab is missing: keep the
 * current selection when it still exists, otherwise fall back to the first available tab.
 */
fun splitSelectionAfterRestore(
    selectedTabId: String?,
    availableTabIds: List<String>,
): String? = selectedTabId?.takeIf { it in availableTabIds } ?: availableTabIds.firstOrNull()

/**
 * Starts a split from the Sidebar: [firstTabId] is the first pane and gains focus if it wasn't
 * selected, and [secondTabId] is gathered directly below it in the displayed Tab List (before it
 * in the browser's reversed tab order).
 */
internal fun startSplitFromSidebar(
    firstTabId: String,
    secondTabId: String,
    currentSelectedTabId: String?,
    selectTab: (String) -> Unit,
    moveTab: (tabId: String, targetTabId: String, placeAfter: Boolean) -> Unit,
    phone: Boolean = false,
    orientation: SplitOrientation = SplitOrientation.Horizontal,
) {
    if (firstTabId == secondTabId) return
    SplitView.start(firstTabId, secondTabId, phone, orientation)
    if (currentSelectedTabId != firstTabId) selectTab(firstTabId)
    if (phone && orientation == SplitOrientation.Horizontal) {
        // Phone horizontal group order is [secondary left, main right]: gather the main tab below
        // the narrow pane in the displayed (reversed-store) Tab List. Vertical phone and tablet
        // groups are [first/main top, second bottom], so the second tab goes below the first.
        moveTab(firstTabId, secondTabId, false)
    } else {
        moveTab(secondTabId, firstTabId, false)
    }
}
