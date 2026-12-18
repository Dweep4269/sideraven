/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui.menu

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.zIndex
import mozilla.components.compose.base.text.Text as MenuText
import mozilla.components.compose.menu.data.MenuItem
import mozilla.components.compose.menu.ui.MenuItemIconRes

/** Test tags for entering and exiting the menu's customise mode. */
internal object SideravenMenuTestTag {
    const val CUSTOMISE = "sideraven.menu.customise"
    const val DONE = "sideraven.menu.customiseDone"
    const val RESET = "sideraven.menu.resetOrder"
    const val HINT = "sideraven.menu.customiseHint"
    const val TILE_ICON = "sideraven.menu.tileIcon"
    const val CUSTOMISE_ICON = "sideraven.menu.customiseIcon"
}

/**
 * A menu item's stable identity for persisted ordering: its event (serialized without object
 * identity hashes), icon resource and title, so duplicate titles with different actions stay
 * distinct and the same action keeps its slot across menu rebuilds.
 */
internal fun menuItemIdentity(item: MenuItem): String {
    val event =
        item.onClickEvent?.toString()?.replace(HASH_SUFFIX, "") ?: "none"
    val icon =
        when (val icon = item.icon) {
            is MenuItemIconRes -> "res:${icon.iconRes}"
            null -> "none"
            else -> icon.javaClass.name
        }
    return "${item::class.simpleName.orEmpty()}|$event|$icon|${menuTextKey(item.title.text)}"
}

private fun menuTextKey(text: MenuText): String =
    when (text) {
        is MenuText.String -> text.value
        is MenuText.Resource -> "res:${text.value}:${text.args.joinToString(",")}"
    }

private val HASH_SUFFIX = Regex("@[0-9a-fA-F]+")

/** Sorts [items] by the ranks in [order], leaving unknown items in their default relative order. */
internal fun applyMenuOrder(
    items: List<MenuItem>,
    order: List<String>,
): List<MenuItem> {
    if (items.size < 2 || order.isEmpty()) return items
    val ranks = order.withIndex().associate { (index, key) -> key to index }
    return items
        .withIndex()
        .sortedWith(
            compareBy(
                { ranks[menuItemIdentity(it.value)] ?: Int.MAX_VALUE },
                { it.index },
            ),
        ).map { it.value }
}

/**
 * Puts [visibleKeys] (already in their current displayed order) into [currentOrder] with the
 * item at [from] moved to [to], keeping all other keys' relative order. Used for every menu grid
 * or row group while sharing one persisted order.
 */
internal fun moveMenuKeys(
    currentOrder: List<String>,
    visibleKeys: List<String>,
    from: Int,
    to: Int,
): List<String> {
    if (from !in visibleKeys.indices || to !in visibleKeys.indices || from == to) return currentOrder
    val moved = visibleKeys.toMutableList().apply { add(to, removeAt(from)) }
    val visibleSet = visibleKeys.toSet()
    val oldFirst = currentOrder.indexOfFirst { it in visibleSet }
    val rest = currentOrder.filterNot { it in visibleSet }.toMutableList()
    val insertAt = if (oldFirst >= 0) oldFirst.coerceAtMost(rest.size) else rest.size
    rest.addAll(insertAt, moved)
    return rest
}

/** Sorts [items] by the saved ranks within their own current menu section, then sections in [sectionOrder]. */
internal fun applyMenuOrderInSections(
    items: List<MenuItem>,
    order: List<String>,
    sectionOf: (MenuItem) -> String?,
    sectionOrder: List<String>,
): List<MenuItem> {
    if (items.size < 2) return items
    val sectionRanks = sectionOrder.withIndex().associate { (index, id) -> id to index }
    val itemRanks = order.withIndex().associate { (index, key) -> key to index }
    return items
        .withIndex()
        .sortedWith(
            compareBy(
                { entry -> sectionOf(entry.value)?.let { sectionRanks[it] } ?: Int.MAX_VALUE },
                { entry -> itemRanks[menuItemIdentity(entry.value)] ?: Int.MAX_VALUE },
                { entry -> entry.index },
            ),
        ).map { it.value }
}

/**
 * Makes a tile or row draggable to reorder while customising: the item follows the finger,
 * drops on whichever slot slot it lands nearest, and TalkBack gets the same move as custom actions.
 */
@Composable
internal fun Modifier.sideravenReorderItem(
    itemKey: String,
    index: Int,
    itemCount: Int,
    customising: Boolean,
    bounds: Map<Int, Rect>,
    onBounds: (Int, Rect) -> Unit,
    onMove: (Int, Int) -> Unit,
    moveEarlierLabel: String,
    moveLaterLabel: String,
    onDraggingChanged: (Boolean) -> Unit = {},
): Modifier {
    val latestBounds by rememberUpdatedState(bounds)
    val latestOnMove by rememberUpdatedState(onMove)
    val latestOnBounds by rememberUpdatedState(onBounds)
    val latestOnDraggingChanged by rememberUpdatedState(onDraggingChanged)
    val haptics = LocalHapticFeedback.current
    var drag by remember(itemKey) { mutableStateOf(Offset.Zero) }
    var dragging by remember(itemKey) { mutableStateOf(false) }
    if (!customising) return this
    val actions =
        buildList {
            if (index > 0) {
                add(
                    CustomAccessibilityAction(moveEarlierLabel) {
                        latestOnMove(index, index - 1)
                        true
                    },
                )
            }
            if (index < itemCount - 1) {
                add(
                    CustomAccessibilityAction(moveLaterLabel) {
                        latestOnMove(index, index + 1)
                        true
                    },
                )
            }
        }
    return this
        .zIndex(if (dragging) 10f else 0f)
        .graphicsLayer {
            translationX = drag.x
            translationY = drag.y
        }
        .onGloballyPositioned { coordinates ->
            if (!dragging) latestOnBounds(index, coordinates.boundsInRoot())
        }
        .pointerInput(itemKey, index) {
            detectDragGesturesAfterLongPress(
                onDragStart = {
                    dragging = true
                    drag = Offset.Zero
                    latestOnDraggingChanged(true)
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                },
                onDrag = { change, amount ->
                    change.consume()
                    drag += amount
                },
                onDragEnd = {
                    val start = latestBounds[index]
                    val target =
                        if (start != null) {
                            val end = start.center + drag
                            latestBounds.entries
                                .minByOrNull { (_, rect) -> (rect.center - end).getDistanceSquared() }
                                ?.key ?: index
                        } else {
                            index
                        }
                    drag = Offset.Zero
                    dragging = false
                    latestOnDraggingChanged(false)
                    if (target != index && target in 0 until itemCount) {
                        latestOnMove(index, target)
                    }
                },
                onDragCancel = {
                    drag = Offset.Zero
                    dragging = false
                    latestOnDraggingChanged(false)
                },
            )
        }
        .semantics(mergeDescendants = true) {
            customActions = actions
        }
}
