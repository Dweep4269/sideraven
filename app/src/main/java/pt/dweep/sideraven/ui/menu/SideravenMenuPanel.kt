/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui.menu

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import org.mozilla.fenix.R as fenixR

import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.accompanist.drawablepainter.rememberDrawablePainter
import mozilla.components.compose.base.text.value
import mozilla.components.compose.menu.data.BannerMenuItem
import mozilla.components.compose.menu.data.MenuItem
import mozilla.components.compose.menu.store.MenuEvent
import mozilla.components.compose.menu.ui.MenuItemIcon
import mozilla.components.compose.menu.ui.MenuItemIconBitmap
import mozilla.components.compose.menu.ui.MenuItemIconDrawable
import mozilla.components.compose.menu.ui.MenuItemIconRes
import mozilla.components.compose.menu.ui.MenuItemState
import mozilla.components.ui.icons.R as iconsR
import org.mozilla.fenix.R
import pt.dweep.sideraven.SidebarWidth
import pt.dweep.sideraven.SideravenTip
import pt.dweep.sideraven.SideravenTips
import pt.dweep.sideraven.TipAnchor
import pt.dweep.sideraven.TipContext
import pt.dweep.sideraven.TipSurface
import kotlin.math.roundToInt

/** Whether the 3-dot panel takes the phone card or the tablet floating panel form. */
enum class SideravenMenuForm {
    Phone,
    Tablet,
}

/** A window-space rectangle around the button that opened the menu. */
data class SideravenMenuAnchor(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
    val centerX: Int get() = (left + right) / 2
    val centerY: Int get() = (top + bottom) / 2

    val isValid: Boolean get() = right > left && bottom > top
}

/** Top-left corner of the panel in window pixels. */
data class SideravenMenuPlacement(
    val x: Int,
    val y: Int,
)

/** The responsive values of one [SideravenMenuForm]. */
data class SideravenMenuFormSpec(
    val form: SideravenMenuForm,
    val columns: Int,
    val cornerDp: Float,
    val paddingDp: Float,
    val maxHeightFraction: Float,
    val marginDp: Float,
    val tileGapDp: Float,
    val tileCornerDp: Float,
)

/** Phones are narrower than Fenix's tablet bucket (smallest width 600dp). */
fun sideravenMenuForm(smallestScreenWidthDp: Int): SideravenMenuForm =
    if (smallestScreenWidthDp >= 600) SideravenMenuForm.Tablet else SideravenMenuForm.Phone

fun sideravenMenuFormSpec(form: SideravenMenuForm): SideravenMenuFormSpec =
    when (form) {
        SideravenMenuForm.Phone ->
            SideravenMenuFormSpec(
                form = form,
                columns = 5,
                cornerDp = 28f,
                paddingDp = 16f,
                maxHeightFraction = 0.88f,
                marginDp = 10f,
                tileGapDp = 8f,
                tileCornerDp = 18f,
            )
        SideravenMenuForm.Tablet ->
            SideravenMenuFormSpec(
                form = form,
                columns = 4,
                cornerDp = 26f,
                paddingDp = 20f,
                maxHeightFraction = 0.68f,
                marginDp = 12f,
                tileGapDp = 10f,
                tileCornerDp = 18f,
            )
    }

/** One tile grid cell and its glyph sizes, all in dp. */
data class SideravenMenuTileMetrics(
    val tileSizeDp: Float,
    val iconSizeDp: Float,
    val tileCornerDp: Float,
    val customiseCircleDp: Float,
    val customiseIconDp: Float,
)

private const val TABLET_MAX_TILE_DP = 58f
private const val PHONE_MAX_TILE_DP = 72f
private const val TILE_REFERENCE_DP = 58f
private const val TILE_ICON_REFERENCE_DP = 22f
private const val CUSTOMISE_CIRCLE_REFERENCE_DP = 40f
private const val CUSTOMISE_ICON_REFERENCE_DP = 18f

/**
 * The tile size and glyph sizes for a grid [columns] wide in [availableWidthDp]. Tablet keeps the
 * compact 58dp-capped cells with fixed 22dp icons; Phone lets cells fill the 5-column width up to
 * 72dp and scales icon, corner and customise glyph with the cell (ticket 49).
 */
fun sideravenMenuTileMetrics(
    availableWidthDp: Float,
    columns: Int,
    gapDp: Float,
    cornerDp: Float,
    form: SideravenMenuForm,
): SideravenMenuTileMetrics {
    val columnsSafe = columns.coerceAtLeast(1)
    val computed = (availableWidthDp - gapDp * (columnsSafe - 1)) / columnsSafe
    return when (form) {
        SideravenMenuForm.Tablet -> {
            val tile = minOf(computed, TABLET_MAX_TILE_DP).coerceAtLeast(1f)
            SideravenMenuTileMetrics(
                tileSizeDp = tile,
                iconSizeDp = TILE_ICON_REFERENCE_DP,
                tileCornerDp = cornerDp,
                customiseCircleDp = minOf(CUSTOMISE_CIRCLE_REFERENCE_DP, tile * 0.72f),
                customiseIconDp = CUSTOMISE_ICON_REFERENCE_DP,
            )
        }
        SideravenMenuForm.Phone -> {
            val tile = computed.coerceIn(1f, PHONE_MAX_TILE_DP)
            val scale = tile / TILE_REFERENCE_DP
            SideravenMenuTileMetrics(
                tileSizeDp = tile,
                iconSizeDp = TILE_ICON_REFERENCE_DP * scale,
                tileCornerDp = cornerDp * scale,
                customiseCircleDp = CUSTOMISE_CIRCLE_REFERENCE_DP * scale,
                customiseIconDp = CUSTOMISE_ICON_REFERENCE_DP * scale,
            )
        }
    }
}

/** The panel width in pixels: the selected Sidebar width on tablets, the screen minus margins on phones. */
fun sideravenMenuWidthPx(
    form: SideravenMenuForm,
    sidebarWidth: SidebarWidth,
    screenWidthPx: Int,
    density: Float,
    marginPx: Int,
): Int {
    val available = (screenWidthPx - 2 * marginPx).coerceAtLeast(1)
    return when (form) {
        SideravenMenuForm.Phone -> available
        SideravenMenuForm.Tablet -> (sidebarWidth.dp * density).roundToInt().coerceAtMost(available).coerceAtLeast(1)
    }
}

/**
 * Where the floating tablet panel sits inside the window. The corner nearest the button sits
 * beside it: left-half anchors open rightwards with the left edges aligned, right-half anchors
 * open leftwards with the right edges aligned. Vertically it opens below the button, flips above
 * if there is no room, and clamps inside the window margins.
 */
fun sideravenMenuPlacement(
    panelWidthPx: Int,
    panelHeightPx: Int,
    screenWidthPx: Int,
    screenHeightPx: Int,
    anchor: SideravenMenuAnchor?,
    gapPx: Int,
    marginPx: Int,
): SideravenMenuPlacement {
    val maxX = (screenWidthPx - panelWidthPx - marginPx).coerceAtLeast(marginPx)
    val maxY = (screenHeightPx - panelHeightPx - marginPx).coerceAtLeast(marginPx)
    if (anchor == null || !anchor.isValid) {
        return SideravenMenuPlacement(x = maxX, y = marginPx.coerceAtMost(maxY))
    }
    val onRightHalf = anchor.centerX >= screenWidthPx / 2
    val rawX = if (onRightHalf) anchor.right - panelWidthPx else anchor.left
    val x = rawX.coerceIn(marginPx, maxX)
    val below = anchor.bottom + gapPx
    val above = anchor.top - gapPx - panelHeightPx
    val y =
        when {
            below + panelHeightPx <= screenHeightPx - marginPx -> below
            above >= marginPx -> above
            else -> maxY
        }.coerceIn(marginPx, maxY)
    return SideravenMenuPlacement(x = x, y = y)
}

/** The panel surface shared by the phone card and the tablet floating panel. */
@Composable
fun SideravenMenuPanel(
    form: SideravenMenuForm,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val spec = sideravenMenuFormSpec(form)
    val colors = sideravenMenuColors()
    val shape = RoundedCornerShape(spec.cornerDp.dp)
    Surface(
        modifier = modifier,
        shape = shape,
        color = colors.panel,
        tonalElevation = 0.dp,
        shadowElevation = SideravenMenuTokens.PanelElevation,
        border = BorderStroke(SideravenMenuTokens.PanelStroke, colors.border),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = spec.paddingDp.dp,
                        vertical = spec.paddingDp.dp,
                    ),
            content = content,
        )
    }
}

/** Whether a menu item fits in the tile grid: it has an icon and is not a full-width banner. */
internal fun MenuItem.displayedAsTile(): Boolean = this !is BannerMenuItem && icon != null

/** The menu items that fit in the tile grid: every item with an icon, never banners. */
internal fun List<MenuItem>.displayedAsTiles(): List<MenuItem> =
    filter { it.displayedAsTile() }

/** The top control grid: square icon tiles, [columns] across, with the pressed fill only while held. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SideravenMenuTileGrid(
    items: List<MenuItem>,
    columns: Int,
    onEvent: (MenuEvent) -> Unit,
    modifier: Modifier = Modifier,
    gap: Dp = 10.dp,
    corner: Dp = 18.dp,
    form: SideravenMenuForm = SideravenMenuForm.Tablet,
    customising: Boolean = false,
    onMove: ((List<MenuItem>, Int, Int) -> Unit)? = null,
    onCustomise: (() -> Unit)? = null,
) {
    val displayed = items.displayedAsTiles()
    val showCustomise = onCustomise != null && !customising
    if (displayed.isEmpty() && !showCustomise) return
    val columnsSafe = columns.coerceAtLeast(1)
    val cellCount = displayed.size + if (showCustomise) 1 else 0
    val rows = (0 until cellCount).chunked(columnsSafe)
    val tileBounds = remember { mutableStateMapOf<Int, Rect>() }
    var draggingRowIndex by remember { mutableStateOf<Int?>(null) }
    var customiseTipAnchor by remember { mutableStateOf<TipAnchor?>(null) }
    val moveEarlier = stringResource(fenixR.string.sideraven_menu_move_earlier)
    val moveLater = stringResource(fenixR.string.sideraven_menu_move_later)
    LaunchedEffect(showCustomise, customiseTipAnchor) {
        val anchor = customiseTipAnchor
        if (showCustomise && anchor != null) {
            SideravenTips.request(
                tip = SideravenTip.MenuCustomise,
                anchor = anchor,
                surface = TipSurface.Menu,
                context = TipContext(menuCustomiseAvailable = true),
            )
        }
    }
    BoxWithConstraints(
        modifier =
            modifier.fillMaxWidth().semantics {
                isTraversalGroup = true
                collectionInfo = CollectionInfo(rowCount = rows.size, columnCount = columnsSafe)
            },
    ) {
        val metrics = sideravenMenuTileMetrics(maxWidth.value, columnsSafe, gap.value, corner.value, form)
        val tileSize = metrics.tileSizeDp.dp
        val tileCorner = metrics.tileCornerDp.dp
        val tileIconSize = metrics.iconSizeDp.dp
        val customiseSize = metrics.customiseCircleDp.dp
        val customiseIconSize = metrics.customiseIconDp.dp
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            rows.forEachIndexed { rowIndex, rowCells ->
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .zIndex(if (draggingRowIndex == rowIndex) 5f else 0f),
                    horizontalArrangement =
                        if (form == SideravenMenuForm.Phone) {
                            Arrangement.spacedBy(gap, Alignment.CenterHorizontally)
                        } else {
                            Arrangement.spacedBy(gap)
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    rowCells.forEachIndexed { columnIndex, cellIndex ->
                        if (cellIndex < displayed.size) {
                            val item = displayed[cellIndex]
                            val itemKey = menuItemIdentity(item)
                            key(itemKey) {
                                val reorder =
                                    Modifier.sideravenReorderItem(
                                        itemKey = itemKey,
                                        index = cellIndex,
                                        itemCount = displayed.size,
                                        customising = customising && onMove != null,
                                        bounds = tileBounds,
                                        onBounds = { at, rect -> tileBounds[at] = rect },
                                        onMove = { from, to -> onMove?.invoke(displayed, from, to) },
                                        moveEarlierLabel = moveEarlier,
                                        moveLaterLabel = moveLater,
                                        onDraggingChanged = { active ->
                                            if (active) {
                                                draggingRowIndex = rowIndex
                                            } else if (draggingRowIndex == rowIndex) {
                                                draggingRowIndex = null
                                            }
                                        },
                                    )
                                SideravenMenuTile(
                                    item = item,
                                    rowIndex = rowIndex,
                                    columnIndex = columnIndex,
                                    onEvent = onEvent,
                                    modifier = Modifier.size(tileSize).then(reorder),
                                    corner = tileCorner,
                                    iconSize = tileIconSize,
                                    customising = customising,
                                )
                            }
                        } else if (showCustomise) {
                            SideravenMenuCustomiseTile(
                                onClick = onCustomise,
                                modifier =
                                    Modifier
                                        .size(tileSize)
                                        .onGloballyPositioned { coordinates ->
                                            val rect = coordinates.boundsInWindow()
                                            customiseTipAnchor =
                                                TipAnchor(
                                                    left = rect.left.roundToInt(),
                                                    top = rect.top.roundToInt(),
                                                    right = rect.right.roundToInt(),
                                                    bottom = rect.bottom.roundToInt(),
                                                )
                                        },
                                circleSize = customiseSize,
                                iconSize = customiseIconSize,
                            )
                        }
                    }
                    repeat(columnsSafe - rowCells.size) {
                        Spacer(Modifier.size(tileSize))
                    }
                }
            }
        }
    }
}

@Composable
private fun SideravenMenuCustomiseTile(
    onClick: () -> Unit,
    modifier: Modifier,
    circleSize: Dp,
    iconSize: Dp,
) {
    val colors = sideravenMenuColors()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val description = stringResource(fenixR.string.sideraven_menu_customise)
    Box(
        modifier =
            modifier
                .testTag(SideravenMenuTestTag.CUSTOMISE)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                )
                .semantics(mergeDescendants = true) {
                    contentDescription = description
                },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .size(circleSize)
                    .clip(CircleShape)
                    .background(if (pressed) colors.rowPressed else Color.Transparent)
                    .border(BorderStroke(1.dp, colors.border), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(iconsR.drawable.mozac_ic_edit_24),
                contentDescription = null,
                modifier = Modifier.size(iconSize).testTag(SideravenMenuTestTag.CUSTOMISE_ICON),
                tint = colors.icon,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SideravenMenuTile(
    item: MenuItem,
    rowIndex: Int,
    columnIndex: Int,
    onEvent: (MenuEvent) -> Unit,
    modifier: Modifier,
    corner: Dp,
    iconSize: Dp,
    customising: Boolean = false,
) {
    val colors = sideravenMenuColors()
    val scheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val icon = item.icon ?: return
    val state = item.state
    val enabled = state != MenuItemState.DISABLED
    val active = state == MenuItemState.ACTIVE
    val description = item.contentDescription?.value ?: item.title.text.value
    val onClickEvent = item.onClickEvent
    val onLongClickEvent = item.onLongClickEvent
    val clickable = enabled && (onClickEvent != null || onLongClickEvent != null)
    val shape = RoundedCornerShape(corner)
    val background =
        when {
            active -> colors.active
            pressed && enabled -> colors.rowPressed
            else -> Color.Transparent
        }
    val outline =
        when (state) {
            MenuItemState.ACTIVE -> colors.active
            MenuItemState.DISABLED -> colors.disabled
            MenuItemState.WARNING -> scheme.error
            MenuItemState.DEFAULT -> colors.border
        }
    val iconColor =
        when (state) {
            MenuItemState.DEFAULT -> colors.icon
            MenuItemState.ACTIVE -> scheme.onPrimary
            MenuItemState.DISABLED -> colors.disabled
            MenuItemState.WARNING -> scheme.error
        }
    val painter = rememberMenuIconPainter(icon)
    val interactionModifier =
        when {
            customising -> Modifier
            clickable && onLongClickEvent != null ->
                Modifier.combinedClickable(
                    interactionSource = interactionSource,
                    indication = null,
                    enabled = true,
                    role = item.role,
                    onLongClick = { onEvent(onLongClickEvent) },
                    onClick = { onClickEvent?.let(onEvent) },
                )
            clickable && onClickEvent != null ->
                Modifier.combinedClickable(
                    interactionSource = interactionSource,
                    indication = null,
                    enabled = true,
                    role = item.role,
                    onLongClick = null,
                    onClick = { onEvent(onClickEvent) },
                )
            else -> Modifier
        }
    Box(
        modifier =
            modifier
                .clip(shape)
                .background(background)
                .border(BorderStroke(1.dp, outline), shape)
                .then(interactionModifier)
                .semantics(mergeDescendants = true) {
                    this.contentDescription = description
                    role = item.role
                    if (!enabled) disabled()
                    collectionItemInfo =
                        CollectionItemInfo(
                            rowIndex = rowIndex,
                            rowSpan = 1,
                            columnIndex = columnIndex,
                            columnSpan = 1,
                        )
                },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painter,
            contentDescription = null,
            modifier = Modifier.size(iconSize).testTag(SideravenMenuTestTag.TILE_ICON),
            tint = if (icon is MenuItemIconRes) iconColor else Color.Unspecified,
        )
        if (icon.isHighlighted) {
            Box(
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (active) scheme.onPrimary else colors.active),
            )
        }
    }
}

/** Paints any MenuItemIcon without changing the android-components model. */
@Composable
internal fun rememberMenuIconPainter(icon: MenuItemIcon): Painter =
    when (icon) {
        is MenuItemIconRes -> {
            val res =
                when (icon.iconRes) {
                    iconsR.drawable.mozac_ic_cross_circle_fill_24 -> R.drawable.sideraven_ic_power_24
                    iconsR.drawable.mozac_ic_tool_24 -> iconsR.drawable.mozac_ic_reader_view_24
                    else -> icon.iconRes
                }
            painterResource(res)
        }
        is MenuItemIconDrawable -> rememberDrawablePainter(icon.icon)
        is MenuItemIconBitmap -> remember(icon) { BitmapPainter(icon.icon.asImageBitmap()) }
    }
