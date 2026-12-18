/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import kotlin.math.roundToInt

/**
 * A recursive split layout: leaves are pane tab ids; each branch divides its own region along
 * [orientation] with [first] taking [weight] of the usable main axis and [second] the rest.
 * Same-orientation nesting is equivalent to one linear run; mixed orientations make nested
 * layouts (a sidebar column beside a stacked pair, a top row above a bottom pane, ...).
 */
sealed interface SplitNode {
    data class Pane(val tabId: String) : SplitNode

    data class Branch(
        val orientation: SplitOrientation,
        val first: SplitNode,
        val second: SplitNode,
        val weight: Float,
    ) : SplitNode
}

internal fun SplitNode.leafIds(): List<String> =
    when (this) {
        is SplitNode.Pane -> listOf(tabId)
        is SplitNode.Branch -> first.leafIds() + second.leafIds()
    }

internal fun SplitNode.rootOrientation(): SplitOrientation =
    when (this) {
        is SplitNode.Pane -> SplitOrientation.Horizontal
        is SplitNode.Branch -> orientation
    }

internal fun SplitNode.areaFractions(): Map<String, Float> {
    val result = LinkedHashMap<String, Float>()
    fun visit(
        node: SplitNode,
        fraction: Float,
    ) {
        when (node) {
            is SplitNode.Pane -> result[node.tabId] = (result[node.tabId] ?: 0f) + fraction
            is SplitNode.Branch -> {
                visit(node.first, fraction * node.weight)
                visit(node.second, fraction * (1f - node.weight))
            }
        }
    }
    visit(this, 1f)
    return result
}

internal fun SplitNode.allBranchesSameOrientation(orientation: SplitOrientation = rootOrientation()): Boolean =
    when (this) {
        is SplitNode.Pane -> true
        is SplitNode.Branch -> orientation == this.orientation && first.allBranchesSameOrientation(orientation) && second.allBranchesSameOrientation(orientation)
    }

/**
 * Cumulative boundary ratios when the tree is one flat run (all branches share the root
 * orientation), or the in-order cumulative leaf area fractions otherwise.
 */
internal fun SplitNode.linearRatios(): List<Float> {
    val ids = leafIds()
    if (ids.size < 2) return emptyList()
    val fractions = areaFractions()
    var cumulative = 0f
    return ids.dropLast(1).map { id ->
        cumulative += fractions[id] ?: 0f
        cumulative.coerceIn(0f, 1f)
    }
}

internal fun SplitNode.isFlatLinear(): Boolean =
    when (this) {
        is SplitNode.Pane -> true
        is SplitNode.Branch -> first.allBranchesSameOrientation(orientation) && second.allBranchesSameOrientation(orientation)
    }

internal fun validateSplitTree(tree: SplitNode): Boolean {
    val ids = tree.leafIds()
    if (ids.size !in 2..SPLIT_MAX_PANES) return false
    if (ids.any { it.isBlank() } || ids.distinct().size != ids.size) return false
    fun check(node: SplitNode): Boolean =
        when (node) {
            is SplitNode.Pane -> true
            is SplitNode.Branch -> {
                node.weight.isFinite() && node.weight > 0f && node.weight < 1f &&
                    check(node.first) && check(node.second)
            }
        }
    return check(tree)
}

/** Builds the canonical flat tree for a legacy linear group (pane order and cumulative ratios). */
internal fun linearSplitTree(
    paneIds: List<String>,
    orientation: SplitOrientation,
    ratios: List<Float> = equalSplitRatios(paneIds.size),
): SplitNode {
    require(paneIds.size in 2..SPLIT_MAX_PANES) { "a split group needs two or three panes" }
    require(paneIds.distinct().size == paneIds.size) { "pane tabs must be distinct" }
    val bounded = normalizeSplitRatios(ratios, paneIds.size)
    val bounds = listOf(0f) + bounded + listOf(1f)
    val shares = List(paneIds.size) { index -> bounds[index + 1] - bounds[index] }
    return buildFlatTree(paneIds, orientation, shares)
}

internal fun linearSplitTreeFromFractions(
    paneIds: List<String>,
    orientation: SplitOrientation,
    fractions: Map<String, Float>,
): SplitNode {
    val shares = paneIds.map { (fractions[it] ?: 0f).coerceAtLeast(0.0001f) }
    val total = shares.sum()
    return buildFlatTree(paneIds, orientation, shares.map { it / total })
}

private fun buildFlatTree(
    paneIds: List<String>,
    orientation: SplitOrientation,
    shares: List<Float>,
): SplitNode {
    val total = shares.sum()
    require(total > 0f && total.isFinite()) { "split shares must sum to a positive amount" }
    fun build(
        index: Int,
        remaining: Float,
    ): SplitNode {
        val pane = SplitNode.Pane(paneIds[index])
        if (index == paneIds.lastIndex) return pane
        val share = shares[index] / remaining
        val rest = remaining - shares[index]
        return SplitNode.Branch(
            orientation = orientation,
            first = pane,
            second = build(index + 1, rest),
            weight = share.coerceIn(0.0001f, 0.9999f),
        )
    }
    return build(0, total)
}

private fun pruneLeaf(
    node: SplitNode,
    tabId: String,
): SplitNode? =
    when (node) {
        is SplitNode.Pane -> if (node.tabId == tabId) null else node
        is SplitNode.Branch -> {
            val first = pruneLeaf(node.first, tabId)
            val second = pruneLeaf(node.second, tabId)
            when {
                first == null -> second
                second == null -> first
                else -> SplitNode.Branch(node.orientation, first, second, node.weight)
            }
        }
    }

internal fun subtreeFraction(
    node: SplitNode,
    fractions: Map<String, Float>,
): Float =
    when (node) {
        is SplitNode.Pane -> fractions[node.tabId] ?: 0f
        is SplitNode.Branch -> subtreeFraction(node.first, fractions) + subtreeFraction(node.second, fractions)
    }

private fun reweight(
    node: SplitNode,
    fractions: Map<String, Float>,
): SplitNode =
    when (node) {
        is SplitNode.Pane -> node
        is SplitNode.Branch -> {
            val first = reweight(node.first, fractions)
            val second = reweight(node.second, fractions)
            val firstShare = subtreeFraction(first, fractions)
            val secondShare = subtreeFraction(second, fractions)
            val total = firstShare + secondShare
            SplitNode.Branch(
                orientation = node.orientation,
                first = first,
                second = second,
                weight = if (total > 0f) (firstShare / total).coerceIn(0.0001f, 0.9999f) else 0.5f,
            )
        }
    }

/** Removes one leaf, keeping the nesting of the rest and their relative shares. */
internal fun SplitNode.withoutPane(
    tabId: String,
    oldFractions: Map<String, Float> = areaFractions(),
): SplitNode? {
    val pruned = pruneLeaf(this, tabId) ?: return null
    return reweight(pruned, oldFractions)
}

internal fun SplitNode.swapPanes(
    firstId: String,
    secondId: String,
): SplitNode =
    when (this) {
        is SplitNode.Pane ->
            when (tabId) {
                firstId -> SplitNode.Pane(secondId)
                secondId -> SplitNode.Pane(firstId)
                else -> this
            }
        is SplitNode.Branch ->
            SplitNode.Branch(
                orientation = orientation,
                first = first.swapPanes(firstId, secondId),
                second = second.swapPanes(firstId, secondId),
                weight = weight,
            )
    }

/**
 * Replaces the leaf ids in tree reading order with [paneIds], keeping every branch orientation
 * and weight (so recursive corner-snap shapes survive pane-order operations like swapping sides).
 */
internal fun SplitNode.replacePaneIds(paneIds: List<String>): SplitNode {
    require(paneIds.size == leafIds().size) { "a split tree needs one replacement id per pane" }
    var index = 0
    fun replace(node: SplitNode): SplitNode =
        when (node) {
            is SplitNode.Pane -> SplitNode.Pane(paneIds[index++])
            is SplitNode.Branch -> node.copy(first = replace(node.first), second = replace(node.second))
        }
    return replace(this)
}

internal fun SplitNode.replaceWeight(
    path: List<Int>,
    weight: Float,
): SplitNode {
    if (path.isEmpty()) {
        return if (this is SplitNode.Branch) copy(weight = weight) else this
    }
    if (this !is SplitNode.Branch) return this
    return if (path.first() == 0) {
        copy(first = first.replaceWeight(path.drop(1), weight))
    } else {
        copy(second = second.replaceWeight(path.drop(1), weight))
    }
}

internal fun SplitNode.branchAt(path: List<Int>): SplitNode.Branch? {
    if (path.isEmpty()) return this as? SplitNode.Branch
    val branch = this as? SplitNode.Branch ?: return null
    return if (path.first() == 0) branch.first.branchAt(path.drop(1)) else branch.second.branchAt(path.drop(1))
}

/**
 * The minimum leaf-width/height budget a subtree needs along [orientation], excluding the
 * gutters inside it: same-orientation children sum their leaves' minimums; a perpendicular child
 * only needs the minimum extent itself (its panes share the parent's axis width/height).
 */
internal fun minLeafBudgetAlong(
    node: SplitNode,
    orientation: SplitOrientation,
    minPaneMainSizePx: Int,
): Int {
    if (minPaneMainSizePx <= 0) return 0
    return when (node) {
        is SplitNode.Pane -> minPaneMainSizePx
        is SplitNode.Branch ->
            if (node.orientation == orientation) {
                minLeafBudgetAlong(node.first, orientation, minPaneMainSizePx) +
                    minLeafBudgetAlong(node.second, orientation, minPaneMainSizePx)
            } else {
                minPaneMainSizePx
            }
    }
}

internal fun branchWithFractions(
    orientation: SplitOrientation,
    first: SplitNode,
    second: SplitNode,
    fractions: Map<String, Float>,
): SplitNode.Branch {
    val firstShare = subtreeFraction(first, fractions)
    val secondShare = subtreeFraction(second, fractions)
    val total = firstShare + secondShare
    return SplitNode.Branch(
        orientation = orientation,
        first = first,
        second = second,
        weight = if (total > 0f) (firstShare / total).coerceIn(0.0001f, 0.9999f) else 0.5f,
    )
}

/**
 * Splits [node] into the direct children of a branch along [orientation], flattening nested
 * branches of the same orientation into flat items with their effective weight and paths, and
 * recording every same-orientation branch's gutter boundary index for the layout.
 */
internal data class FlatSplitItem(
    val node: SplitNode,
    val weight: Float,
    val path: List<Int>,
)

internal data class FlatSplitBoundary(
    val path: List<Int>,
    val orientation: SplitOrientation,
    val boundaryIndex: Int,
    val weight: Float,
    val startIndex: Int,
    val endIndex: Int,
)

internal fun flattenSplitBranch(
    branch: SplitNode.Branch,
    basePath: List<Int> = emptyList(),
): Pair<List<FlatSplitItem>, List<FlatSplitBoundary>> {
    val items = mutableListOf<FlatSplitItem>()
    val boundaries = mutableListOf<FlatSplitBoundary>()

    fun flatten(
        node: SplitNode,
        path: List<Int>,
        weight: Float,
    ) {
        if (node is SplitNode.Branch && node.orientation == branch.orientation) {
            val start = items.size
            flatten(node.first, path + 0, weight * node.weight)
            val boundaryIndex = items.size - 1
            flatten(node.second, path + 1, weight * (1f - node.weight))
            val end = items.size - 1
            boundaries +=
                FlatSplitBoundary(
                    path = path,
                    orientation = node.orientation,
                    boundaryIndex = boundaryIndex,
                    weight = node.weight,
                    startIndex = start,
                    endIndex = end,
                )
        } else {
            items += FlatSplitItem(node, weight, path)
        }
    }
    flatten(branch, basePath, 1f)
    return items to boundaries
}

/**
 * Which pane leaf a divider at [branchPath] dragged to an outer edge detaches with three panes:
 * the leaf(s) in the branch child facing that edge; if that side of a nested layout holds two
 * leaves, the first one in tree reading order is the edge pane.
 */
fun splitEdgePaneToDetach(
    group: SplitGroup,
    branchPath: List<Int>,
    edgeAtStart: Boolean,
): String? {
    val branch = group.tree.branchAt(branchPath) ?: return null
    val side = if (edgeAtStart) branch.first else branch.second
    return side.leafIds().firstOrNull()
}

/**
 * The pane an edge-dragged divider detaches from the split: the edge pane on a two-pane split
 * (which then dissolves, showing the other pane) or the edge pane on a three-pane split. The edge
 * direction comes from the drag release, or [releaseRatio] when the final move never entered the
 * edge zone (a fast fling). Never guessed from the last dragged branch weight.
 */
fun splitEdgeDragPaneToDetach(
    group: SplitGroup,
    branch: SplitBranchGeometry?,
    edge: SplitDividerEdge?,
    releaseRatio: Float? = null,
): String? {
    if (group.paneIds.size < 2 || branch == null) return null
    val resolvedEdge = edge ?: releaseRatio?.let(::splitDividerDissolveEdge) ?: return null
    val atStart =
        when (resolvedEdge) {
            SplitDividerEdge.Left -> true
            SplitDividerEdge.Right -> false
        }
    return splitEdgePaneToDetach(group, branch.path, atStart)
}

/**
 * Which pane stays in view after the edge-dragged divider detaches [detachedTabId]: with three
 * panes the larger-area surviving pane keeps focus (shares from [group], the pre-drag snapshot);
 * with two panes the split dissolves and the other pane is shown.
 */
fun detachFocusPane(
    group: SplitGroup,
    detachedTabId: String,
): String? {
    if (detachedTabId !in group.paneIds) return null
    val remaining = group.paneIds.filter { it != detachedTabId }
    if (remaining.isEmpty()) return null
    if (group.paneIds.size <= 2) return remaining.first()
    val shares = group.areaFractions()
    return remaining.maxByOrNull { shares[it] ?: 0f } ?: remaining.first()
}

/** The pane shares of a snap mapping, keyed by tab id; used by callers that show/verify sizes. */
fun SplitGroup.paneFractions(): Map<String, Float> = tree.areaFractions()

/**
 * Snap [draggedPaneId] to [zone] in [group]:
 * - edges put the dragged pane on that outer side and the remaining tree in the other region;
 * - corners (three tablet panes only) put it in the chosen corner and the other two in their
 *   existing order in the other cells;
 * - centre swaps it with the nearest other pane in place.
 * Every leaf keeps its old area fraction; parent weights come from the combined old fractions of
 * the leaves each new region holds. Corners need three panes on phone and tablet; phones get the
 * full suite up to three panes. Returns null when the mapping is unavailable.
 */
fun snapTarget(
    zone: SplitSnapZone?,
    draggedPaneId: String,
    group: SplitGroup,
    phone: Boolean = false,
): SplitGroup? {
    if (zone == null) return null
    val index = group.paneIds.indexOf(draggedPaneId)
    if (index < 0) return null
    if (group.paneIds.size > splitMaxPanes(phone)) return null
    val isCorner = zone in SPLIT_SNAP_CORNERS
    if (isCorner && group.paneIds.size < 3) return null
    val fractions = group.tree.areaFractions()
    val dragged = SplitNode.Pane(draggedPaneId)
    val total = 1f

    if (zone == SplitSnapZone.Center) {
        val targetIndex = nearestPaneIndex(index, group.paneIds.size)
        if (targetIndex !in group.paneIds.indices) return null
        val other = group.paneIds[targetIndex]
        return SplitGroup(group.tree.swapPanes(draggedPaneId, other))
    }
    if (isCorner) {
        val remaining = group.tree.withoutPane(draggedPaneId, fractions) ?: return null
        val remainingIds = remaining.leafIds()
        if (remainingIds.size != 2) return null
        val r0 = SplitNode.Pane(remainingIds[0])
        val r1 = SplitNode.Pane(remainingIds[1])
        val tree: SplitNode =
            if (group.orientation == SplitOrientation.Horizontal) {
                val candidate =
                    when (zone) {
                        SplitSnapZone.TopLeft -> {
                            val col = branchWithFractions(SplitOrientation.Vertical, dragged, r0, fractions)
                            branchWithFractions(SplitOrientation.Horizontal, col, r1, fractions)
                        }
                        SplitSnapZone.BottomLeft -> {
                            val col = branchWithFractions(SplitOrientation.Vertical, r0, dragged, fractions)
                            branchWithFractions(SplitOrientation.Horizontal, col, r1, fractions)
                        }
                        SplitSnapZone.TopRight -> {
                            val col = branchWithFractions(SplitOrientation.Vertical, dragged, r1, fractions)
                            branchWithFractions(SplitOrientation.Horizontal, r0, col, fractions)
                        }
                        SplitSnapZone.BottomRight -> {
                            val col = branchWithFractions(SplitOrientation.Vertical, r1, dragged, fractions)
                            branchWithFractions(SplitOrientation.Horizontal, r0, col, fractions)
                        }
                        else -> null
                    }
                candidate ?: return null
            } else {
                val candidate =
                    when (zone) {
                        SplitSnapZone.TopLeft -> {
                            val row = branchWithFractions(SplitOrientation.Horizontal, dragged, r0, fractions)
                            branchWithFractions(SplitOrientation.Vertical, row, r1, fractions)
                        }
                        SplitSnapZone.TopRight -> {
                            val row = branchWithFractions(SplitOrientation.Horizontal, r0, dragged, fractions)
                            branchWithFractions(SplitOrientation.Vertical, row, r1, fractions)
                        }
                        SplitSnapZone.BottomLeft -> {
                            val row = branchWithFractions(SplitOrientation.Horizontal, dragged, r1, fractions)
                            branchWithFractions(SplitOrientation.Vertical, r0, row, fractions)
                        }
                        SplitSnapZone.BottomRight -> {
                            val row = branchWithFractions(SplitOrientation.Horizontal, r1, dragged, fractions)
                            branchWithFractions(SplitOrientation.Vertical, r0, row, fractions)
                        }
                        else -> null
                    }
                candidate ?: return null
            }
        return SplitGroup(tree)
    }
    val remaining = group.tree.withoutPane(draggedPaneId, fractions) ?: return null
    val tree =
        when (zone) {
            SplitSnapZone.Left ->
                branchWithFractions(SplitOrientation.Horizontal, dragged, remaining, fractions)
            SplitSnapZone.Right ->
                branchWithFractions(SplitOrientation.Horizontal, remaining, dragged, fractions)
            SplitSnapZone.Top ->
                branchWithFractions(SplitOrientation.Vertical, dragged, remaining, fractions)
            SplitSnapZone.Bottom ->
                branchWithFractions(SplitOrientation.Vertical, remaining, dragged, fractions)
            else -> return null
        }
    if (total <= 0f) return null
    return SplitGroup(tree)
}

private fun nearestPaneIndex(
    draggedIndex: Int,
    count: Int,
): Int =
    when {
        draggedIndex == 0 -> 1
        draggedIndex == count - 1 -> count - 2
        else -> draggedIndex - 1
    }

/**
 * Adding [tabId] to a two-pane group appends it on the same orientation with equal thirds. This
 * keeps the fresh-pane default (owner-judge point from ticket 25) instead of redistributing the
 * pair's existing shares.
 */
internal fun addSplitPane(
    group: SplitGroup,
    tabId: String,
): SplitNode? {
    if (group.paneIds.size >= SPLIT_MAX_PANES) return null
    if (tabId in group.paneIds) return null
    val ids = group.paneIds + tabId
    val tree = linearSplitTree(ids, group.orientation, equalSplitRatios(ids.size))
    return tree
}

/** Rounds a fraction of [total] as the old split geometry did. */
internal fun fractionPixels(
    fraction: Float,
    total: Int,
): Int = (fraction.coerceIn(0f, 1f) * total).roundToInt()
