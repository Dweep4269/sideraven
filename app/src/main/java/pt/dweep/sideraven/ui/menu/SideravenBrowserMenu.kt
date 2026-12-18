/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui.menu

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mozilla.components.compose.base.text.value
import mozilla.components.compose.menu.R as menuR
import mozilla.components.compose.menu.data.BannerMenuItem
import mozilla.components.compose.menu.data.ExpandableMenuItem
import mozilla.components.compose.menu.data.MenuAttribution
import mozilla.components.compose.menu.data.MenuItem
import mozilla.components.compose.menu.data.MenuItemActionButton
import mozilla.components.compose.menu.data.MenuItemBadge
import mozilla.components.compose.menu.data.MenuItemsGroup
import mozilla.components.compose.menu.data.StandardMenuItem
import mozilla.components.compose.menu.store.MenuEvent
import mozilla.components.compose.menu.store.MenuState
import mozilla.components.compose.menu.store.MenuStore
import mozilla.components.compose.menu.ui.MenuItemIcon
import mozilla.components.compose.menu.ui.MenuItemIconRes
import mozilla.components.compose.menu.ui.MenuItemState
import mozilla.components.lib.state.ext.observeAsComposableState
import mozilla.components.ui.icons.R as iconsR
import org.mozilla.fenix.R as fenixR
import pt.dweep.sideraven.theme.SideravenMotion

/** The transformed view of a MenuState: one top tile grid, plain rows, and sticky edges. */
internal data class SideravenBrowserMenuDisplay(
    val tiles: List<MenuItem>,
    val header: MenuItemsGroup?,
    val scrollGroups: List<MenuItemsGroup>,
    val footer: MenuItemsGroup?,
    val attribution: MenuAttribution?,
    val shownEvents: List<MenuEvent> = emptyList(),
)

/**
 * The Sideraven 3-dot menu: observes Fenix's MenuStore, maps its MenuState into the Zen panel
 * (top tile grid, plain rows, sticky header/footer) and dispatches every interaction as the same
 * MenuEvent through the store. No android-components menu renderer is used.
 */
@Composable
fun SideravenBrowserMenu(
    store: MenuStore,
    modifier: Modifier = Modifier,
    form: SideravenMenuForm = SideravenMenuForm.Tablet,
    orderStore: SideravenMenuOrderStore? = null,
    listState: LazyListState? = null,
    onHeaderDarkBackgroundChanged: ((Boolean) -> Unit)? = null,
) {
    val menuState by store.observeAsComposableState { it }
    val onEvent: (MenuEvent) -> Unit = remember(store) { { store.dispatch(it) } }
    val spec = sideravenMenuFormSpec(form)
    val context = LocalContext.current
    val menuOrderStore = remember(orderStore, context) { orderStore ?: SideravenMenuOrderStore.get(context) }
    var customOrder by remember(menuOrderStore) { mutableStateOf(menuOrderStore.load()) }
    var customSections by remember(menuOrderStore) { mutableStateOf(menuOrderStore.loadSections()) }
    var customising by remember { mutableStateOf(false) }
    val display = remember(menuState, customOrder, customSections) { buildSideravenBrowserMenuDisplay(menuState, customOrder, customSections) }
    val currentSections = remember(menuState) { menuState.menuGroups.map { it.id } }
    val onReorder: (List<MenuItem>, Int, Int) -> Unit = { items, from, to ->
        val keys = items.map(::menuItemIdentity)
        val next = moveMenuKeys(customOrder, keys, from, to)
        if (next != customOrder) {
            customOrder = next
            customSections = currentSections
            menuOrderStore.save(next, currentSections)
        }
    }
    val dispatchedShownEvents = remember(store) { mutableSetOf<MenuEvent>() }
    val onShownEvent: (MenuEvent) -> Unit =
        remember(store, dispatchedShownEvents) {
            { event ->
                if (dispatchedShownEvents.add(event)) onEvent(event)
            }
        }
    LaunchedEffect(display.shownEvents) {
        display.shownEvents.forEach(onShownEvent)
    }
    val internalListState = rememberLazyListState()
    val resolvedListState = listState ?: internalListState
    val isScrollable = resolvedListState.canScrollForward || resolvedListState.canScrollBackward
    val isHeaderDark = display.header != null && isScrollable
    LaunchedEffect(isHeaderDark) {
        onHeaderDarkBackgroundChanged?.invoke(isHeaderDark)
    }
    SideravenMenuPanel(form = form, modifier = modifier) {
        if (customising) {
            SideravenBrowserMenuCustomiseBar(
                onDone = { customising = false },
                onReset = {
                    customOrder = emptyList()
                    customSections = emptyList()
                    menuOrderStore.reset()
                },
            )
        }
        if (display.attribution?.showAtTop == true) {
            SideravenBrowserMenuAttribution(display.attribution)
        }
        if (display.header != null) {
            SideravenBrowserMenuStickyGroup(
                group = display.header,
                spec = spec,
                onEvent = onEvent,
                onShownEvent = onShownEvent,
                showDivider = isScrollable,
                dividerAfter = true,
                customising = customising,
                onMove = onReorder,
            )
        }
        LazyColumn(
            state = resolvedListState,
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
            contentPadding = PaddingValues(vertical = 2.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (display.tiles.isNotEmpty() || !customising) {
                item(key = "__sideraven_tiles__") {
                    SideravenMenuTileGrid(
                        items = display.tiles,
                        columns = spec.columns,
                        onEvent = onEvent,
                        gap = spec.tileGapDp.dp,
                        corner = spec.tileCornerDp.dp,
                        form = spec.form,
                        customising = customising,
                        onMove = onReorder,
                        onCustomise = { customising = true },
                    )
                }
            }
            display.scrollGroups.forEach { group ->
                item(key = group.id) {
                    SideravenBrowserMenuGroup(
                        group = group,
                        spec = spec,
                        onEvent = onEvent,
                        onShownEvent = onShownEvent,
                        customising = customising,
                        onMove = onReorder,
                    )
                }
            }
        }
        if (display.footer != null) {
            SideravenBrowserMenuStickyGroup(
                group = display.footer,
                spec = spec,
                onEvent = onEvent,
                onShownEvent = onShownEvent,
                showDivider = isScrollable,
                dividerAfter = false,
                customising = customising,
                onMove = onReorder,
            )
        }
        if (display.attribution?.showAtTop == false) {
            SideravenBrowserMenuAttribution(display.attribution)
        }
    }
}

@Composable
private fun SideravenBrowserMenuCustomiseBar(
    onDone: () -> Unit,
    onReset: () -> Unit,
) {
    val colors = sideravenMenuColors()
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = SideravenMenuTokens.RowMinHeight)
                .padding(horizontal = SideravenMenuTokens.RowHorizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(fenixR.string.sideraven_menu_customise_hint),
            style =
                MaterialTheme.typography.bodySmall.copy(
                    fontSize = SideravenMenuTokens.SupportingSize,
                    lineHeight = SideravenMenuTokens.SupportingLineHeight,
                ),
            color = colors.supportingText,
            modifier = Modifier.weight(1f).testTag(SideravenMenuTestTag.HINT),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        TextButton(onClick = onReset, modifier = Modifier.testTag(SideravenMenuTestTag.RESET)) {
            Text(stringResource(fenixR.string.sideraven_menu_reset_order))
        }
        TextButton(onClick = onDone, modifier = Modifier.testTag(SideravenMenuTestTag.DONE)) {
            Text(stringResource(fenixR.string.sideraven_menu_customise_done))
        }
    }
}

/** Maps Fenix's groups into the Sideraven panel while keeping sticky Row margins and banners. */
internal fun buildSideravenBrowserMenuDisplay(
    state: MenuState,
    menuOrder: List<String> = emptyList(),
    menuOrderSections: List<String> = emptyList(),
): SideravenBrowserMenuDisplay {
    val groups = state.menuGroups
    val currentSections = groups.map { it.id }
    val itemSections =
        buildMap {
            groups.forEach { group -> group.items.forEach { item -> put(menuItemIdentity(item), group.id) } }
        }
    val reanchor = menuOrder.isNotEmpty() && menuOrderSections.isNotEmpty() && menuOrderSections != currentSections
    fun order(items: List<MenuItem>): List<MenuItem> =
        if (reanchor) {
            applyMenuOrderInSections(
                items = items,
                order = menuOrder,
                sectionOf = { itemSections[menuItemIdentity(it)] },
                sectionOrder = currentSections,
            )
        } else {
            applyMenuOrder(items, menuOrder)
        }
    val header = groups.firstOrNull()?.takeIf { it.isSticky }
    val footerCandidate = groups.lastOrNull()?.takeIf { groups.size > 1 && it.isSticky }
    // For a bottom toolbar Fenix puts the navigation Grid as the sticky footer; the Zen panel's
    // control tiles live at the top, so promote that one grid and keep any other sticky footer.
    val promotedNavGrid =
        footerCandidate?.takeIf { group ->
            group is MenuItemsGroup.Grid &&
                group.items.isNotEmpty() &&
                group.items.all { it.displayedAsTile() } &&
                group.items.all(::isNavigationTile)
        }
    val footer = footerCandidate?.takeUnless { it === promotedNavGrid }
    val start = if (header != null) 1 else 0
    val end = if (footerCandidate != null) groups.size - 1 else groups.size
    val tilePool = mutableListOf<MenuItem>()
    val rows = mutableListOf<MenuItemsGroup>()
    fun addGridTiles(group: MenuItemsGroup.Grid) {
        val tiles = group.items.filter { it.displayedAsTile() }
        val fallback = group.items.filterNot { it.displayedAsTile() }
        tilePool += tiles
        if (fallback.isNotEmpty()) {
            rows += MenuItemsGroup.Row(id = "${group.id}:rows:${rows.size}", items = fallback)
        }
    }
    if (start <= end) {
        for (index in start until end) {
            when (val group = groups[index]) {
                is MenuItemsGroup.Grid -> addGridTiles(group)
                is MenuItemsGroup.Row -> {
                    val quickToggles = group.items.filterIsInstance<StandardMenuItem>().filter(::isQuickToggle)
                    val remaining = group.items.filterNot { it is StandardMenuItem && isQuickToggle(it) }
                    tilePool += quickToggles
                    if (remaining.isNotEmpty()) rows += group.copy(items = remaining)
                }
            }
        }
    }
    if (promotedNavGrid != null) {
        tilePool += promotedNavGrid.items.filter { it.displayedAsTile() }
    }
    val navigation = tilePool.filter(::isNavigationTile)
    val toggles =
        tilePool
            .filter { it is StandardMenuItem && isQuickToggle(it) }
            .sortedBy { quickToggleRank(it) ?: Int.MAX_VALUE }
    val rest = tilePool.filterNot { isNavigationTile(it) || (it is StandardMenuItem && isQuickToggle(it)) }
    val tiles = order(navigation + rest + toggles)
    val orderedHeader = header?.let { group -> reorderMenuGroup(group, ::order) }
    val orderedFooter = footer?.let { group -> reorderMenuGroup(group, ::order) }
    val orderedRows = order(rows.flatMap { it.items })
    val scrollGroups =
        if (orderedRows.isEmpty()) {
            emptyList()
        } else {
            listOf<MenuItemsGroup>(MenuItemsGroup.Row(id = "sideraven_rows", items = orderedRows))
        }
    val shownEvents =
        (orderedHeader?.items.orEmpty() + tiles + orderedRows + orderedFooter?.items.orEmpty())
            .filterIsInstance<StandardMenuItem>()
            .mapNotNull { it.onShownEvent }
    return SideravenBrowserMenuDisplay(
        tiles = tiles,
        header = orderedHeader,
        scrollGroups = scrollGroups,
        footer = orderedFooter,
        attribution = state.attribution,
        shownEvents = shownEvents,
    )
}

private fun reorderMenuGroup(
    group: MenuItemsGroup,
    order: (List<MenuItem>) -> List<MenuItem>,
): MenuItemsGroup =
    when (group) {
        is MenuItemsGroup.Row -> group.copy(items = order(group.items))
        is MenuItemsGroup.Grid -> group.copy(items = order(group.items))
    }

private val navigationIcons =
    setOf(
        iconsR.drawable.mozac_ic_back_24,
        iconsR.drawable.mozac_ic_forward_24,
        iconsR.drawable.mozac_ic_share_android_24,
        iconsR.drawable.mozac_ic_arrow_clockwise_24,
        iconsR.drawable.mozac_ic_cross_24,
    )

private fun iconResOf(item: MenuItem): Int? = (item.icon as? MenuItemIconRes)?.iconRes

private fun isNavigationTile(item: MenuItem): Boolean = iconResOf(item) in navigationIcons

/** The quick toggles Fenix keeps in Row sections and the Zen panel promotes to its top tiles. */
private fun quickToggleRank(item: MenuItem): Int? =
    when (iconResOf(item)) {
        iconsR.drawable.mozac_ic_bookmark_24,
        iconsR.drawable.mozac_ic_bookmark_fill_24,
        -> 0
        iconsR.drawable.mozac_ic_device_desktop_24,
        iconsR.drawable.mozac_ic_device_desktop_fill_24,
        -> 1
        iconsR.drawable.mozac_ic_reader_view_24,
        iconsR.drawable.mozac_ic_reader_view_fill_24,
        iconsR.drawable.mozac_ic_tool_24,
        -> 2
        iconsR.drawable.mozac_ic_translate_24,
        iconsR.drawable.mozac_ic_translate_active_24,
        -> 3
        else -> null
    }

private fun isQuickToggle(item: MenuItem): Boolean = quickToggleRank(item) != null

@Composable
private fun SideravenBrowserMenuStickyGroup(
    group: MenuItemsGroup,
    spec: SideravenMenuFormSpec,
    onEvent: (MenuEvent) -> Unit,
    onShownEvent: (MenuEvent) -> Unit,
    showDivider: Boolean,
    dividerAfter: Boolean,
    customising: Boolean,
    onMove: (List<MenuItem>, Int, Int) -> Unit,
) {
    val colors = sideravenMenuColors()
    Column(modifier = Modifier.fillMaxWidth().background(colors.panel)) {
        if (!dividerAfter && showDivider) {
            HorizontalDivider(color = colors.border)
        }
        SideravenBrowserMenuGroup(
            group = group,
            spec = spec,
            onEvent = onEvent,
            onShownEvent = onShownEvent,
            customising = customising,
            onMove = onMove,
        )
        if (dividerAfter && showDivider) {
            HorizontalDivider(color = colors.border)
        }
    }
}

@Composable
private fun SideravenBrowserMenuGroup(
    group: MenuItemsGroup,
    spec: SideravenMenuFormSpec,
    onEvent: (MenuEvent) -> Unit,
    onShownEvent: (MenuEvent) -> Unit,
    customising: Boolean,
    onMove: (List<MenuItem>, Int, Int) -> Unit,
) {
    when (group) {
        is MenuItemsGroup.Grid -> {
            val tiles = group.items.filter { it.displayedAsTile() }
            val fallback = group.items.filterNot { it.displayedAsTile() }
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (tiles.isNotEmpty()) {
                    SideravenMenuTileGrid(
                        items = tiles,
                        columns = spec.columns,
                        onEvent = onEvent,
                        gap = spec.tileGapDp.dp,
                        corner = spec.tileCornerDp.dp,
                        form = spec.form,
                        customising = customising,
                        onMove = onMove,
                    )
                }
                if (fallback.isNotEmpty()) {
                    SideravenBrowserMenuRowGroup(
                        group = MenuItemsGroup.Row(id = "${group.id}:rows", items = fallback),
                        onEvent = onEvent,
                        onShownEvent = onShownEvent,
                        customising = customising,
                        onMove = onMove,
                    )
                }
            }
        }
        is MenuItemsGroup.Row ->
            SideravenBrowserMenuRowGroup(
                group = group,
                onEvent = onEvent,
                onShownEvent = onShownEvent,
                customising = customising,
                onMove = onMove,
            )
    }
}

@Composable
private fun SideravenBrowserMenuRowGroup(
    group: MenuItemsGroup.Row,
    onEvent: (MenuEvent) -> Unit,
    onShownEvent: (MenuEvent) -> Unit,
    customising: Boolean,
    onMove: (List<MenuItem>, Int, Int) -> Unit,
) {
    val rowBounds = remember { mutableStateMapOf<Int, Rect>() }
    val moveEarlier = stringResource(fenixR.string.sideraven_menu_move_earlier)
    val moveLater = stringResource(fenixR.string.sideraven_menu_move_later)
    Column(
        modifier =
            Modifier.fillMaxWidth().semantics {
                isTraversalGroup = true
                collectionInfo = CollectionInfo(rowCount = group.items.size, columnCount = 1)
            },
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        group.items.forEachIndexed { index, item ->
            val itemKey = menuItemIdentity(item)
            val reorder =
                Modifier.sideravenReorderItem(
                    itemKey = itemKey,
                    index = index,
                    itemCount = group.items.size,
                    customising = customising,
                    bounds = rowBounds,
                    onBounds = { at, rect -> rowBounds[at] = rect },
                    onMove = { from, to -> onMove(group.items, from, to) },
                    moveEarlierLabel = moveEarlier,
                    moveLaterLabel = moveLater,
                )
            key(itemKey) {
                Box(modifier = Modifier.fillMaxWidth().then(reorder)) {
                    when (item) {
                        is StandardMenuItem ->
                            SideravenBrowserMenuStandardRow(
                                item = item,
                                index = index,
                                onEvent = onEvent,
                                customising = customising,
                            )
                        is ExpandableMenuItem ->
                            SideravenBrowserMenuExpandableRow(
                                item = item,
                                index = index,
                                onEvent = onEvent,
                                onShownEvent = onShownEvent,
                                customising = customising,
                            )
                        is BannerMenuItem ->
                            SideravenBrowserMenuBanner(item = item, onEvent = onEvent, customising = customising)
                    }
                }
            }
        }
    }
}

@Composable
private fun menuContentColor(state: MenuItemState): Color {
    val colors = sideravenMenuColors()
    return when (state) {
        MenuItemState.DEFAULT -> colors.text
        MenuItemState.ACTIVE -> colors.active
        MenuItemState.DISABLED -> colors.disabled
        MenuItemState.WARNING -> MaterialTheme.colorScheme.error
    }
}

@Composable
private fun menuSecondaryColor(state: MenuItemState): Color {
    val colors = sideravenMenuColors()
    return when (state) {
        MenuItemState.DEFAULT -> colors.supportingText
        else -> menuContentColor(state)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Modifier.sideravenBrowserMenuClick(
    state: MenuItemState,
    role: Role,
    interactionSource: MutableInteractionSource,
    onClick: (() -> Unit)?,
    onLongClick: (() -> Unit)?,
): Modifier {
    val enabled = state != MenuItemState.DISABLED
    if (!enabled || (onClick == null && onLongClick == null)) return this
    return if (onLongClick != null) {
        combinedClickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = true,
            role = role,
            onLongClick = onLongClick,
            onClick = { onClick?.invoke() },
        )
    } else {
        clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = true,
            role = role,
            onClick = { onClick?.invoke() },
        )
    }
}

@Composable
private fun SideravenBrowserMenuLeadingIcon(
    icon: MenuItemIcon?,
    state: MenuItemState,
) {
    if (icon == null) {
        Spacer(Modifier.size(22.dp))
        return
    }
    val colors = sideravenMenuColors()
    val painter = rememberMenuIconPainter(icon)
    Box(modifier = Modifier.size(22.dp), contentAlignment = Alignment.Center) {
        Icon(
            painter = painter,
            contentDescription = null,
            modifier = Modifier.size(22.dp),
            tint = if (icon is MenuItemIconRes) menuSecondaryColor(state) else Color.Unspecified,
        )
        if (icon.isHighlighted) {
            Box(
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(colors.active),
            )
        }
    }
}

@Composable
private fun SideravenBrowserMenuBadge(
    badge: MenuItemBadge,
    role: Role,
) {
    val colors = sideravenMenuColors()
    val scheme = MaterialTheme.colorScheme
    val text = badge.text.value
    val background =
        when (badge.state) {
            MenuItemState.ACTIVE -> colors.active
            MenuItemState.WARNING -> scheme.error
            MenuItemState.DEFAULT, MenuItemState.DISABLED -> colors.rowPressed
        }
    val foreground =
        when (badge.state) {
            MenuItemState.ACTIVE -> scheme.onPrimary
            MenuItemState.WARNING -> scheme.onError
            MenuItemState.DEFAULT -> colors.supportingText
            MenuItemState.DISABLED -> colors.disabled
        }
    Box(
        modifier =
            Modifier
                .clip(RoundedCornerShape(50))
                .background(background)
                .padding(horizontal = 7.dp, vertical = 2.dp)
                .then(if (role == Role.Switch) Modifier.clearAndSetSemantics {} else Modifier),
    ) {
        Text(
            text = text,
            color = foreground,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun SideravenBrowserMenuNewIndicator() {
    val colors = sideravenMenuColors()
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier =
            Modifier
                .clip(RoundedCornerShape(50))
                .background(colors.active)
                .padding(horizontal = 7.dp, vertical = 2.dp),
    ) {
        Text(
            text = stringResource(menuR.string.mozac_menu_item_new_indicator_label),
            color = scheme.onPrimary,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun SideravenBrowserMenuActionButton(
    action: MenuItemActionButton,
    onEvent: (MenuEvent) -> Unit,
    customising: Boolean = false,
) {
    val colors = sideravenMenuColors()
    val enabled = action.state != MenuItemState.DISABLED && !customising
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val description = action.contentDescription.value
    if (action.showDivider) {
        Box(
            modifier =
                Modifier
                    .padding(vertical = 8.dp)
                    .width(1.dp)
                    .height(26.dp)
                    .background(colors.border),
        )
    }
    Box(
        modifier =
            Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(SideravenMenuTokens.RowCorner))
                .background(if (pressed && enabled) colors.rowPressed else Color.Transparent)
                .then(
                    if (enabled) {
                        Modifier.clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            role = Role.Button,
                            onClick = { onEvent(action.onClickEvent) },
                        )
                    } else {
                        Modifier
                    },
                )
                .semantics(mergeDescendants = true) {
                    contentDescription = description
                    if (!enabled) {
                        disabled()
                    }
                    role = Role.Button
                },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(action.icon),
            contentDescription = null,
            modifier = Modifier.size(22.dp),
            tint = menuSecondaryColor(action.state),
        )
    }
}

@Composable
private fun SideravenBrowserMenuStandardRow(
    item: StandardMenuItem,
    index: Int?,
    onEvent: (MenuEvent) -> Unit,
    indent: Dp = 0.dp,
    customising: Boolean = false,
) {
    val colors = sideravenMenuColors()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val enabled = item.state != MenuItemState.DISABLED
    val title = item.title.text.value
    val summary = item.summary
    val badgeText = item.badge?.text?.value
    val description = item.contentDescription?.value
    val contentColor = menuContentColor(item.state)
    val secondaryColor = menuSecondaryColor(item.state)
    val shape = RoundedCornerShape(SideravenMenuTokens.RowCorner)
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = SideravenMenuTokens.RowMinHeight)
                .clip(shape)
                .background(if (pressed && enabled) colors.rowPressed else Color.Transparent),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier =
                Modifier
                    .weight(1f)
                    .heightIn(min = SideravenMenuTokens.RowMinHeight)
                    .then(
                        if (customising) {
                            Modifier
                        } else {
                            Modifier.sideravenBrowserMenuClick(
                                state = item.state,
                                role = item.role,
                                interactionSource = interactionSource,
                                onClick = item.onClickEvent?.let { event -> { onEvent(event) } },
                                onLongClick = item.onLongClickEvent?.let { event -> { onEvent(event) } },
                            )
                        },
                    )
                    .semantics(mergeDescendants = !customising) {
                        index?.let {
                            collectionItemInfo =
                                CollectionItemInfo(
                                    rowIndex = it,
                                    rowSpan = 1,
                                    columnIndex = 0,
                                    columnSpan = 1,
                                )
                        }
                        description?.let { contentDescription = it }
                        if (item.role == Role.Switch) {
                            badgeText?.let { stateDescription = it }
                        }
                        if (!enabled) {
                            disabled()
                            if (item.onClickEvent != null) role = item.role
                        }
                    }
                    .padding(
                        start = SideravenMenuTokens.RowHorizontalPadding + indent,
                        end = SideravenMenuTokens.RowHorizontalPadding,
                        top = SideravenMenuTokens.RowVerticalPadding,
                        bottom = SideravenMenuTokens.RowVerticalPadding,
                    ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SideravenBrowserMenuLeadingIcon(icon = item.icon, state = item.state)
            Spacer(Modifier.width(SideravenMenuTokens.LeadingIconGap))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style =
                        MaterialTheme.typography.bodyMedium.copy(
                            fontSize = SideravenMenuTokens.TitleSize,
                            lineHeight = SideravenMenuTokens.TitleLineHeight,
                        ),
                    color = contentColor,
                    maxLines = item.title.maxLines,
                    overflow = TextOverflow.Ellipsis,
                )
                if (summary != null) {
                    Spacer(Modifier.heightIn(min = 2.dp))
                    Text(
                        text = summary.text.value,
                        style =
                            MaterialTheme.typography.bodySmall.copy(
                                fontSize = SideravenMenuTokens.SupportingSize,
                                lineHeight = SideravenMenuTokens.SupportingLineHeight,
                            ),
                        color = menuSecondaryColor(summary.state),
                        maxLines = summary.maxLines,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (item.showNewIndicator) {
                Spacer(Modifier.width(6.dp))
                SideravenBrowserMenuNewIndicator()
            }
            item.badge?.let { badge ->
                Spacer(Modifier.width(6.dp))
                SideravenBrowserMenuBadge(badge = badge, role = item.role)
            }
            item.trailingIcon?.let { trailing ->
                Spacer(Modifier.width(6.dp))
                Icon(
                    painter = painterResource(trailing),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = secondaryColor,
                )
            }
        }
        item.actionButton?.let { action ->
            SideravenBrowserMenuActionButton(action = action, onEvent = onEvent, customising = customising)
        }
    }
}

@Composable
private fun SideravenBrowserMenuExpandableRow(
    item: ExpandableMenuItem,
    index: Int?,
    onEvent: (MenuEvent) -> Unit,
    onShownEvent: (MenuEvent) -> Unit,
    customising: Boolean = false,
) {
    val colors = sideravenMenuColors()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val enabled = item.state != MenuItemState.DISABLED
    var expanded by remember { mutableStateOf(false) }
    val title = item.title.text.value
    val summary = item.summary
    val description = item.contentDescription?.value
    val contentColor = menuContentColor(item.state)
    val secondaryColor = menuSecondaryColor(item.state)
    val expandedLabel = stringResource(fenixR.string.sideraven_expanded)
    val collapsedLabel = stringResource(fenixR.string.sideraven_collapsed)
    val submenuShownEvents = remember(item) { item.subMenuItems.mapNotNull { it.onShownEvent } }
    LaunchedEffect(expanded, submenuShownEvents) {
        if (expanded) submenuShownEvents.forEach(onShownEvent)
    }
    val chevronRotation by
        animateFloatAsState(
            targetValue = if (expanded) 180f else 0f,
            animationSpec = androidx.compose.animation.core.tween(SideravenMotion.CHEVRON_ROTATE_MS),
            label = "browserMenuExpandableChevron",
        )
    val shape = RoundedCornerShape(SideravenMenuTokens.RowCorner)
    Column(modifier = Modifier.fillMaxWidth()) {
        if (!item.hideOnExpand || !expanded) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = SideravenMenuTokens.RowMinHeight)
                        .clip(shape)
                        .background(if (pressed && enabled) colors.rowPressed else Color.Transparent),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier =
                        Modifier
                            .weight(1f)
                            .heightIn(min = SideravenMenuTokens.RowMinHeight)
                            .then(
                                if (customising) {
                                    Modifier
                                } else {
                                    Modifier.sideravenBrowserMenuClick(
                                        state = item.state,
                                        role = item.role,
                                        interactionSource = interactionSource,
                                        onClick = {
                                            expanded = !expanded
                                            onEvent(item.onClickEvent)
                                        },
                                        onLongClick = item.onLongClickEvent?.let { event -> { onEvent(event) } },
                                    )
                                },
                            )
                            .semantics(mergeDescendants = !customising) {
                                index?.let {
                                    collectionItemInfo =
                                        CollectionItemInfo(
                                            rowIndex = it,
                                            rowSpan = 1,
                                            columnIndex = 0,
                                            columnSpan = 1,
                                        )
                                }
                                description?.let { contentDescription = it }
                                stateDescription = if (expanded) expandedLabel else collapsedLabel
                                role = item.role
                                if (!enabled) disabled()
                            }
                            .padding(
                                horizontal = SideravenMenuTokens.RowHorizontalPadding,
                                vertical = SideravenMenuTokens.RowVerticalPadding,
                            ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SideravenBrowserMenuLeadingIcon(icon = item.icon, state = item.state)
                    Spacer(Modifier.width(SideravenMenuTokens.LeadingIconGap))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style =
                                MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = SideravenMenuTokens.TitleSize,
                                    lineHeight = SideravenMenuTokens.TitleLineHeight,
                                ),
                            color = contentColor,
                            maxLines = item.title.maxLines,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (summary != null) {
                            Spacer(Modifier.heightIn(min = 2.dp))
                            Text(
                                text = summary.text.value,
                                style =
                                    MaterialTheme.typography.bodySmall.copy(
                                        fontSize = SideravenMenuTokens.SupportingSize,
                                        lineHeight = SideravenMenuTokens.SupportingLineHeight,
                                    ),
                                color = menuSecondaryColor(summary.state),
                                maxLines = summary.maxLines,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (item.showNewIndicator) {
                        Spacer(Modifier.width(6.dp))
                        SideravenBrowserMenuNewIndicator()
                    }
                    item.badge?.let { badge ->
                        Spacer(Modifier.width(6.dp))
                        SideravenBrowserMenuBadge(badge = badge, role = item.role)
                    }
                    Spacer(Modifier.width(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        item.actionButtonText?.let { text ->
                            Text(
                                text = text.value,
                                color = colors.supportingText,
                                fontSize = 12.sp,
                                maxLines = 1,
                            )
                        }
                        Icon(
                            painter = painterResource(iconsR.drawable.mozac_ic_chevron_down_24),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp).graphicsLayer { rotationZ = chevronRotation },
                            tint = secondaryColor,
                        )
                    }
                }
            }
        }
        if (expanded) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                item.subMenuItems.forEachIndexed { subIndex, subItem ->
                    key(subIndex) {
                        SideravenBrowserMenuStandardRow(
                            item = subItem,
                            index = null,
                            onEvent = onEvent,
                            indent = SideravenMenuTokens.NestedIndent,
                            customising = customising,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SideravenBrowserMenuBanner(
    item: BannerMenuItem,
    onEvent: (MenuEvent) -> Unit,
    customising: Boolean = false,
) {
    val colors = sideravenMenuColors()
    val title = item.title.text.value
    val summary = item.summary.text.value
    val dismissLabel = stringResource(menuR.string.mozac_menu_banner_dismiss_description)
    val painter = rememberMenuIconPainter(item.icon)
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(SideravenMenuTokens.RowCorner))
                .background(colors.rowPressed)
                .then(
                    if (customising) {
                        Modifier
                    } else {
                        Modifier.clickable(role = Role.Button, onClick = { onEvent(item.onClickEvent) })
                    },
                )
                .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painter = painter,
                contentDescription = null,
                modifier = Modifier.size(48.dp),
                tint = Color.Unspecified,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f).padding(end = 32.dp)) {
                Text(
                    text = title,
                    style =
                        MaterialTheme.typography.bodyMedium.copy(
                            fontSize = SideravenMenuTokens.TitleSize,
                            lineHeight = SideravenMenuTokens.TitleLineHeight,
                        ),
                    color = colors.text,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.heightIn(min = 2.dp))
                Text(
                    text = summary,
                    style =
                        MaterialTheme.typography.bodySmall.copy(
                            fontSize = SideravenMenuTokens.SupportingSize,
                            lineHeight = SideravenMenuTokens.SupportingLineHeight,
                        ),
                    color = colors.supportingText,
                    maxLines = item.summary.maxLines,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Box(
            modifier =
                Modifier
                    .align(Alignment.TopEnd)
                    .size(40.dp)
                    .clip(CircleShape)
                    .then(
                        if (customising) {
                            Modifier
                        } else {
                            Modifier.clickable(role = Role.Button, onClick = { onEvent(item.onDismissEvent) })
                        },
                    )
                    .semantics { contentDescription = dismissLabel },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(iconsR.drawable.mozac_ic_cross_24),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = colors.supportingText,
            )
        }
    }
}

@Composable
private fun SideravenBrowserMenuAttribution(attribution: MenuAttribution) {
    val colors = sideravenMenuColors()
    val title = attribution.title.value
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        attribution.icon?.let { icon ->
            Icon(
                painter = rememberMenuIconPainter(icon),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = if (icon is MenuItemIconRes) colors.supportingText else Color.Unspecified,
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = title,
            color = colors.supportingText,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
