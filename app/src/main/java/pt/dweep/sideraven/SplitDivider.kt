/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** Ratio thresholds: releasing at or beyond them dissolves the split; the drag range is wider. */
const val SPLIT_DIVIDER_MIN_RATIO = 0.15f
const val SPLIT_DIVIDER_MAX_RATIO = 0.85f
const val SPLIT_DIVIDER_DRAG_MIN_RATIO = 0.12f
const val SPLIT_DIVIDER_DRAG_MAX_RATIO = 0.88f

/** How far the TalkBack resize actions move the divider each step. */
const val SPLIT_DIVIDER_RESIZE_STEP = 0.05f

/** How far a drag moves the ratio between light drag ticks (about every 5%). */
const val SPLIT_DIVIDER_DRAG_TICK_STEP = 0.05f

/** The divider handle's invisible touch target (at least 44 dp square, centred on the gutter). */
const val SPLIT_DIVIDER_HANDLE_TOUCH_DP = 48f

/** Canvas split handle active target (ticket 47): 72 dp along the seam and 64 dp across it. */
const val SPLIT_DIVIDER_CANVAS_HANDLE_ALONG_DP = 72f
const val SPLIT_DIVIDER_CANVAS_HANDLE_ACROSS_DP = 64f

/** Sliver-side share of the canvas handle's across target: includes the grabber and taps just over the seam. */
const val SPLIT_DIVIDER_CANVAS_HANDLE_SLIVER_SIDE_DP = 8f

/** Focused-pane-side share of the canvas handle's across target (56 dp of the 64 dp across). */
const val SPLIT_DIVIDER_CANVAS_HANDLE_FOCUSED_SIDE_DP =
    SPLIT_DIVIDER_CANVAS_HANDLE_ACROSS_DP - SPLIT_DIVIDER_CANVAS_HANDLE_SLIVER_SIDE_DP

/** The visible grabber pill drawn inside the handle: a slim vertical pill aligned with the gutter. */
const val SPLIT_DIVIDER_HANDLE_GRABBER_WIDTH_DP = 5f
const val SPLIT_DIVIDER_HANDLE_GRABBER_HEIGHT_DP = 20f

/** Which edge of the split the divider is dissolved against. */
enum class SplitDividerEdge { Left, Right }

/** The TalkBack resize moves, left and right in [SPLIT_DIVIDER_RESIZE_STEP] steps. */
enum class SplitDividerResizeDirection { Left, Right }

/** What the divider handle's menu offers. Add pane appears while fewer than three panes exist; Canvas split appears for tablet left/right branches and every top/down branch. */
enum class SplitDividerMenuAction { Expand, Close, Adjust, AddPane, CanvasSplit }

/** How the divider handle's menu lays out its actions: a vertical pill for a left/right split, a horizontal row for a top/down split. */
enum class SplitDividerMenuLayout { Vertical, Horizontal }

/** Where the divider menu pill sits in screen pixels. */
data class SplitDividerMenuPlacement(
    val x: Int,
    val y: Int,
)

/** What a chosen divider menu action does to the current group. */
sealed interface SplitDividerMenuCommand {
    /** Un-split keeping all tabs open; the focused tab fills the screen. */
    data object Dissolve : SplitDividerMenuCommand

    /** Close the focused pane's tab through the host's remove-tab path. */
    data class CloseTab(val tabId: String) : SplitDividerMenuCommand

    /** Open the four-zone snap overlay for the focused pane. */
    data object Adjust : SplitDividerMenuCommand

    /** Let the user pick a same-Space tab and add it as the third pane. */
    data object AddPane : SplitDividerMenuCommand

    /** Turn Canvas split on or off for the branch's [orientation] (the new state). */
    data class ToggleCanvas(val orientation: SplitOrientation, val enabled: Boolean) : SplitDividerMenuCommand

    /** Nothing to do (no focused pane, no group, or an action unavailable at this pane count). */
    data object None : SplitDividerMenuCommand
}

/** What releasing the handle does: settle at a ratio, or dissolve the split at an edge. */
sealed interface SplitDividerRelease {
    data class Settle(val ratio: Float) : SplitDividerRelease

    data object Dissolve : SplitDividerRelease
}

/**
 * The per-drag change: the clamped live ratio, an edge only on the move that enters that dissolve
 * zone (the stronger end tick), and whether the movement crossed a light drag tick step.
 */
data class SplitDividerDragUpdate(
    val ratio: Float,
    val enteredEdge: SplitDividerEdge? = null,
    val tick: Boolean = false,
)

/**
 * Where the handle was and how wide the split area and gutter are, captured when the drag
 * starts. [areaWidth] is the split area's main-axis length (width in a row, height in a column),
 * [areaStart] its main-axis start (left or top), and [centreX] the handle centre along that axis.
 * The defaults describe the original two-pane horizontal split.
 */
data class SplitDividerDragGeometry(
    val areaWidth: Int,
    val gutterWidth: Int,
    val centreX: Float,
    val areaStart: Int = 0,
    val boundaryIndex: Int = 0,
    val boundaryCount: Int = 1,
    val ratios: List<Float> = listOf(0.5f),
    val minPaneMainSize: Int = 0,
    val vertical: Boolean = false,
    val customLowFraction: Float? = null,
    val customHighFraction: Float? = null,
    val outerStartAllowed: Boolean? = null,
    val outerEndAllowed: Boolean? = null,
    /** Canvas split: the outer edge the seam sits beside, whose outward drag dissolves or detaches the edge pane. */
    val canvasEdge: SplitDividerEdge? = null,
    val canvasEdgeDistancePx: Float = 0f,
    val canvasBaseRatio: Float = 0.5f,
    val canvasResizeSpanPx: Float = 0f,
)

/**
 * The drag geometry for boundary [boundaryIndex] of [group]'s laid-out [layout]: flat linear runs
 * use full-split cumulative ratios with outer edges only at the first/last boundary, while nested
 * branches use their own region and safe min-budget bounds (null custom bounds when the minimums
 * cannot be met so legacy safe drag bounds apply).
 */
internal fun splitDividerDragGeometryFor(
    group: SplitGroup,
    layout: SplitLayout,
    boundaryIndex: Int,
    dividerThickness: Int,
    minSizePx: Int,
): SplitDividerDragGeometry? {
    val branch = layout.branches.getOrNull(boundaryIndex) ?: return null
    if (layout.canvas && branch.canvas) {
        return splitCanvasDividerDragGeometryFor(group, layout, boundaryIndex, dividerThickness, minSizePx)
    }
    if (group.tree.isFlatLinear()) {
        val vertical = group.orientation == SplitOrientation.Vertical
        val mainStart = if (vertical) layout.area.top else layout.area.left
        val mainLength = if (vertical) layout.area.height else layout.area.width
        val centre =
            if (vertical) {
                branch.gutter.top + branch.gutter.height / 2f
            } else {
                branch.gutter.left + branch.gutter.width / 2f
            }
        val boundaryCount = (group.paneIds.size - 1).coerceAtLeast(1)
        return SplitDividerDragGeometry(
            areaWidth = mainLength,
            gutterWidth = dividerThickness,
            centreX = centre,
            areaStart = mainStart,
            boundaryIndex = boundaryIndex,
            boundaryCount = boundaryCount,
            ratios = group.ratios,
            minPaneMainSize = minSizePx,
            vertical = vertical,
            outerStartAllowed = boundaryIndex == 0,
            outerEndAllowed = boundaryIndex == boundaryCount - 1,
        )
    }
    val vertical = branch.orientation == SplitOrientation.Vertical
    val mainStart = if (vertical) branch.region.top else branch.region.left
    val mainLength = if (vertical) branch.region.height else branch.region.width
    val centre =
        if (vertical) {
            branch.gutter.top + branch.gutter.height / 2f
        } else {
            branch.gutter.left + branch.gutter.width / 2f
        }
    val usable = mainLength - branch.gutterCount * dividerThickness
    val branchNode = group.tree.branchAt(branch.path) ?: return null
    val minFirst = minLeafBudgetAlong(branchNode.first, branch.orientation, minSizePx)
    val minSecond = minLeafBudgetAlong(branchNode.second, branch.orientation, minSizePx)
    val canClamp = minSizePx > 0 && usable > 0 && minFirst.toLong() + minSecond.toLong() <= usable.toLong()
    return SplitDividerDragGeometry(
        areaWidth = mainLength,
        gutterWidth = dividerThickness,
        centreX = centre,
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
    )
}

/** How the handle's touch is classified: waiting, dragged past touch slop, or held for long press. */
enum class SplitDividerPressState { Idle, Pressed, Dragging, LongPressed }

/** The haptic ticks the divider uses: light drag ticks, the edge dissolve threshold, and the long-press menu open. */
enum class SplitDividerHaptic { DragTick, EdgeThreshold, LongPress }

/**
 * The handle menu layout for a branch with [branchOrientation]: a left/right (horizontal) split has
 * a vertical seam and keeps the vertical pill; a top/down (vertical) split has a horizontal seam
 * and uses a horizontal row of icons left-to-right.
 */
fun splitDividerMenuLayout(branchOrientation: SplitOrientation): SplitDividerMenuLayout =
    if (branchOrientation == SplitOrientation.Vertical) {
        SplitDividerMenuLayout.Horizontal
    } else {
        SplitDividerMenuLayout.Vertical
    }

/**
 * The menu entries in order for a group with [paneCount] panes: Expand, Close and Adjust always;
 * Add pane while fewer than three panes exist (phones get the full three-pane suite); the Canvas
 * split toggle on tablets for left/right branches and on every device for top/down branches
 * (phones keep left/right canvas always on, so there is nothing to toggle there).
 */
fun splitDividerMenuItems(
    paneCount: Int = 2,
    phone: Boolean = false,
    branchOrientation: SplitOrientation = SplitOrientation.Horizontal,
): List<SplitDividerMenuAction> =
    buildList {
        add(SplitDividerMenuAction.Expand)
        add(SplitDividerMenuAction.Close)
        add(SplitDividerMenuAction.Adjust)
        if (paneCount < splitMaxPanes(phone)) {
            add(SplitDividerMenuAction.AddPane)
        }
        if (branchOrientation == SplitOrientation.Vertical || !phone) {
            add(SplitDividerMenuAction.CanvasSplit)
        }
    }

/** Maps a chosen menu [action] to the command for the group's [paneIds] and focused [selectedTabId]. */
fun splitDividerMenuCommand(
    action: SplitDividerMenuAction,
    paneIds: List<String>,
    selectedTabId: String?,
    phone: Boolean = false,
    branchOrientation: SplitOrientation = SplitOrientation.Horizontal,
    canvasOn: Boolean = false,
): SplitDividerMenuCommand =
    when (action) {
        SplitDividerMenuAction.Expand -> SplitDividerMenuCommand.Dissolve
        SplitDividerMenuAction.Close ->
            if (selectedTabId != null && selectedTabId in paneIds) {
                SplitDividerMenuCommand.CloseTab(selectedTabId)
            } else {
                SplitDividerMenuCommand.None
            }
        SplitDividerMenuAction.Adjust ->
            if (paneIds.size in 2..splitMaxPanes(phone) && selectedTabId != null && selectedTabId in paneIds) {
                SplitDividerMenuCommand.Adjust
            } else {
                SplitDividerMenuCommand.None
            }
        SplitDividerMenuAction.AddPane ->
            if (paneIds.size in 2 until splitMaxPanes(phone)) SplitDividerMenuCommand.AddPane else SplitDividerMenuCommand.None
        SplitDividerMenuAction.CanvasSplit ->
            if (branchOrientation == SplitOrientation.Vertical || !phone) {
                SplitDividerMenuCommand.ToggleCanvas(branchOrientation, !canvasOn)
            } else {
                SplitDividerMenuCommand.None
            }
    }

/**
 * Positions the divider menu pill centred on the handle, below it when there is room and above it
 * otherwise, clamped fully inside the visible window frame [frameLeft]..[frameRight] /
 * [frameTop]..[frameBottom] so a wide horizontal menu never clips past an edge or the seam.
 */
fun splitDividerMenuPlacement(
    anchorLeft: Int,
    anchorTop: Int,
    anchorWidth: Int,
    anchorHeight: Int,
    menuWidth: Int,
    menuHeight: Int,
    frameLeft: Int,
    frameTop: Int,
    frameRight: Int,
    frameBottom: Int,
    marginPx: Int,
    gapPx: Int = 0,
): SplitDividerMenuPlacement {
    val minX = frameLeft + marginPx
    val maxX = (frameRight - menuWidth - marginPx).coerceAtLeast(minX)
    val x = (anchorLeft + anchorWidth / 2 - menuWidth / 2).coerceIn(minX, maxX)
    val minY = frameTop + marginPx
    val maxY = (frameBottom - menuHeight - marginPx).coerceAtLeast(minY)
    val below = anchorTop + anchorHeight + gapPx
    val above = anchorTop - gapPx - menuHeight
    val y =
        when {
            below + menuHeight <= frameBottom - marginPx -> below
            above >= minY -> above
            else -> maxY
        }.coerceIn(minY, maxY)
    return SplitDividerMenuPlacement(x = x, y = y)
}

/**
 * The valid cumulative-ratio range for dragging boundary [boundaryIndex] in a group with [ratios]
 * while every pane keeps at least [minFraction] of the usable main axis. The boundaries on either
 * side stay fixed, so only the two adjacent panes change size.
 */
fun splitBoundaryRatioBounds(
    ratios: List<Float>,
    boundaryIndex: Int,
    minFraction: Float,
): ClosedFloatingPointRange<Float> {
    val paneCount = ratios.size + 1
    if (paneCount !in 2..SPLIT_MAX_PANES || boundaryIndex !in ratios.indices) return 0.5f..0.5f
    val normalized = normalizeSplitRatios(ratios, paneCount)
    val previous = if (boundaryIndex > 0) normalized[boundaryIndex - 1] else 0f
    val next = if (boundaryIndex + 1 < normalized.size) normalized[boundaryIndex + 1] else 1f
    val gap = minFraction.coerceAtLeast(0f).coerceAtMost(0.5f)
    val low = (previous + gap).coerceAtLeast(0.0001f)
    val high = (next - gap).coerceAtMost(0.9999f)
    return if (low <= high) low..high else (low + high) / 2f..(low + high) / 2f
}

/**
 * The split ratio for a divider whose gutter centre is at [x] in the split area: the ratio applies
 * to the area minus the gutter, as [splitPaneLayout] lays it out.
 */
fun splitDividerRatio(
    x: Float,
    areaWidth: Int,
    gutterWidth: Int,
): Float {
    val usable = areaWidth - gutterWidth
    if (usable <= 0) return 0.5f
    val ratio = (x - gutterWidth / 2f) / usable
    return if (ratio.isFinite()) ratio else 0.5f
}

/** The live ratio while dragging, clamped to the wider drag range so the edge zone stays reachable. */
fun splitDividerDragRatio(
    x: Float,
    areaWidth: Int,
    gutterWidth: Int,
): Float = splitDividerRatio(x, areaWidth, gutterWidth).coerceIn(SPLIT_DIVIDER_DRAG_MIN_RATIO, SPLIT_DIVIDER_DRAG_MAX_RATIO)

/** Which dissolve edge [ratio] is in, or null while it stays split. */
fun splitDividerDissolveEdge(ratio: Float): SplitDividerEdge? =
    when {
        ratio <= SPLIT_DIVIDER_MIN_RATIO -> SplitDividerEdge.Left
        ratio >= SPLIT_DIVIDER_MAX_RATIO -> SplitDividerEdge.Right
        else -> null
    }

/** What releasing the handle with its centre at [x] does: dissolve at an edge, or settle in the split range. */
fun splitDividerRelease(
    centreX: Float,
    areaWidth: Int,
    gutterWidth: Int,
): SplitDividerRelease {
    val ratio = splitDividerRatio(centreX, areaWidth, gutterWidth)
    return if (splitDividerDissolveEdge(ratio) != null) {
        SplitDividerRelease.Dissolve
    } else {
        SplitDividerRelease.Settle(ratio.coerceIn(SPLIT_DIVIDER_MIN_RATIO, SPLIT_DIVIDER_MAX_RATIO))
    }
}

/**
 * The ratio after a TalkBack resize action, in [SPLIT_DIVIDER_RESIZE_STEP] steps, kept within the
 * split range (or the explicit boundary [minRatio]..[maxRatio]).
 */
fun splitDividerResizedRatio(
    current: Float,
    direction: SplitDividerResizeDirection,
    minRatio: Float = SPLIT_DIVIDER_MIN_RATIO,
    maxRatio: Float = SPLIT_DIVIDER_MAX_RATIO,
): Float {
    val delta = if (direction == SplitDividerResizeDirection.Left) -SPLIT_DIVIDER_RESIZE_STEP else SPLIT_DIVIDER_RESIZE_STEP
    return (current + delta).coerceIn(minRatio, maxRatio)
}

/**
 * The group's per-boundary ratios after one TalkBack resize step on [boundaryIndex], computed from
 * the persisted [ratios] so sibling boundaries never drift from the rounded effective layout.
 * The moved boundary stays inside its split range and the adjacent panes' min-size bounds.
 */
fun splitDividerResizedRatios(
    ratios: List<Float>,
    boundaryIndex: Int,
    direction: SplitDividerResizeDirection,
    minFraction: Float,
): List<Float>? {
    if (boundaryIndex !in ratios.indices) return null
    val bounds = splitBoundaryRatioBounds(ratios, boundaryIndex, minFraction)
    val lower = maxOf(bounds.start, SPLIT_DIVIDER_MIN_RATIO)
    val upper = minOf(bounds.endInclusive, SPLIT_DIVIDER_MAX_RATIO)
    if (lower > upper) return ratios.toList()
    val next = splitDividerResizedRatio(ratios[boundaryIndex], direction, lower, upper)
    return ratios.toMutableList().also { it[boundaryIndex] = next }
}

/**
 * One handle drag: turns the pointer's centre along the main axis into clamped live ratios,
 * reports the edge once when the drag first enters a dissolve zone (and again only after leaving
 * and re-entering), and resolves the release. Boundary drags with a pane minimum clamp adjacent
 * panes, but the outer edges stay reachable so dragging past the minimum into the edge zone fires
 * the edge haptic and dissolves; releasing back outside the edge zone settles at that minimum.
 */
class SplitDividerDrag(
    private val startCentreX: Float,
    private val areaWidth: Int,
    private val gutterWidth: Int,
    private val areaStart: Int = 0,
    private val boundaryIndex: Int = 0,
    private val boundaryCount: Int = 1,
    private val ratios: List<Float> = listOf(0.5f),
    private val minPaneMainSize: Int = 0,
    private val customLowFraction: Float? = null,
    private val customHighFraction: Float? = null,
    private val outerStartAllowed: Boolean? = null,
    private val outerEndAllowed: Boolean? = null,
    private val canvasEdge: SplitDividerEdge? = null,
    private val canvasEdgeDistancePx: Float = 0f,
    private val canvasBaseRatio: Float = 0.5f,
    private val canvasResizeSpanPx: Float = 0f,
) {
    private val usable = areaWidth - boundaryCount * gutterWidth
    private val canvasThreshold = (canvasEdgeDistancePx * SPLIT_CANVAS_DIVIDER_EDGE_FRACTION).coerceAtLeast(1f)
    private val legacyRange =
        boundaryCount == 1 && minPaneMainSize <= 0 && customLowFraction == null && customHighFraction == null
    private val minFraction =
        if (usable > 0 && minPaneMainSize > 0) minPaneMainSize.toFloat() / usable else 0f
    private val normalBounds: ClosedFloatingPointRange<Float> =
        if (customLowFraction != null || customHighFraction != null) {
            val low = (customLowFraction ?: 0.0001f).coerceIn(0.0001f, 0.9999f)
            val high = (1f - (customHighFraction ?: 0f)).coerceIn(0.0001f, 0.9999f)
            if (low <= high) low..high else ((low + high) / 2f)..((low + high) / 2f)
        } else {
            splitBoundaryRatioBounds(ratios, boundaryIndex, minFraction)
        }
    private val outerLeft = outerStartAllowed ?: (boundaryIndex == 0)
    private val outerRight = outerEndAllowed ?: (boundaryIndex == boundaryCount - 1)
    private val dragBounds: ClosedFloatingPointRange<Float> =
        if (legacyRange) {
            SPLIT_DIVIDER_DRAG_MIN_RATIO..SPLIT_DIVIDER_DRAG_MAX_RATIO
        } else {
            val low = if (outerLeft) minOf(normalBounds.start, SPLIT_DIVIDER_DRAG_MIN_RATIO) else normalBounds.start
            val high = if (outerRight) maxOf(normalBounds.endInclusive, SPLIT_DIVIDER_DRAG_MAX_RATIO) else normalBounds.endInclusive
            low..high
        }
    private var lastEdge: SplitDividerEdge? = null
    private var lastTickRatio =
        if (canvasEdge != null) {
            canvasBaseRatio.coerceIn(normalBounds.start, normalBounds.endInclusive)
        } else {
            dragRatio(startCentreX)
        }

    private fun canvasUsable(): Float = if (canvasResizeSpanPx > 0f) canvasResizeSpanPx else usable.toFloat().coerceAtLeast(1f)

    private fun canvasOutward(centre: Float): Float {
        val delta = centre - startCentreX
        return if (canvasEdge == SplitDividerEdge.Right) delta else -delta
    }

    /**
     * A pure canvas branch keeps its panes at the fixed focused fraction, so dragging its seam
     * inward has no pane resize to preview: it updates the stored logical ratio instead (with the
     * normal 5% drag ticks as confirmation), preserving it for later static layout or resize.
     * Outward motion never moves the ratio; it only arms the edge action toward the sliver's edge.
     */
    private fun canvasRatio(centre: Float): Float {
        val outward = canvasOutward(centre)
        if (outward > 0f) return canvasBaseRatio.coerceIn(normalBounds.start, normalBounds.endInclusive)
        val delta = centre - startCentreX
        return (canvasBaseRatio + delta / canvasUsable()).coerceIn(normalBounds.start, normalBounds.endInclusive)
    }

    private fun rawRatio(centre: Float): Float {
        if (usable <= 0) return 0.5f
        val ratio =
            (centre - areaStart - boundaryIndex * gutterWidth - gutterWidth / 2f) / usable
        return if (ratio.isFinite()) ratio else 0.5f
    }

    private fun dragRatio(centre: Float): Float {
        val raw = rawRatio(centre)
        return raw.coerceIn(dragBounds.start, dragBounds.endInclusive)
    }

    private fun dissolveEdge(ratio: Float): SplitDividerEdge? =
        when (val edge = splitDividerDissolveEdge(ratio)) {
            SplitDividerEdge.Left -> edge.takeIf { outerLeft }
            SplitDividerEdge.Right -> edge.takeIf { outerRight }
            null -> null
        }

    fun update(centreX: Float): SplitDividerDragUpdate {
        val canvas = canvasEdge
        if (canvas != null) {
            val outward = canvasOutward(centreX)
            val edge = if (outward >= canvasThreshold) canvas else null
            val entered = edge?.takeIf { it != lastEdge }
            lastEdge = edge
            val ratio = canvasRatio(centreX)
            val tick =
                if (edge != null || outward > 0f) {
                    false
                } else if (abs(ratio - lastTickRatio) >= SPLIT_DIVIDER_DRAG_TICK_STEP) {
                    lastTickRatio = ratio
                    true
                } else {
                    false
                }
            return SplitDividerDragUpdate(ratio, entered, tick)
        }
        val ratio = dragRatio(centreX)
        val edge = dissolveEdge(ratio)
        val entered = edge?.takeIf { it != lastEdge }
        lastEdge = edge
        val tick =
            if (edge != null) {
                lastTickRatio = ratio
                false
            } else if (abs(ratio - lastTickRatio) >= SPLIT_DIVIDER_DRAG_TICK_STEP) {
                lastTickRatio = ratio
                true
            } else {
                false
            }
        return SplitDividerDragUpdate(ratio, entered, tick)
    }

    fun release(centreX: Float): SplitDividerRelease {
        val canvas = canvasEdge
        if (canvas != null) {
            if (canvasOutward(centreX) >= canvasThreshold) return SplitDividerRelease.Dissolve
            return SplitDividerRelease.Settle(canvasRatio(centreX))
        }
        val ratio = dragRatio(centreX)
        if (dissolveEdge(ratio) != null) return SplitDividerRelease.Dissolve
        val settled =
            if (legacyRange) {
                ratio
            } else {
                ratio.coerceIn(normalBounds.start, normalBounds.endInclusive)
            }
        return SplitDividerRelease.Settle(settled)
    }

    /** The dissolve edge at [centreX] on release, for fast flings with no edge move event. */
    fun releaseEdge(centreX: Float): SplitDividerEdge? {
        val canvas = canvasEdge
        if (canvas != null) return if (canvasOutward(centreX) >= canvasThreshold) canvas else null
        return dissolveEdge(dragRatio(centreX))
    }
}

/**
 * Classifies one handle touch: pressing does nothing, moving past [slop] starts a drag (even after
 * the long-press time has passed, movement wins), and resting still until [longPressTimeout] opens
 * the long press; a long-pressed touch never turns into a drag.
 */
class SplitDividerPressTracker(
    private val slop: Float,
    private val longPressTimeout: Long,
) {
    var state: SplitDividerPressState = SplitDividerPressState.Idle
        private set

    private var downX = 0f
    private var downY = 0f
    private var downTime = 0L

    fun down(
        x: Float,
        y: Float,
        time: Long,
    ): SplitDividerPressState {
        downX = x
        downY = y
        downTime = time
        state = SplitDividerPressState.Pressed
        return state
    }

    fun move(
        x: Float,
        y: Float,
        time: Long,
    ): SplitDividerPressState {
        if (state == SplitDividerPressState.Pressed) {
            state =
                when {
                    abs(x - downX) > slop || abs(y - downY) > slop -> SplitDividerPressState.Dragging
                    time - downTime >= longPressTimeout -> SplitDividerPressState.LongPressed
                    else -> SplitDividerPressState.Pressed
                }
        }
        return state
    }

    fun timeout(time: Long): SplitDividerPressState {
        if (state == SplitDividerPressState.Pressed && time - downTime >= longPressTimeout) {
            state = SplitDividerPressState.LongPressed
        }
        return state
    }

    fun up(): SplitDividerPressState = finish()

    fun cancel(): SplitDividerPressState = finish()

    private fun finish(): SplitDividerPressState {
        val last = state
        state = SplitDividerPressState.Idle
        return last
    }
}

/** The handle's invisible touch target: a square of at least 44 dp centred on the gutter. */
fun splitDividerHandleTouchBounds(
    gutter: SplitPaneBounds,
    density: Float,
): SplitPaneBounds {
    val size = (SPLIT_DIVIDER_HANDLE_TOUCH_DP * density).roundToInt()
    val centreX = gutter.left + gutter.width / 2f
    val centreY = gutter.top + gutter.height / 2f
    return SplitPaneBounds(
        left = (centreX - size / 2f).roundToInt(),
        top = (centreY - size / 2f).roundToInt(),
        width = size,
        height = size,
    )
}

/**
 * Where a divider handle view sits and which part of it owns touches. Non-canvas handles keep the
 * centred 48 dp square. Canvas handles use the larger active target: 72 dp along the seam and
 * 64 dp across it (56 dp on the focused-pane side plus 8 dp of sliver-side tolerance), so the seam
 * is reliably grabbable while most of the sliver stays free for sliver taps and pans.
 * [seamOffsetPx] is the seam's offset along the main axis inside [bounds].
 */
data class SplitDividerHandlePlacement(
    val bounds: SplitPaneBounds,
    val activeBounds: SplitPaneBounds,
    val seamOffsetPx: Float,
    val canvasSliverEdge: SplitDividerEdge? = null,
)

/**
 * Places the handle around [gutter]'s seam. Non-canvas handles keep the centred square touch
 * target; a canvas handle uses the larger 72 x 64 dp active target balanced around
 * [canvasSliverEdge]'s seam while leaving the rest of the sliver to sliver taps and drags.
 */
fun splitDividerHandlePlacement(
    gutter: SplitPaneBounds,
    density: Float,
    verticalSplit: Boolean = false,
    canvasSliverEdge: SplitDividerEdge? = null,
): SplitDividerHandlePlacement {
    val seamX = gutter.left + gutter.width / 2f
    val seamY = gutter.top + gutter.height / 2f
    if (canvasSliverEdge == null) {
        val bounds = splitDividerHandleTouchBounds(gutter, density)
        val seamOffset = if (verticalSplit) seamY - bounds.top else seamX - bounds.left
        return SplitDividerHandlePlacement(bounds = bounds, activeBounds = bounds, seamOffsetPx = seamOffset)
    }
    val along = (SPLIT_DIVIDER_CANVAS_HANDLE_ALONG_DP * density).roundToInt().coerceAtLeast(1)
    val sliverSide = SPLIT_DIVIDER_CANVAS_HANDLE_SLIVER_SIDE_DP * density
    val focusedSide = SPLIT_DIVIDER_CANVAS_HANDLE_FOCUSED_SIDE_DP * density
    return if (!verticalSplit) {
        val top = (seamY - along / 2f).roundToInt()
        val left: Int
        val right: Int
        if (canvasSliverEdge == SplitDividerEdge.Left) {
            left = floor(seamX - sliverSide).toInt()
            right = ceil(seamX + focusedSide).toInt()
        } else {
            left = floor(seamX - focusedSide).toInt()
            right = ceil(seamX + sliverSide).toInt()
        }
        val bounds = SplitPaneBounds(left, top, right - left, along)
        SplitDividerHandlePlacement(
            bounds = bounds,
            activeBounds = bounds,
            seamOffsetPx = seamX - left,
            canvasSliverEdge = canvasSliverEdge,
        )
    } else {
        val left = (seamX - along / 2f).roundToInt()
        val top: Int
        val bottom: Int
        if (canvasSliverEdge == SplitDividerEdge.Left) {
            top = floor(seamY - sliverSide).toInt()
            bottom = ceil(seamY + focusedSide).toInt()
        } else {
            top = floor(seamY - focusedSide).toInt()
            bottom = ceil(seamY + sliverSide).toInt()
        }
        val bounds = SplitPaneBounds(left, top, along, bottom - top)
        SplitDividerHandlePlacement(
            bounds = bounds,
            activeBounds = bounds,
            seamOffsetPx = seamY - top,
            canvasSliverEdge = canvasSliverEdge,
        )
    }
}

/**
 * The visible grabber pill, centred in the handle. A row split's vertical gutter gets a slim
 * vertical pill; a column split's horizontal gutter ([verticalSplit] true) gets a horizontal one.
 */
fun splitDividerGrabberBounds(
    gutter: SplitPaneBounds,
    density: Float,
    verticalSplit: Boolean = false,
): SplitPaneBounds {
    val shortSide = (SPLIT_DIVIDER_HANDLE_GRABBER_WIDTH_DP * density).roundToInt().coerceAtLeast(1)
    val longSide = (SPLIT_DIVIDER_HANDLE_GRABBER_HEIGHT_DP * density).roundToInt().coerceAtLeast(1)
    val width = if (verticalSplit) longSide else shortSide
    val height = if (verticalSplit) shortSide else longSide
    val centreX = gutter.left + gutter.width / 2f
    val centreY = gutter.top + gutter.height / 2f
    return SplitPaneBounds(
        left = (centreX - width / 2f).roundToInt(),
        top = (centreY - height / 2f).roundToInt(),
        width = width,
        height = height,
    )
}
