/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import pt.dweep.sideraven.SidebarTab
import pt.dweep.sideraven.SidebarUiState
import pt.dweep.sideraven.SplitConnector
import pt.dweep.sideraven.theme.LocalFrameTint
import pt.dweep.sideraven.theme.LocalPureBlack
import pt.dweep.sideraven.theme.SideravenMotion
import pt.dweep.sideraven.theme.splitGroupBackdropColor
import mozilla.components.ui.icons.R as iconsR

/** Row pill geometry shared with [SidebarTabItem] so the backdrop wraps the rows exactly. */
internal val SplitGroupRowHorizontalInset = 8.dp
internal val SplitGroupRowVerticalPadding = 2.dp
private val SplitGroupBackdropPadding = 4.dp
private val SplitGroupBackdropCornerRadius = 10.dp
private const val SPLIT_LINK_SIZE_DP = 16f
private const val SPLIT_LINK_ACTIVE_ALPHA = 0.9f
private const val SPLIT_LINK_WAITING_ALPHA = 0.5f

/** Test seams reading the live geometry the backdrop/link draw for a split group. */
internal val SplitGroupBackdropBoundsKey =
    SemanticsPropertyKey<() -> SplitGroupBackdropBounds?>("SplitGroupBackdropBounds")
internal val SplitGroupLinkCentersKey =
    SemanticsPropertyKey<() -> List<Float>>("SplitGroupLinkCenters")

/** A tab row's vertical span in the LazyColumn viewport. */
data class SplitGroupRowSpan(
    val offset: Float,
    val size: Float,
)

/** The rounded rectangle behind the linked group rows and the y of the centred link icon. */
data class SplitGroupBackdropBounds(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val cornerRadius: Float,
    val linkCenterY: Float,
)

/**
 * The split group's backdrop geometry (ticket 14): the union of the first and last group row pills
 * (joined rows have 0 padding on their inner edges, [SplitGroupRowVerticalPadding] on their outer
 * ones), grown by [backdropPadding], inset horizontally by [rowInset] and clipped to the list
 * viewport. A row scrolled out of view is derived from the visible partner using [rowHeight] and
 * [rowGap].
 */
fun splitGroupBackdropBounds(
    first: SplitGroupRowSpan?,
    last: SplitGroupRowSpan?,
    rowHeight: Float,
    rowGap: Float,
    rowInset: Float,
    rowVerticalPadding: Float,
    backdropPadding: Float,
    cornerRadius: Float,
    viewportWidth: Float,
    viewportHeight: Float,
): SplitGroupBackdropBounds? {
    if (viewportWidth <= 0f || viewportHeight <= 0f) return null
    val firstSpan =
        first
            ?: last?.let { SplitGroupRowSpan(offset = it.offset - rowGap - rowHeight, size = rowHeight) }
            ?: return null
    val lastSpan =
        last
            ?: first?.let { SplitGroupRowSpan(offset = it.offset + it.size + rowGap, size = rowHeight) }
            ?: return null
    val left = (rowInset - backdropPadding).coerceIn(0f, viewportWidth)
    val right = (viewportWidth - rowInset + backdropPadding).coerceIn(0f, viewportWidth)
    if (right <= left) return null
    val top = (firstSpan.offset + rowVerticalPadding - backdropPadding).coerceIn(0f, viewportHeight)
    val bottom = (lastSpan.offset + lastSpan.size - rowVerticalPadding + backdropPadding).coerceIn(0f, viewportHeight)
    if (bottom <= top) return null
    return SplitGroupBackdropBounds(
        left = left,
        top = top,
        right = right,
        bottom = bottom,
        cornerRadius = cornerRadius,
        linkCenterY = (firstSpan.offset + firstSpan.size + lastSpan.offset) / 2f,
    )
}

/** What the backdrop and link icons follow for the gathered split group. */
data class SplitGroupBackdropModel(
    val rowKeys: List<String>,
    val focusedKey: String?,
    val displayed: Boolean,
)

/** The backdrop/link model for the gathered split rows in [tabs], or null when un-split. */
internal fun splitGroupBackdropModel(
    tabs: List<SidebarTab>,
    displayed: Boolean,
): SplitGroupBackdropModel? {
    val rowIndices = splitGroupRowList(tabs)
    if (rowIndices.size < 2) return null
    val rowKeys = rowIndices.map { tabs[it].id }
    val focusedKey = rowIndices.firstOrNull { tabs[it].splitFocused }?.let { tabs[it].id }
    return SplitGroupBackdropModel(rowKeys = rowKeys, focusedKey = focusedKey, displayed = displayed)
}

/**
 * The y centres of the link marks between each adjacent pair of gathered group rows. Missing
 * (scrolled-off) rows are derived from any visible row using the list's uniform row pitch.
 */
fun splitGroupLinkCenters(
    rows: List<SplitGroupRowSpan?>,
    rowHeight: Float,
    rowGap: Float,
): List<Float> {
    if (rows.size < 2) return emptyList()
    val anchorIndex = rows.indexOfFirst { it != null }
    if (anchorIndex < 0) return emptyList()
    val anchor = rows[anchorIndex]!!
    val pitch = rowHeight + rowGap
    val resolved =
        rows.mapIndexed { index, span ->
            span ?: SplitGroupRowSpan(
                offset = anchor.offset + (index - anchorIndex) * pitch,
                size = rowHeight,
            )
        }
    return List(resolved.size - 1) { index ->
        (resolved[index].offset + resolved[index].size + resolved[index + 1].offset) / 2f
    }
}

/** Keyed geometry: each gathered row is looked up by its tab id, never a stored list index. */
fun splitGroupBackdropBounds(
    rowKeys: List<String>,
    visibleRows: Map<String, SplitGroupRowSpan>,
    rowHeight: Float,
    rowGap: Float,
    rowInset: Float,
    rowVerticalPadding: Float,
    backdropPadding: Float,
    cornerRadius: Float,
    viewportWidth: Float,
    viewportHeight: Float,
): SplitGroupBackdropBounds? =
    splitGroupBackdropBounds(
        first = visibleRows[rowKeys.firstOrNull()],
        last = visibleRows[rowKeys.lastOrNull()],
        rowHeight = rowHeight,
        rowGap = rowGap,
        rowInset = rowInset,
        rowVerticalPadding = rowVerticalPadding,
        backdropPadding = backdropPadding,
        cornerRadius = cornerRadius,
        viewportWidth = viewportWidth,
        viewportHeight = viewportHeight,
    )

/** Keyed link centres: rows are matched to their tab ids in group order. */
fun splitGroupLinkCenters(
    rowKeys: List<String>,
    visibleRows: Map<String, SplitGroupRowSpan>,
    rowHeight: Float,
    rowGap: Float,
): List<Float> =
    splitGroupLinkCenters(
        rows = rowKeys.map { visibleRows[it] },
        rowHeight = rowHeight,
        rowGap = rowGap,
    )

/** The current Space-tinted backdrop colour, or the neutral/Private/pure-black fallback. */
@Composable
internal fun rememberSplitGroupBackdropColor(state: SidebarUiState): Color {
    val scheme = MaterialTheme.colorScheme
    val tint = LocalFrameTint.current
    val pureBlack = LocalPureBlack.current
    val dark = scheme.surface.luminance() < 0.5f
    val spaceColour =
        when {
            state.isPrivate -> null
            tint != null -> tint.middle
            state.currentSpace != null -> scheme.primary
            else -> null
        }
    return remember(scheme.surface, spaceColour, dark, state.isPrivate, pureBlack) {
        splitGroupBackdropColor(
            surface = scheme.surface,
            spaceColour = spaceColour,
            dark = dark,
            isPrivate = state.isPrivate,
            pureBlack = pureBlack,
        )
    }
}

/**
 * The translucent rounded backdrop behind the linked group rows: a black 20-30% overlay on a dark
 * Sidebar, white at a similar opacity on a light one, so it reads as a darker (or lighter) shade
 * of the Space colour behind it. It is placed before the LazyColumn so the rows and their own
 * highlights draw above it. Linking or returning to a split expands it from the focused row to
 * the group container; dissolving shrinks/fades it out.
 */
@Composable
internal fun SplitGroupBackdropLayer(
    model: SplitGroupBackdropModel?,
    rowBounds: Map<String, SplitGroupRowSpan>,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val motion = LocalSidebarMotion.current
    val density = LocalDensity.current
    val rowHeightPx = with(density) { LocalSidebarLook.current.tabRows.rowDp.dp.toPx() }
    val rowGapPx = with(density) { TAB_ROW_GAP.toPx() }
    val rowInsetPx = with(density) { SplitGroupRowHorizontalInset.toPx() }
    val rowVerticalPaddingPx = with(density) { SplitGroupRowVerticalPadding.toPx() }
    val backdropPaddingPx = with(density) { SplitGroupBackdropPadding.toPx() }
    val cornerRadiusPx = with(density) { SplitGroupBackdropCornerRadius.toPx() }

    val latestModel by rememberUpdatedState(model)
    var shownModel by remember { mutableStateOf(model) }
    val progress = remember { Animatable(if (model == null) 0f else 1f) }

    LaunchedEffect(model == null, model?.rowKeys, model?.displayed) {
        val new = latestModel
        if (new == null) {
            if (shownModel != null) {
                progress.animateTo(0f, motion.move(SideravenMotion.ITEM_PLACEMENT_MS, SideravenMotion.EaseInOutStrong))
                shownModel = null
            }
        } else {
            val old = shownModel
            val expand = old == null || old.rowKeys != new.rowKeys || (!old.displayed && new.displayed)
            shownModel = new
            if (expand) {
                progress.snapTo(0f)
                progress.animateTo(1f, motion.move(SideravenMotion.ITEM_PLACEMENT_MS, SideravenMotion.EaseOutStrong))
            } else if (progress.value < 1f) {
                progress.snapTo(1f)
            }
        }
    }

    // Non-null models draw from the current model itself, so a live reorder never leaves stale keys
    // behind; shownModel only carries the last group through the dissolve fade-out.
    val modelToDraw = model ?: shownModel ?: return
    // The backdrop colour is a translucent overlay (black or white at 20-30%): carry its alpha in
    // the draw alpha so the fade/expand multiplies it instead of replacing it.
    val fillColor = color.copy(alpha = 1f)
    val fillAlpha = color.alpha
    val layerTop = remember { mutableFloatStateOf(0f) }
    val layerSize = remember { mutableStateOf(IntSize.Zero) }
    fun localRows(): Map<String, SplitGroupRowSpan> {
        val origin = layerTop.floatValue
        val spans = HashMap<String, SplitGroupRowSpan>(modelToDraw.rowKeys.size)
        modelToDraw.rowKeys.forEach { key ->
            rowBounds[key]?.let { spans[key] = SplitGroupRowSpan(offset = it.offset - origin, size = it.size) }
        }
        return spans
    }
    fun computeBounds(
        rows: Map<String, SplitGroupRowSpan>,
        viewportWidth: Float,
        viewportHeight: Float,
    ): SplitGroupBackdropBounds? =
        splitGroupBackdropBounds(
            rowKeys = modelToDraw.rowKeys,
            visibleRows = rows,
            rowHeight = rowHeightPx,
            rowGap = rowGapPx,
            rowInset = rowInsetPx,
            rowVerticalPadding = rowVerticalPaddingPx,
            backdropPadding = backdropPaddingPx,
            cornerRadius = cornerRadiusPx,
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight,
        )
    Spacer(
        modifier
            .onGloballyPositioned { layerTop.floatValue = it.positionInRoot().y }
            .onSizeChanged { layerSize.value = it }
            .testTag(SidebarTestTag.SPLIT_BACKDROP)
            .semantics {
                this[SplitGroupBackdropBoundsKey] = {
                    computeBounds(
                        rows = localRows(),
                        viewportWidth = layerSize.value.width.toFloat(),
                        viewportHeight = layerSize.value.height.toFloat(),
                    )
                }
            }
            .drawBehind {
                val rows = localRows()
                val full = computeBounds(rows, size.width, size.height) ?: return@drawBehind
                val alpha = progress.value * fillAlpha
                if (alpha <= 0f) return@drawBehind
                val focusedSpan = modelToDraw.focusedKey?.let { rows[it] }
                val sourceSpan =
                    focusedSpan
                        ?: rows[modelToDraw.rowKeys.firstOrNull()]
                        ?: rows[modelToDraw.rowKeys.lastOrNull()]
                val source =
                    sourceSpan?.let {
                        splitGroupBackdropBounds(
                            first = it,
                            last = it,
                            rowHeight = rowHeightPx,
                            rowGap = rowGapPx,
                            rowInset = rowInsetPx,
                            rowVerticalPadding = rowVerticalPaddingPx,
                            backdropPadding = backdropPaddingPx,
                            cornerRadius = cornerRadiusPx,
                            viewportWidth = size.width,
                            viewportHeight = size.height,
                        )
                    }
                val bounds =
                    if (source != null && progress.value < 1f) {
                        lerpBackdropBounds(source, full, progress.value)
                    } else {
                        full
                    }
                drawRoundRect(
                    color = fillColor,
                    topLeft = Offset(bounds.left, bounds.top),
                    size = Size(bounds.right - bounds.left, bounds.bottom - bounds.top),
                    cornerRadius = CornerRadius(bounds.cornerRadius, bounds.cornerRadius),
                    alpha = alpha,
                )
            },
    )
}

/**
 * The split group's link marks: a small link icon centred horizontally between each adjacent pair
 * of linked rows (ticket 14), accent while the split is displayed and neutral while waiting.
 * Decorative; it draws in the overlay above the list so item bounds never clip it.
 */
@Composable
internal fun SplitGroupLinkIcon(
    model: SplitGroupBackdropModel?,
    rowBounds: Map<String, SplitGroupRowSpan>,
    active: Boolean,
    modifier: Modifier = Modifier,
) {
    val motion = LocalSidebarMotion.current
    val density = LocalDensity.current
    val rowHeightPx = with(density) { LocalSidebarLook.current.tabRows.rowDp.dp.toPx() }
    val rowGapPx = with(density) { TAB_ROW_GAP.toPx() }
    val colors = MaterialTheme.colorScheme
    val targetTint =
        if (active) {
            colors.primary.copy(alpha = SPLIT_LINK_ACTIVE_ALPHA)
        } else {
            colors.onSurfaceVariant.copy(alpha = SPLIT_LINK_WAITING_ALPHA)
        }
    val tint by animateColorAsState(
        targetValue = targetTint,
        animationSpec = motion.move(SideravenMotion.ITEM_PLACEMENT_MS, SideravenMotion.EaseOutStrong),
        label = "splitLinkTint",
    )
    val painter = painterResource(iconsR.drawable.mozac_ic_link_24)

    val latestModel by rememberUpdatedState(model)
    var shownModel by remember { mutableStateOf(model) }
    val alpha = remember { Animatable(if (model == null) 0f else 1f) }
    LaunchedEffect(model == null, model?.rowKeys) {
        val new = latestModel
        if (new == null) {
            if (shownModel != null) {
                alpha.animateTo(0f, motion.move(SideravenMotion.ITEM_PLACEMENT_MS, SideravenMotion.EaseInOutStrong))
                shownModel = null
            }
        } else {
            shownModel = new
            if (alpha.value < 1f) {
                alpha.animateTo(1f, motion.move(SideravenMotion.ITEM_PLACEMENT_MS, SideravenMotion.EaseOutStrong))
            }
        }
    }

    val modelToDraw = model ?: shownModel ?: return
    val layerTop = remember { mutableFloatStateOf(0f) }
    fun currentCenters(): List<Float> {
        val origin = layerTop.floatValue
        val rows = HashMap<String, SplitGroupRowSpan>(modelToDraw.rowKeys.size)
        modelToDraw.rowKeys.forEach { key ->
            rowBounds[key]?.let { rows[key] = SplitGroupRowSpan(offset = it.offset - origin, size = it.size) }
        }
        return splitGroupLinkCenters(modelToDraw.rowKeys, rows, rowHeightPx, rowGapPx)
    }
    Spacer(
        modifier
            .onGloballyPositioned { layerTop.floatValue = it.positionInRoot().y }
            .testTag(SidebarTestTag.SPLIT_LINK)
            .semantics { this[SplitGroupLinkCentersKey] = { currentCenters() } }
            .drawBehind {
                val centers = currentCenters()
                if (centers.isEmpty()) return@drawBehind
                val iconSize = with(density) { SPLIT_LINK_SIZE_DP.dp.toPx() }
                val left = (size.width - iconSize) / 2f
                centers.forEach { centerY ->
                    if (centerY < 0f || centerY > size.height) return@forEach
                    withTransform({ translate(left = left, top = centerY - iconSize / 2f) }) {
                        with(painter) {
                            draw(
                                size = Size(iconSize, iconSize),
                                alpha = alpha.value,
                                colorFilter = ColorFilter.tint(tint),
                            )
                        }
                    }
                }
            },
    )
}

private fun lerpBackdropBounds(
    from: SplitGroupBackdropBounds,
    to: SplitGroupBackdropBounds,
    fraction: Float,
): SplitGroupBackdropBounds {
    fun lerp(start: Float, end: Float): Float = start + (end - start) * fraction
    return SplitGroupBackdropBounds(
        left = lerp(from.left, to.left),
        top = lerp(from.top, to.top),
        right = lerp(from.right, to.right),
        bottom = lerp(from.bottom, to.bottom),
        cornerRadius = to.cornerRadius,
        linkCenterY = lerp(from.linkCenterY, to.linkCenterY),
    )
}

/** Every gathered group row's index in pane order (two or three rows). */
internal fun splitGroupRowList(tabs: List<SidebarTab>): List<Int> =
    tabs.mapIndexedNotNull { index, tab ->
        index.takeIf { tab.split && tab.splitConnector != SplitConnector.None }
    }
