/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import kotlin.math.roundToInt

/** The snap drop targets: four edges, four corners (three tablet panes only) and centre swap. */
enum class SplitSnapZone { Left, Right, Top, Bottom, Center, TopLeft, TopRight, BottomLeft, BottomRight }

/** The edge bands of the two-pane snap overlay take this fraction of the split area. */
const val SPLIT_SNAP_EDGE_FRACTION = 0.25f

/** The corners available only with three panes on a tablet. */
val SPLIT_SNAP_CORNERS =
    setOf(
        SplitSnapZone.TopLeft,
        SplitSnapZone.TopRight,
        SplitSnapZone.BottomLeft,
        SplitSnapZone.BottomRight,
    )

/** The orientation a snap zone produces: Top/Bottom stack panes vertically, everything else rows. */
fun splitOrientationForZone(zone: SplitSnapZone): SplitOrientation =
    when (zone) {
        SplitSnapZone.Top, SplitSnapZone.Bottom -> SplitOrientation.Vertical
        else -> SplitOrientation.Horizontal
    }

/** The zones available for a pane count/presentation: five edges/centre, or nine with three-pane corners. */
@Suppress("UNUSED_PARAMETER")
fun splitSnapZoneOrder(
    phone: Boolean = false,
    corners: Boolean = false,
): List<SplitSnapZone> =
    if (corners) {
        listOf(
            SplitSnapZone.TopLeft,
            SplitSnapZone.Top,
            SplitSnapZone.TopRight,
            SplitSnapZone.Left,
            SplitSnapZone.Center,
            SplitSnapZone.Right,
            SplitSnapZone.BottomLeft,
            SplitSnapZone.Bottom,
            SplitSnapZone.BottomRight,
        )
    } else {
        listOf(SplitSnapZone.Left, SplitSnapZone.Right, SplitSnapZone.Top, SplitSnapZone.Bottom, SplitSnapZone.Center)
    }

/** The rectangular bounds of every snap zone in the split area. */
data class SplitSnapZoneBounds(
    val left: SplitPaneBounds,
    val right: SplitPaneBounds,
    val top: SplitPaneBounds,
    val bottom: SplitPaneBounds,
    val center: SplitPaneBounds,
    val topLeft: SplitPaneBounds = SplitPaneBounds(0, 0, 0, 0),
    val topRight: SplitPaneBounds = SplitPaneBounds(0, 0, 0, 0),
    val bottomLeft: SplitPaneBounds = SplitPaneBounds(0, 0, 0, 0),
    val bottomRight: SplitPaneBounds = SplitPaneBounds(0, 0, 0, 0),
) {
    fun boundsOf(zone: SplitSnapZone): SplitPaneBounds =
        when (zone) {
            SplitSnapZone.Left -> left
            SplitSnapZone.Right -> right
            SplitSnapZone.Top -> top
            SplitSnapZone.Bottom -> bottom
            SplitSnapZone.Center -> center
            SplitSnapZone.TopLeft -> topLeft
            SplitSnapZone.TopRight -> topRight
            SplitSnapZone.BottomLeft -> bottomLeft
            SplitSnapZone.BottomRight -> bottomRight
        }
}

/**
 * Splits [area] into snap zones. Without [corners] this is the five-zone layout (four 25% edge
 * bands and the centre swap rectangle) on phones and tablets. With [corners] (three panes on
 * phone or tablet) the area is a 3x3 grid of four corners, four edge centres and the centre swap.
 */
@Suppress("UNUSED_PARAMETER")
fun splitSnapZones(
    area: SplitPaneBounds,
    phone: Boolean = false,
    corners: Boolean = false,
): SplitSnapZoneBounds? {
    if (area.width < 2 || area.height < 2) return null
    if (corners) {
        if (area.width < 3 || area.height < 3) return null
        val x1 = area.left + area.width / 3
        val x2 = area.left + (area.width * 2) / 3
        val y1 = area.top + area.height / 3
        val y2 = area.top + (area.height * 2) / 3
        val col0 = x1 - area.left
        val col1 = x2 - x1
        val col2 = area.left + area.width - x2
        val row0 = y1 - area.top
        val row1 = y2 - y1
        val row2 = area.top + area.height - y2
        return SplitSnapZoneBounds(
            left = SplitPaneBounds(area.left, y1, col0, row1),
            right = SplitPaneBounds(x2, y1, col2, row1),
            top = SplitPaneBounds(x1, area.top, col1, row0),
            bottom = SplitPaneBounds(x1, y2, col1, row2),
            center = SplitPaneBounds(x1, y1, col1, row1),
            topLeft = SplitPaneBounds(area.left, area.top, col0, row0),
            topRight = SplitPaneBounds(x2, area.top, col2, row0),
            bottomLeft = SplitPaneBounds(area.left, y2, col0, row2),
            bottomRight = SplitPaneBounds(x2, y2, col2, row2),
        )
    }
    val edgeX = (area.width * SPLIT_SNAP_EDGE_FRACTION).roundToInt().coerceIn(1, area.width / 2)
    val middleLeft = area.left + edgeX
    val middleWidth = area.width - 2 * edgeX
    val edgeY = (area.height * SPLIT_SNAP_EDGE_FRACTION).roundToInt().coerceIn(1, area.height / 2)
    val middleTop = area.top + edgeY
    val middleHeight = area.height - 2 * edgeY
    return SplitSnapZoneBounds(
        left = SplitPaneBounds(area.left, area.top, edgeX, area.height),
        right = SplitPaneBounds(area.left + area.width - edgeX, area.top, edgeX, area.height),
        top = SplitPaneBounds(middleLeft, area.top, middleWidth, edgeY),
        bottom = SplitPaneBounds(middleLeft, area.top + area.height - edgeY, middleWidth, edgeY),
        center = SplitPaneBounds(middleLeft, middleTop, middleWidth, middleHeight),
    )
}

/** The snap zone at ([x], [y]) inside [area], or null outside the split area. */
fun splitSnapZoneAt(
    x: Float,
    y: Float,
    area: SplitPaneBounds,
    phone: Boolean = false,
    corners: Boolean = false,
): SplitSnapZone? {
    if (x < area.left || x >= area.left + area.width || y < area.top || y >= area.top + area.height) return null
    if (corners) {
        if (area.width < 3 || area.height < 3) return null
        val x1 = area.left + area.width / 3
        val x2 = area.left + (area.width * 2) / 3
        val y1 = area.top + area.height / 3
        val y2 = area.top + (area.height * 2) / 3
        val col = when { x < x1 -> 0; x < x2 -> 1; else -> 2 }
        val row = when { y < y1 -> 0; y < y2 -> 1; else -> 2 }
        return when (row * 3 + col) {
            0 -> SplitSnapZone.TopLeft
            1 -> SplitSnapZone.Top
            2 -> SplitSnapZone.TopRight
            3 -> SplitSnapZone.Left
            4 -> SplitSnapZone.Center
            5 -> SplitSnapZone.Right
            6 -> SplitSnapZone.BottomLeft
            7 -> SplitSnapZone.Bottom
            else -> SplitSnapZone.BottomRight
        }
    }
    val zones = splitSnapZones(area, phone = phone, corners = false) ?: return null
    val leftEnd = zones.left.left + zones.left.width
    val rightStart = zones.right.left
    val topEnd = zones.top.top + zones.top.height
    val bottomStart = zones.bottom.top
    return when {
        x < leftEnd -> SplitSnapZone.Left
        x >= rightStart -> SplitSnapZone.Right
        y < topEnd -> SplitSnapZone.Top
        y >= bottomStart -> SplitSnapZone.Bottom
        else -> SplitSnapZone.Center
    }
}

/** Tap-to-apply version: opens for the focused pane and applies [snapTarget] on the tapped zone. */
fun snapTapTarget(
    zone: SplitSnapZone?,
    selectedTabId: String?,
    group: SplitGroup,
    phone: Boolean = false,
): SplitGroup? {
    if (selectedTabId == null) return null
    return snapTarget(zone, selectedTabId, group, phone)
}

/** Swaps two explicitly chosen panes in place (tree slots/weights stay), or null for invalid swaps. */
fun swapSplitPanes(
    group: SplitGroup,
    firstPaneId: String,
    secondPaneId: String,
): SplitGroup? {
    if (firstPaneId == secondPaneId) return null
    if (firstPaneId !in group.paneIds || secondPaneId !in group.paneIds) return null
    return SplitGroup(group.tree.swapPanes(firstPaneId, secondPaneId))
}
