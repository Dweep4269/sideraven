/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import kotlin.math.roundToInt

/** The minimum main-axis size of a split pane on a tablet, in dp. */
const val SPLIT_MIN_PANE_MAIN_DP = 220f

/** One pane's card, its header strip on top (possibly zero-height) and its page below. */
data class SplitPaneGeometry(
    val card: SplitPaneBounds,
    val header: SplitPaneBounds,
    val page: SplitPaneBounds,
)

/** One internal split boundary's placed region and gutter in a recursive tree layout. */
data class SplitBranchGeometry(
    val path: List<Int>,
    val orientation: SplitOrientation,
    val region: SplitPaneBounds,
    val gutter: SplitPaneBounds,
    val weight: Float,
    val localBoundaryIndex: Int = 0,
    val gutterCount: Int = 1,
    val outerStart: Boolean = true,
    val outerEnd: Boolean = true,
    /** Whether this boundary belongs to a sliding canvas branch (its gutter uses canvas seam drag geometry). */
    val canvas: Boolean = false,
    /** For a canvas boundary: the side of the seam its parked sliver sits on (Left = start/top, Right = end/bottom). */
    val canvasSliverEdge: SplitDividerEdge? = null,
    /** A pane tab whose canvas translation is the branch's translation, for moving handles with the strip. */
    val anchorTabId: String? = null,
)

/**
 * The Stage E split layout engine: N (2-3) pane cards in a row or column, with a header strip on
 * top of each card, a gutter between adjacent cards, the cumulative effective leaf area ratios
 * actually laid out in reading order after min-size clamping and gutters (for a flat row/column
 * these equal the cumulative usable-main-axis boundary ratios), and the full split area. For a
 * nested tree layout [tree] holds the tree and [branches] every internal boundary; linear layouts
 * leave them empty/default.
 */
data class SplitLayout(
    val orientation: SplitOrientation,
    val area: SplitPaneBounds,
    val panes: List<SplitPaneGeometry>,
    val gutters: List<SplitPaneBounds>,
    val ratios: List<Float>,
    val tree: SplitNode? = null,
    val branches: List<SplitBranchGeometry> = emptyList(),
    val gutterWidth: Int = 0,
    val headerHeight: Int = 0,
    val canvas: Boolean = false,
)

/**
 * Lays out [ratios].size + 1 panes inside the area. [ratios] are cumulative fractions of the
 * usable main axis (the area less all gutters), one per boundary; [minPaneMainSizePx] clamps each
 * pane on the main axis (width in a row, height in a column). Returns null when the area is too
 * small to satisfy the pane minimums or has no room for headers/gutters.
 */
fun splitLayout(
    orientation: SplitOrientation,
    areaLeft: Int,
    areaTop: Int,
    areaWidth: Int,
    areaHeight: Int,
    ratios: List<Float>,
    gutterWidth: Int,
    headerHeight: Int,
    minPaneMainSizePx: Int = 0,
): SplitLayout? {
    val paneCount = ratios.size + 1
    if (paneCount !in 2..SPLIT_MAX_PANES) return null
    if (areaWidth <= 0 || areaHeight <= 0 || gutterWidth < 0 || headerHeight < 0) return null
    val horizontal = orientation == SplitOrientation.Horizontal
    val mainExtent = if (horizontal) areaWidth else areaHeight
    val crossExtent = if (horizontal) areaHeight else areaWidth
    val totalGutters = gutterWidth * (paneCount - 1)
    val usable = mainExtent - totalGutters
    if (usable <= 0) return null
    if (crossExtent <= headerHeight) return null
    val minSize = minPaneMainSizePx.coerceAtLeast(0)
    val canClampMinimum = minSize > 0 && minSize.toLong() * paneCount <= usable.toLong()

    val normalized = normalizeSplitRatios(ratios, paneCount)
    val shares =
        buildList {
            var previous = 0f
            for (ratio in normalized) {
                add(ratio - previous)
                previous = ratio
            }
            add(1f - previous)
        }
    val clampedShares =
        when {
            !canClampMinimum -> shares
            else -> clampSharesToMinimum(shares, minSize.toFloat() / usable)
        }
    val requestedSizes = allocateMainSizes(clampedShares, usable, if (canClampMinimum) minSize else 0) ?: return null
    val sizes =
        if (requestedSizes.any { it <= 0 }) {
            // Degenerate ratios in a split too small for the minimum still keep every pane alive.
            allocateMainSizes(equalSplitShares(paneCount), usable, 0) ?: return null
        } else {
            requestedSizes
        }
    if (sizes.any { it <= 0 }) return null
    if (!horizontal && sizes.any { it <= headerHeight }) return null

    val cards = ArrayList<SplitPaneGeometry>(paneCount)
    val gutters = ArrayList<SplitPaneBounds>(paneCount - 1)
    var position = if (horizontal) areaLeft else areaTop
    for (index in 0 until paneCount) {
        val size = sizes[index]
        val card =
            if (horizontal) {
                SplitPaneBounds(position, areaTop, size, areaHeight)
            } else {
                SplitPaneBounds(areaLeft, position, areaWidth, size)
            }
        val header = SplitPaneBounds(card.left, card.top, card.width, headerHeight)
        val page = SplitPaneBounds(card.left, card.top + headerHeight, card.width, card.height - headerHeight)
        cards += SplitPaneGeometry(card = card, header = header, page = page)
        if (index < paneCount - 1) {
            val gutter =
                if (horizontal) {
                    SplitPaneBounds(position + size, areaTop, gutterWidth, areaHeight)
                } else {
                    SplitPaneBounds(areaLeft, position + size, areaWidth, gutterWidth)
                }
            gutters += gutter
            position += size + gutterWidth
        }
    }

    val effectiveRatios =
        buildList {
            var cumulative = 0
            repeat(paneCount - 1) { index ->
                cumulative += sizes[index]
                add((cumulative.toFloat() / usable).coerceIn(0f, 1f))
            }
        }
    return SplitLayout(
        orientation = orientation,
        area = SplitPaneBounds(areaLeft, areaTop, areaWidth, areaHeight),
        panes = cards,
        gutters = gutters,
        ratios = effectiveRatios,
    )
}

/**
 * The recursive split tree layout: lays out [tree] in the area, flattening runs of the same
 * orientation so linear 2/3-pane groups keep their familiar geometry, while mixed row/column
 * nesting lays out each branch inside its own region. Every branch has a gutter and description;
 * [minPaneMainSizePx] clamps each branch's two sides using the minimum extent of its subtrees.
 */
fun splitTreeLayout(
    tree: SplitNode,
    areaLeft: Int,
    areaTop: Int,
    areaWidth: Int,
    areaHeight: Int,
    gutterWidth: Int,
    headerHeight: Int,
    minPaneMainSizePx: Int = 0,
): SplitLayout? {
    if (!validateSplitTree(tree)) return null
    if (areaWidth <= 0 || areaHeight <= 0 || gutterWidth < 0 || headerHeight < 0) return null
    if (areaHeight <= headerHeight) return null
    val panes = mutableListOf<SplitPaneGeometry>()
    val branches = mutableListOf<SplitBranchGeometry>()
    val minSize = minPaneMainSizePx.coerceAtLeast(0)

    fun layout(
        node: SplitNode,
        bounds: SplitPaneBounds,
        path: List<Int>,
    ): Boolean {
        when (node) {
            is SplitNode.Pane -> {
                if (bounds.width <= 0 || bounds.height <= headerHeight) return false
                val header = SplitPaneBounds(bounds.left, bounds.top, bounds.width, headerHeight)
                val page = SplitPaneBounds(bounds.left, bounds.top + headerHeight, bounds.width, bounds.height - headerHeight)
                if (page.height <= 0) return false
                panes += SplitPaneGeometry(card = bounds, header = header, page = page)
                return true
            }
            is SplitNode.Branch -> {
                val (items, boundaries) = flattenSplitBranch(node, path)
                if (items.isEmpty()) return false
                val horizontal = node.orientation == SplitOrientation.Horizontal
                val mainExtent = if (horizontal) bounds.width else bounds.height
                val crossExtent = if (horizontal) bounds.height else bounds.width
                if (crossExtent <= headerHeight) return false
                val usable = mainExtent - gutterWidth * (items.size - 1)
                if (usable <= 0) return false
                val weightTotal = items.sumOf { it.weight.toDouble() }.toFloat()
                if (!weightTotal.isFinite() || weightTotal <= 0f) return false
                val shares = items.map { it.weight / weightTotal }
                val minimums = items.map { splitTreeNodeMinExtent(it.node, node.orientation, minSize, gutterWidth) }
                val canClamp = minSize > 0 && minimums.sumOf { it.toLong() } <= usable.toLong()
                val clampedShares =
                    if (canClamp) {
                        clampSharesToMinimums(shares, minimums.map { it.toFloat() / usable })
                    } else {
                        shares
                    }
                val sizes =
                    allocateTreeSizes(
                        shares = clampedShares,
                        usable = usable,
                        minimums = if (canClamp) minimums else List(items.size) { 0 },
                    ) ?: return false
                if (sizes.any { it <= 0 }) return false
                var position = if (horizontal) bounds.left else bounds.top
                val itemRegions = ArrayList<SplitPaneBounds>(items.size)
                val localGutters = ArrayList<SplitPaneBounds>(items.size - 1)
                for (index in items.indices) {
                    val size = sizes[index]
                    val region =
                        if (horizontal) {
                            SplitPaneBounds(position, bounds.top, size, bounds.height)
                        } else {
                            SplitPaneBounds(bounds.left, position, bounds.width, size)
                        }
                    itemRegions += region
                    position += size
                    if (index < items.size - 1) {
                        localGutters +=
                            if (horizontal) {
                                SplitPaneBounds(position, bounds.top, gutterWidth, bounds.height)
                            } else {
                                SplitPaneBounds(bounds.left, position, bounds.width, gutterWidth)
                            }
                        position += gutterWidth
                    }
                }
                val localBranches = ArrayList<SplitBranchGeometry>(boundaries.size)
                for (boundary in boundaries) {
                    val start = itemRegions[boundary.startIndex]
                    val end = itemRegions[boundary.endIndex]
                    val region =
                        if (horizontal) {
                            SplitPaneBounds(start.left, bounds.top, end.left + end.width - start.left, bounds.height)
                        } else {
                            SplitPaneBounds(bounds.left, start.top, bounds.width, end.top + end.height - start.top)
                        }
                    val localIndex = boundary.boundaryIndex - boundary.startIndex
                    val gutterCount = (boundary.endIndex - boundary.startIndex).coerceAtLeast(1)
                    val touchesStart =
                        if (boundary.orientation == SplitOrientation.Horizontal) {
                            region.left == areaLeft && localIndex == 0
                        } else {
                            region.top == areaTop && localIndex == 0
                        }
                    val touchesEnd =
                        if (boundary.orientation == SplitOrientation.Horizontal) {
                            region.left + region.width == areaLeft + areaWidth && localIndex == gutterCount - 1
                        } else {
                            region.top + region.height == areaTop + areaHeight && localIndex == gutterCount - 1
                        }
                    localBranches +=
                        SplitBranchGeometry(
                            path = boundary.path,
                            orientation = boundary.orientation,
                            region = region,
                            gutter = localGutters[boundary.boundaryIndex],
                            weight = boundary.weight,
                            localBoundaryIndex = localIndex,
                            gutterCount = gutterCount,
                            outerStart = touchesStart,
                            outerEnd = touchesEnd,
                        )
                }
                for (index in items.indices) {
                    if (!layout(items[index].node, itemRegions[index], items[index].path)) return false
                }
                branches += localBranches
                return true
            }
        }
    }

    if (!layout(tree, SplitPaneBounds(areaLeft, areaTop, areaWidth, areaHeight), emptyList())) return null
    if (panes.size != tree.leafIds().size) return null
    val sortedBranches =
        branches.sortedWith(
            compareBy<SplitBranchGeometry>({ it.path.size }, { it.path.toString() }),
        )
    val totalPaneArea = panes.sumOf { it.card.width.toLong() * it.card.height.toLong() }
    val effectiveRatios =
        if (totalPaneArea > 0L) {
            buildList {
                var cumulative = 0L
                panes.dropLast(1).forEach { pane ->
                    cumulative += pane.card.width.toLong() * pane.card.height.toLong()
                    add((cumulative.toFloat() / totalPaneArea.toFloat()).coerceIn(0f, 1f))
                }
            }
        } else {
            tree.linearRatios()
        }
    return SplitLayout(
        orientation = tree.rootOrientation(),
        area = SplitPaneBounds(areaLeft, areaTop, areaWidth, areaHeight),
        panes = panes,
        gutters = sortedBranches.map { it.gutter },
        ratios = effectiveRatios,
        tree = tree,
        branches = sortedBranches,
        gutterWidth = gutterWidth,
        headerHeight = headerHeight,
    )
}

/** Alias for callers thinking of the split layout engine in tree terms. */
fun splitLayout(
    tree: SplitNode,
    areaLeft: Int,
    areaTop: Int,
    areaWidth: Int,
    areaHeight: Int,
    gutterWidth: Int,
    headerHeight: Int,
    minPaneMainSizePx: Int = 0,
): SplitLayout? =
    splitTreeLayout(
        tree = tree,
        areaLeft = areaLeft,
        areaTop = areaTop,
        areaWidth = areaWidth,
        areaHeight = areaHeight,
        gutterWidth = gutterWidth,
        headerHeight = headerHeight,
        minPaneMainSizePx = minPaneMainSizePx,
    )

/** The minimum main-axis extent a subtree needs when laid out along [orientation]. */
internal fun splitTreeNodeMinExtent(
    node: SplitNode,
    orientation: SplitOrientation,
    minPaneMainSizePx: Int,
    gutterWidth: Int,
): Int {
    if (minPaneMainSizePx <= 0) return 0
    return when (node) {
        is SplitNode.Pane -> minPaneMainSizePx
        is SplitNode.Branch ->
            if (node.orientation == orientation) {
                splitTreeNodeMinExtent(node.first, orientation, minPaneMainSizePx, gutterWidth) +
                    gutterWidth +
                    splitTreeNodeMinExtent(node.second, orientation, minPaneMainSizePx, gutterWidth)
            } else {
                maxOf(
                    splitTreeNodeMinExtent(node.first, orientation, minPaneMainSizePx, gutterWidth),
                    splitTreeNodeMinExtent(node.second, orientation, minPaneMainSizePx, gutterWidth),
                )
            }
    }
}

internal fun clampSharesToMinimums(
    shares: List<Float>,
    minimumFractions: List<Float>,
): List<Float> {
    if (shares.isEmpty()) return shares
    val result = shares.toMutableList()
    val fixed = BooleanArray(shares.size)
    repeat(shares.size + 1) {
        val free = shares.indices.filter { !fixed[it] }
        if (free.isEmpty()) return result
        val fixedTotal = shares.indices.filter { fixed[it] }.sumOf { result[it].toDouble() }.toFloat()
        val freeTotal = (1f - fixedTotal).coerceAtLeast(0f)
        val originalFree = free.sumOf { shares[it].toDouble() }.toFloat()
        for (index in free) {
            result[index] =
                if (originalFree > 0f) {
                    freeTotal * shares[index] / originalFree
                } else {
                    freeTotal / free.size
                }
        }
        val tooSmall = free.filter { result[it] < minimumFractions[it] - 1e-6f }
        if (tooSmall.isEmpty()) return result
        for (index in tooSmall) {
            result[index] = minimumFractions[index]
            fixed[index] = true
        }
    }
    return result
}

internal fun allocateTreeSizes(
    shares: List<Float>,
    usable: Int,
    minimums: List<Int>,
): List<Int>? {
    val count = shares.size
    if (count == 0 || usable <= 0) return null
    val edges = IntArray(count + 1)
    edges[0] = 0
    var cumulative = 0f
    for (index in 0 until count - 1) {
        cumulative += shares[index]
        edges[index + 1] = (cumulative * usable).roundToInt()
    }
    edges[count] = usable
    val sizes = IntArray(count) { index -> edges[index + 1] - edges[index] }
    if (sizes.any { it < 0 }) return null
    for (index in 0 until count) {
        var guard = 0
        while (sizes[index] < minimums[index] && guard < usable + count) {
            guard++
            var donor = -1
            for (offset in 1..count) {
                for (candidate in intArrayOf(index - offset, index + offset)) {
                    if (candidate in 0 until count && sizes[candidate] > minimums[candidate]) {
                        if (donor < 0 || sizes[candidate] > sizes[donor]) donor = candidate
                    }
                }
                if (donor >= 0) break
            }
            if (donor < 0) return null
            sizes[index]++
            sizes[donor]--
        }
        if (sizes[index] < minimums[index]) return null
    }
    return sizes.toList()
}

private fun equalSplitShares(paneCount: Int): List<Float> = List(paneCount) { 1f / paneCount }

/**
 * Raises any requested share below [minimumFraction] to the minimum and redistributes the rest
 * proportionally among the panes that still have room.
 */
private fun clampSharesToMinimum(
    shares: List<Float>,
    minimumFraction: Float,
): List<Float> {
    if (shares.isEmpty() || minimumFraction <= 0f) return shares
    val result = shares.toMutableList()
    val fixed = BooleanArray(shares.size)
    repeat(shares.size + 1) {
        val free = shares.indices.filter { !fixed[it] }
        if (free.isEmpty()) return@repeat
        val fixedTotal = shares.indices.filter { fixed[it] }.sumOf { result[it].toDouble() }.toFloat()
        val freeTotal = (1f - fixedTotal).coerceAtLeast(0f)
        val requestedFree = free.sumOf { shares[it].toDouble() }.toFloat()
        for (index in free) {
            result[index] =
                if (requestedFree > 0f) {
                    freeTotal * shares[index] / requestedFree
                } else {
                    freeTotal / free.size
                }
        }
        val tooSmall = free.filter { result[it] < minimumFraction - 1e-6f }
        if (tooSmall.isEmpty()) return result
        for (index in tooSmall) {
            result[index] = minimumFraction
            fixed[index] = true
        }
    }
    return result
}

/**
 * Turns shares of [usable] pixels into integer pane sizes that each keep [minSize], using rounded
 * cumulative boundaries so equal splits stay balanced.
 */
private fun allocateMainSizes(
    shares: List<Float>,
    usable: Int,
    minSize: Int,
): List<Int>? {
    val count = shares.size
    val edges = IntArray(count + 1)
    edges[0] = 0
    var cumulative = 0f
    for (index in 0 until count - 1) {
        cumulative += shares[index]
        edges[index + 1] = (cumulative * usable).roundToInt()
    }
    edges[count] = usable
    val widths = IntArray(count) { index -> edges[index + 1] - edges[index] }
    if (widths.any { it < 0 }) return null
    for (index in 0 until count) {
        while (widths[index] < minSize) {
            val rightOk = index + 1 < count && widths[index + 1] > minSize
            val leftOk = index > 0 && widths[index - 1] > minSize
            val donor =
                when {
                    rightOk && leftOk -> if (widths[index + 1] >= widths[index - 1]) index + 1 else index - 1
                    rightOk -> index + 1
                    leftOk -> index - 1
                    else -> return null
                }
            widths[index]++
            widths[donor]--
        }
    }
    return widths.toList()
}
