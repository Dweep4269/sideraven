/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.animation.TimeInterpolator
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** The focused pane's share of the canvas in a two-pane branch (92%, leaving an 8% sliver). */
const val SPLIT_CANVAS_TWO_PANE_FOCUSED_FRACTION = 0.92f

/**
 * The focused pane's share in a three-pane branch (90%, leaving a 10% sliver in total). With three
 * panes the visible sliver is 10% at either end and 5% on each side of a focused middle pane.
 */
const val SPLIT_CANVAS_THREE_PANE_FOCUSED_FRACTION = 0.90f

/** How far a sliver drag must travel across the focused pane before releasing switches focus. */
const val SPLIT_CANVAS_DRAG_SWITCH_FRACTION = 0.25f

/** How far a canvas divider handle drags toward its screen edge (as a share of the seam's distance to it) to arm the edge action. */
const val SPLIT_CANVAS_DIVIDER_EDGE_FRACTION = 0.5f

/** The dimming over the parked pane's visible sliver and the shadow cast by the focused edge. */
const val SPLIT_CANVAS_SLIVER_DIM_ALPHA = 0.28f
const val SPLIT_CANVAS_SLIVER_SHADOW_ALPHA = 0.38f

/** The sliding canvas motion is a light spring like the Sidebar's gesture settle. */
const val SPLIT_CANVAS_SPRING_DAMPING = 0.7f
const val SPLIT_CANVAS_SPRING_OMEGA = 20f
const val SPLIT_CANVAS_SPRING_DURATION_MS = 420L

/** Left/right (horizontal) split branches: always on for phones; tablets use the Divider menu's Canvas split toggle. */
fun splitCanvasEnabled(
    phone: Boolean,
    setting: Boolean,
): Boolean = phone || setting

/** Top/down (vertical) split branches: Dynamic canvas split is its own toggle, independent of horizontal canvas mode. */
fun dynamicCanvasSplitEnabled(setting: Boolean): Boolean = setting

/** The focused pane fraction for a canvas branch with [itemCount] items (2 or 3). */
fun splitCanvasFocusedFraction(itemCount: Int): Float =
    if (itemCount <= 2) SPLIT_CANVAS_TWO_PANE_FOCUSED_FRACTION else SPLIT_CANVAS_THREE_PANE_FOCUSED_FRACTION

/** Whether the sliding canvas may animate at [level]: only Full moves; Reduced and Off snap. */
fun splitCanvasAnimates(level: AnimationLevel): Boolean = level == AnimationLevel.Full

/** The edge of a branch a canvas sliver sits on, naming the parked pane it reveals. */
enum class SplitCanvasSliverEdge { Left, Right, Top, Bottom }

/** One pane's translation from its stable base layout to the canvas's current sliding position. */
data class SplitCanvasTranslation(
    val dx: Float,
    val dy: Float,
) {
    companion object {
        val Zero = SplitCanvasTranslation(0f, 0f)
    }
}

/** A visible sliver of a parked pane in the sliding canvas, in browser-layout pixels. */
data class SplitCanvasSliver(
    val bounds: SplitPaneBounds,
    val targetTabId: String,
    val targetPaneIndex: Int,
    val edge: SplitCanvasSliverEdge,
)

/**
 * The laid-out canvas: [basePanes] are the stable, untransformed pane geometries used to size and
 * place the live views (so focus changes never resize or reload them), [layout] is the final
 * on-screen geometry after [translations] (for handles, crash covers, slivers and hit testing),
 * and [slivers] are the exposed parked-pane edges that intercept touches.
 */
data class SplitCanvasLayout(
    val tree: SplitNode,
    val basePanes: List<SplitPaneGeometry>,
    val layout: SplitLayout,
    val translations: Map<String, SplitCanvasTranslation>,
    val slivers: List<SplitCanvasSliver>,
    val focusedTabId: String,
)

/**
 * Lays out [group]'s split tree with the sliding canvas presentation:
 * - every branch whose orientation has canvas enabled ([horizontalCanvas] for left-right branches,
 *   [verticalCanvas] for top-down branches) lays its flattened children out as a strip of
 *   fixed-size pages, wider than the branch by the slivers, and shifts the strip so the focused
 *   child sits at the focused size with its neighbours peeking;
 * - other branches keep the normal split layout inside their region, so mixed trees work;
 * - pane sizes never depend on which pane is focused: focus only changes [translations].
 *
 * Returns null when no branch in the tree uses the canvas, or the area is too small to lay out.
 */
fun splitCanvasLayout(
    group: SplitGroup,
    focusedTabId: String?,
    areaLeft: Int,
    areaTop: Int,
    areaWidth: Int,
    areaHeight: Int,
    gutterWidth: Int,
    headerHeight: Int,
    minPaneMainSizePx: Int = 0,
    horizontalCanvas: Boolean = true,
    verticalCanvas: Boolean = false,
): SplitCanvasLayout? {
    val tree = group.tree
    if (!validateSplitTree(tree)) return null
    if (areaWidth <= 0 || areaHeight <= 0 || gutterWidth < 0 || headerHeight < 0) return null
    if (areaHeight <= headerHeight) return null
    if (!splitTreeUsesCanvas(tree, horizontalCanvas, verticalCanvas)) return null
    val leaves = tree.leafIds()
    val focused = focusedTabId?.takeIf { it in leaves } ?: leaves.first()
    val builder =
        CanvasLayoutBuilder(
            rootArea = SplitPaneBounds(areaLeft, areaTop, areaWidth, areaHeight),
            gutterWidth = gutterWidth,
            headerHeight = headerHeight,
            minSize = minPaneMainSizePx.coerceAtLeast(0),
            tree = tree,
            focusedTabId = focused,
            horizontalCanvas = horizontalCanvas,
            verticalCanvas = verticalCanvas,
        )
    return builder.build()
}

private fun splitTreeUsesCanvas(
    node: SplitNode,
    horizontalCanvas: Boolean,
    verticalCanvas: Boolean,
): Boolean =
    when (node) {
        is SplitNode.Pane -> false
        is SplitNode.Branch ->
            (if (node.orientation == SplitOrientation.Horizontal) horizontalCanvas else verticalCanvas) ||
                splitTreeUsesCanvas(node.first, horizontalCanvas, verticalCanvas) ||
                splitTreeUsesCanvas(node.second, horizontalCanvas, verticalCanvas)
    }

private fun SplitPaneBounds.translated(translation: SplitCanvasTranslation): SplitPaneBounds =
    SplitPaneBounds(left + translation.dx.roundToInt(), top + translation.dy.roundToInt(), width, height)

private fun translateGeometry(
    geometry: SplitPaneGeometry,
    translation: SplitCanvasTranslation,
): SplitPaneGeometry =
    SplitPaneGeometry(
        card = geometry.card.translated(translation),
        header = geometry.header.translated(translation),
        page = geometry.page.translated(translation),
    )

private class CanvasLayoutBuilder(
    private val rootArea: SplitPaneBounds,
    private val gutterWidth: Int,
    private val headerHeight: Int,
    private val minSize: Int,
    private val tree: SplitNode,
    private val focusedTabId: String,
    private val horizontalCanvas: Boolean,
    private val verticalCanvas: Boolean,
) {
    private val leaves = tree.leafIds()
    private val leafIndices = leaves.withIndex().associate { it.value to it.index }
    private val basePanes = ArrayList<SplitPaneGeometry>()
    private val branches = ArrayList<SplitBranchGeometry>()
    private val translations = LinkedHashMap<String, SplitCanvasTranslation>()
    private val slivers = ArrayList<SplitCanvasSliver>()

    fun build(): SplitCanvasLayout? {
        if (!layoutNode(tree, rootArea, emptyList(), SplitCanvasTranslation.Zero, occluded = false)) return null
        if (basePanes.size != leaves.size) return null
        val finalPanes =
            basePanes.mapIndexed { index, geometry ->
                translateGeometry(geometry, translations[leaves[index]] ?: SplitCanvasTranslation.Zero)
            }
        val sortedBranches = branches.sortedWith(compareBy<SplitBranchGeometry>({ it.path.size }, { it.path.toString() }))
        val totalPaneArea = finalPanes.sumOf { it.card.width.toLong() * it.card.height.toLong() }
        val effectiveRatios =
            if (totalPaneArea > 0L) {
                buildList {
                    var cumulative = 0L
                    finalPanes.dropLast(1).forEach { pane ->
                        cumulative += pane.card.width.toLong() * pane.card.height.toLong()
                        add((cumulative.toFloat() / totalPaneArea.toFloat()).coerceIn(0f, 1f))
                    }
                }
            } else {
                tree.linearRatios()
            }
        val layout =
            SplitLayout(
                orientation = tree.rootOrientation(),
                area = rootArea,
                panes = finalPanes,
                gutters = sortedBranches.map { it.gutter },
                ratios = effectiveRatios,
                tree = tree,
                branches = sortedBranches,
                gutterWidth = gutterWidth,
                headerHeight = headerHeight,
                canvas = true,
            )
        return SplitCanvasLayout(
            tree = tree,
            basePanes = basePanes.toList(),
            layout = layout,
            translations = translations.toMap(),
            slivers = slivers.toList(),
            focusedTabId = focusedTabId,
        )
    }

    private fun layoutNode(
        node: SplitNode,
        bounds: SplitPaneBounds,
        path: List<Int>,
        ancestor: SplitCanvasTranslation,
        occluded: Boolean,
    ): Boolean =
        when (node) {
            is SplitNode.Pane -> {
                if (bounds.width <= 0 || bounds.height <= headerHeight) {
                    false
                } else {
                    val header = SplitPaneBounds(bounds.left, bounds.top, bounds.width, headerHeight)
                    val page = SplitPaneBounds(bounds.left, bounds.top + headerHeight, bounds.width, bounds.height - headerHeight)
                    if (page.height <= 0) {
                        false
                    } else {
                        basePanes += SplitPaneGeometry(card = bounds, header = header, page = page)
                        translations[node.tabId] = ancestor
                        true
                    }
                }
            }
            is SplitNode.Branch -> {
                val (items, boundaries) = flattenSplitBranch(node, path)
                if (items.isEmpty()) {
                    false
                } else {
                    val canvas =
                        if (node.orientation == SplitOrientation.Horizontal) horizontalCanvas else verticalCanvas
                    if (canvas) {
                        layoutCanvasBranch(node, bounds, ancestor, items, boundaries, occluded)
                    } else {
                        layoutStaticBranch(node, bounds, ancestor, items, boundaries, occluded)
                    }
                }
            }
        }

    private fun layoutStaticBranch(
        node: SplitNode.Branch,
        bounds: SplitPaneBounds,
        ancestor: SplitCanvasTranslation,
        items: List<FlatSplitItem>,
        boundaries: List<FlatSplitBoundary>,
        occluded: Boolean,
    ): Boolean {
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
            if (canClamp) clampSharesToMinimums(shares, minimums.map { it.toFloat() / usable }) else shares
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
        for (boundary in boundaries) {
            val start = itemRegions[boundary.startIndex].translated(ancestor)
            val end = itemRegions[boundary.endIndex].translated(ancestor)
            val region =
                if (horizontal) {
                    SplitPaneBounds(start.left, bounds.top + ancestor.dy.roundToInt(), end.left + end.width - start.left, bounds.height)
                } else {
                    SplitPaneBounds(bounds.left + ancestor.dx.roundToInt(), start.top, bounds.width, end.top + end.height - start.top)
                }
            val localIndex = boundary.boundaryIndex - boundary.startIndex
            val gutterCount = (boundary.endIndex - boundary.startIndex).coerceAtLeast(1)
            val touchesStart =
                if (boundary.orientation == SplitOrientation.Horizontal) {
                    region.left == rootArea.left && localIndex == 0
                } else {
                    region.top == rootArea.top && localIndex == 0
                }
            val touchesEnd =
                if (boundary.orientation == SplitOrientation.Horizontal) {
                    region.left + region.width == rootArea.left + rootArea.width && localIndex == gutterCount - 1
                } else {
                    region.top + region.height == rootArea.top + rootArea.height && localIndex == gutterCount - 1
                }
            branches +=
                SplitBranchGeometry(
                    path = boundary.path,
                    orientation = boundary.orientation,
                    region = region,
                    gutter = localGutters[boundary.boundaryIndex].translated(ancestor),
                    weight = boundary.weight,
                    localBoundaryIndex = localIndex,
                    gutterCount = gutterCount,
                    outerStart = touchesStart,
                    outerEnd = touchesEnd,
                    anchorTabId = branchAnchorTabId(items),
                )
        }
        for (index in items.indices) {
            if (!layoutNode(items[index].node, itemRegions[index], items[index].path, ancestor, occluded)) return false
        }
        return true
    }

    private fun layoutCanvasBranch(
        node: SplitNode.Branch,
        bounds: SplitPaneBounds,
        ancestor: SplitCanvasTranslation,
        items: List<FlatSplitItem>,
        boundaries: List<FlatSplitBoundary>,
        occluded: Boolean,
    ): Boolean {
        val horizontal = node.orientation == SplitOrientation.Horizontal
        val mainExtent = if (horizontal) bounds.width else bounds.height
        val crossExtent = if (horizontal) bounds.height else bounds.width
        if (crossExtent <= headerHeight) return false
        val itemCount = items.size
        if (itemCount < 2) return false
        val extent = (mainExtent * splitCanvasFocusedFraction(itemCount)).roundToInt()
        if (extent <= 0 || extent > mainExtent) return false
        if (!horizontal && extent <= headerHeight) return false
        val focusedInBranch = focusedTabId in node.leafIds()
        val focusIndex =
            if (focusedInBranch) {
                items.indexOfFirst { focusedTabId in it.node.leafIds() }.coerceAtLeast(0)
            } else {
                0
            }
        val peekTotal = mainExtent - extent
        val startPeek =
            when {
                focusIndex <= 0 -> 0
                focusIndex >= itemCount - 1 -> peekTotal
                else -> peekTotal / 2
            }
        val ownAxis = startPeek - focusIndex * extent
        val ownTranslation =
            if (horizontal) SplitCanvasTranslation(ownAxis.toFloat(), 0f) else SplitCanvasTranslation(0f, ownAxis.toFloat())
        val childTranslation =
            SplitCanvasTranslation(ancestor.dx + ownTranslation.dx, ancestor.dy + ownTranslation.dy)
        val startPosition = if (horizontal) bounds.left else bounds.top
        val itemRegions = ArrayList<SplitPaneBounds>(itemCount)
        for (index in 0 until itemCount) {
            val start = startPosition + index * extent
            val region =
                if (horizontal) {
                    SplitPaneBounds(start, bounds.top, extent, bounds.height)
                } else {
                    SplitPaneBounds(bounds.left, start, bounds.width, extent)
                }
            itemRegions += region
        }
        val finalBranchRegion = bounds.translated(ancestor)
        val finalItemRegions = itemRegions.map { it.translated(childTranslation) }
        val localGutters = ArrayList<SplitPaneBounds>(itemCount - 1)
        for (index in 0 until itemCount - 1) {
            val seam =
                if (horizontal) {
                    finalItemRegions[index].left + finalItemRegions[index].width
                } else {
                    finalItemRegions[index].top + finalItemRegions[index].height
                }
            localGutters +=
                if (horizontal) {
                    SplitPaneBounds(
                        left = seam - gutterWidth / 2,
                        top = finalBranchRegion.top,
                        width = gutterWidth,
                        height = finalBranchRegion.height,
                    )
                } else {
                    SplitPaneBounds(
                        left = finalBranchRegion.left,
                        top = seam - gutterWidth / 2,
                        width = finalBranchRegion.width,
                        height = gutterWidth,
                    )
                }
        }
        for (boundary in boundaries) {
            val localIndex = boundary.boundaryIndex - boundary.startIndex
            val gutterCount = (boundary.endIndex - boundary.startIndex).coerceAtLeast(1)
            val touchesStart =
                if (boundary.orientation == SplitOrientation.Horizontal) {
                    finalBranchRegion.left == rootArea.left && localIndex == 0
                } else {
                    finalBranchRegion.top == rootArea.top && localIndex == 0
                }
            val touchesEnd =
                if (boundary.orientation == SplitOrientation.Horizontal) {
                    finalBranchRegion.left + finalBranchRegion.width == rootArea.left + rootArea.width &&
                        localIndex == gutterCount - 1
                } else {
                    finalBranchRegion.top + finalBranchRegion.height == rootArea.top + rootArea.height &&
                        localIndex == gutterCount - 1
                }
            branches +=
                SplitBranchGeometry(
                    path = boundary.path,
                    orientation = boundary.orientation,
                    region = finalBranchRegion,
                    gutter = localGutters[boundary.boundaryIndex],
                    weight = boundary.weight,
                    localBoundaryIndex = localIndex,
                    gutterCount = gutterCount,
                    outerStart = touchesStart,
                    outerEnd = touchesEnd,
                    canvas = true,
                    canvasSliverEdge = if (focusIndex > localIndex) SplitDividerEdge.Left else SplitDividerEdge.Right,
                    anchorTabId = branchAnchorTabId(items),
                )
        }
        if (!occluded) {
            val rightPeek = peekTotal - startPeek
            if (focusIndex > 0 && startPeek > 0) {
                addSliver(
                    bounds =
                        if (horizontal) {
                            SplitPaneBounds(finalBranchRegion.left, finalBranchRegion.top, startPeek, finalBranchRegion.height)
                        } else {
                            SplitPaneBounds(finalBranchRegion.left, finalBranchRegion.top, finalBranchRegion.width, startPeek)
                        },
                    edge = if (horizontal) SplitCanvasSliverEdge.Left else SplitCanvasSliverEdge.Top,
                    targetItem = items[focusIndex - 1],
                )
            }
            if (focusIndex < itemCount - 1 && rightPeek > 0) {
                addSliver(
                    bounds =
                        if (horizontal) {
                            SplitPaneBounds(
                                finalBranchRegion.left + finalBranchRegion.width - rightPeek,
                                finalBranchRegion.top,
                                rightPeek,
                                finalBranchRegion.height,
                            )
                        } else {
                            SplitPaneBounds(
                                finalBranchRegion.left,
                                finalBranchRegion.top + finalBranchRegion.height - rightPeek,
                                finalBranchRegion.width,
                                rightPeek,
                            )
                        },
                    edge = if (horizontal) SplitCanvasSliverEdge.Right else SplitCanvasSliverEdge.Bottom,
                    targetItem = items[focusIndex + 1],
                )
            }
        }
        for (index in items.indices) {
            val childOccluded = occluded || index != focusIndex
            if (!layoutNode(items[index].node, itemRegions[index], items[index].path, childTranslation, childOccluded)) return false
        }
        return true
    }

    private fun branchAnchorTabId(items: List<FlatSplitItem>): String? =
        items.firstNotNullOfOrNull { (it.node as? SplitNode.Pane)?.tabId }
            ?: items.firstOrNull()?.node?.leafIds()?.firstOrNull()

    private fun addSliver(
        bounds: SplitPaneBounds,
        edge: SplitCanvasSliverEdge,
        targetItem: FlatSplitItem,
    ) {
        val targetTabId = targetItem.node.leafIds().firstOrNull() ?: return
        val targetPaneIndex = leafIndices[targetTabId] ?: return
        if (bounds.width <= 0 || bounds.height <= 0) return
        slivers += SplitCanvasSliver(bounds = bounds, targetTabId = targetTabId, targetPaneIndex = targetPaneIndex, edge = edge)
    }
}

/**
 * The divider drag geometry for a canvas layout: the handle sits on the visible seam beside its
 * sliver. Dragging it outward toward that screen edge (half the seam's distance to the edge) arms
 * the normal edge action with the edge haptic and releases into dissolve/Edge Pane to detach;
 * dragging inward maps the stored ratio so the logical split still resizes and persists.
 */
internal fun splitCanvasDividerDragGeometryFor(
    group: SplitGroup,
    layout: SplitLayout,
    boundaryIndex: Int,
    dividerThickness: Int,
    minSizePx: Int,
): SplitDividerDragGeometry? {
    val branch = layout.branches.getOrNull(boundaryIndex) ?: return null
    if (!branch.canvas) return null
    if (group.tree.isFlatLinear()) {
        val vertical = group.orientation == SplitOrientation.Vertical
        val mainStart = if (vertical) layout.area.top else layout.area.left
        val mainLength = if (vertical) layout.area.height else layout.area.width
        val mainEnd = mainStart + mainLength
        val boundaryCount = (group.paneIds.size - 1).coerceAtLeast(1)
        val ratios = group.ratios
        val usable = mainLength - boundaryCount * dividerThickness
        if (usable <= 0) return null
        val seamCentre =
            if (vertical) {
                branch.gutter.top + branch.gutter.height / 2f
            } else {
                branch.gutter.left + branch.gutter.width / 2f
            }
        val canvasEdge = if (seamCentre <= mainStart + mainLength / 2f) SplitDividerEdge.Left else SplitDividerEdge.Right
        val edgeDistance =
            if (canvasEdge == SplitDividerEdge.Left) seamCentre - mainStart else mainEnd - seamCentre
        return SplitDividerDragGeometry(
            areaWidth = mainLength,
            gutterWidth = dividerThickness,
            centreX = seamCentre,
            areaStart = mainStart,
            boundaryIndex = boundaryIndex,
            boundaryCount = boundaryCount,
            ratios = ratios,
            minPaneMainSize = minSizePx,
            vertical = vertical,
            outerStartAllowed = boundaryIndex == 0,
            outerEndAllowed = boundaryIndex == boundaryCount - 1,
            canvasEdge = canvasEdge,
            canvasEdgeDistancePx = edgeDistance,
            canvasBaseRatio = ratios.getOrNull(boundaryIndex) ?: 0.5f,
            canvasResizeSpanPx = usable.toFloat(),
        )
    }
    val vertical = branch.orientation == SplitOrientation.Vertical
    val mainStart = if (vertical) branch.region.top else branch.region.left
    val mainLength = if (vertical) branch.region.height else branch.region.width
    val mainEnd = mainStart + mainLength
    val branchNode = group.tree.branchAt(branch.path) ?: return null
    val usable = mainLength - branch.gutterCount * dividerThickness
    if (usable <= 0) return null
    val seamCentre =
        if (vertical) {
            branch.gutter.top + branch.gutter.height / 2f
        } else {
            branch.gutter.left + branch.gutter.width / 2f
        }
    val canvasEdge = if (seamCentre <= mainStart + mainLength / 2f) SplitDividerEdge.Left else SplitDividerEdge.Right
    val edgeDistance =
        if (canvasEdge == SplitDividerEdge.Left) seamCentre - mainStart else mainEnd - seamCentre
    val minFirst = minLeafBudgetAlong(branchNode.first, branch.orientation, minSizePx)
    val minSecond = minLeafBudgetAlong(branchNode.second, branch.orientation, minSizePx)
    val canClamp = minSizePx > 0 && minFirst.toLong() + minSecond.toLong() <= usable.toLong()
    return SplitDividerDragGeometry(
        areaWidth = mainLength,
        gutterWidth = dividerThickness,
        centreX = seamCentre,
        areaStart = mainStart,
        boundaryIndex = branch.localBoundaryIndex,
        boundaryCount = branch.gutterCount,
        ratios = group.ratios,
        minPaneMainSize = 0,
        vertical = vertical,
        customLowFraction = if (canClamp) minFirst.toFloat() / usable else null,
        customHighFraction = if (canClamp) minSecond.toFloat() / usable else null,
        outerStartAllowed = branch.outerStart,
        outerEndAllowed = branch.outerEnd,
        canvasEdge = canvasEdge,
        canvasEdgeDistancePx = edgeDistance,
        canvasBaseRatio = branchNode.weight,
        canvasResizeSpanPx = usable.toFloat(),
    )
}

/** The slider's spring curve at [seconds]: starts at 0, overshoots a little, settles at 1. */
fun splitCanvasSpringProgress(seconds: Float): Float {
    if (seconds <= 0f) return 0f
    val damping = SPLIT_CANVAS_SPRING_DAMPING
    val omega = SPLIT_CANVAS_SPRING_OMEGA
    val under = sqrt(1f - damping * damping)
    val dampedOmega = omega * under
    val envelope = exp(-damping * omega * seconds)
    return 1f - envelope * (cos(dampedOmega * seconds) + damping / under * sin(dampedOmega * seconds))
}

/** ValueAnimator interpolator for the focus slide's spring. */
class SplitCanvasSpringInterpolator : TimeInterpolator {
    override fun getInterpolation(input: Float): Float {
        if (input <= 0f) return 0f
        if (input >= 1f) return 1f
        return splitCanvasSpringProgress(input * (SPLIT_CANVAS_SPRING_DURATION_MS / 1000f))
    }
}

/** How far a sliver drag of [dragDeltaPx] along its axis pulls the canvas toward the parked pane (0..1). */
fun splitCanvasPreviewFraction(
    sliver: SplitCanvasSliver,
    dragDeltaPx: Float,
    paneExtentPx: Float,
): Float {
    if (paneExtentPx <= 0f) return 0f
    val toward =
        when (sliver.edge) {
            SplitCanvasSliverEdge.Left, SplitCanvasSliverEdge.Top -> dragDeltaPx
            SplitCanvasSliverEdge.Right, SplitCanvasSliverEdge.Bottom -> -dragDeltaPx
        }
    return (toward / paneExtentPx).coerceIn(0f, 1f)
}

/** Whether releasing a sliver drag at [fraction] switches focus to the parked pane. */
fun splitCanvasDragCommits(fraction: Float): Boolean = fraction >= SPLIT_CANVAS_DRAG_SWITCH_FRACTION

/** Interpolates every pane's translation between [from] and [to] by [fraction] (may exceed 1 for a spring overshoot). */
fun splitCanvasLerpTranslations(
    from: Map<String, SplitCanvasTranslation>,
    to: Map<String, SplitCanvasTranslation>,
    fraction: Float,
): Map<String, SplitCanvasTranslation> {
    val keys = LinkedHashSet<String>().apply {
        addAll(from.keys)
        addAll(to.keys)
    }
    return keys.associateWith { key ->
        val start = from[key] ?: SplitCanvasTranslation.Zero
        val end = to[key] ?: SplitCanvasTranslation.Zero
        SplitCanvasTranslation(
            dx = start.dx + (end.dx - start.dx) * fraction,
            dy = start.dy + (end.dy - start.dy) * fraction,
        )
    }
}

/**
 * The translation offset that moves an overlay placed at the target canvas geometry (a divider
 * handle anchored to [anchorTabId], a crash cover or a sliver over the pane's tab) back onto the
 * currently animated or sliver-drag-previewed strip: current translation minus target translation.
 */
fun splitCanvasOverlayTranslation(
    anchorTabId: String?,
    current: Map<String, SplitCanvasTranslation>,
    target: Map<String, SplitCanvasTranslation>,
): SplitCanvasTranslation {
    if (anchorTabId == null) return SplitCanvasTranslation.Zero
    val now = current[anchorTabId] ?: SplitCanvasTranslation.Zero
    val end = target[anchorTabId] ?: SplitCanvasTranslation.Zero
    return SplitCanvasTranslation(dx = now.dx - end.dx, dy = now.dy - end.dy)
}


