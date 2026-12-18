/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import mozilla.components.compose.base.text.Text
import mozilla.components.compose.menu.data.MenuItem
import mozilla.components.compose.menu.data.MenuItemTitle
import mozilla.components.compose.menu.data.StandardMenuItem
import mozilla.components.compose.menu.store.MenuEvent
import mozilla.components.compose.menu.ui.MenuItemIconRes
import mozilla.components.ui.icons.R as iconsR
import org.mozilla.fenix.R
import org.mozilla.fenix.components.menu.MenuHost
import org.mozilla.fenix.components.menu.MenuItemProvider
import org.mozilla.fenix.components.menu.MenuTarget

/** A menu event owned by Sideraven's four entries in Fenix's redesigned menu. */
data class SideravenMenuEvent(val entry: SideravenMenuEntry) : MenuEvent

/**
 * The four Sideraven entries in Fenix's customisable 3-dot menu: the Optional Controls placed In
 * the menu (Synced tabs, Change sidebar mode, Move address bar) plus Arrange sidebar in Collapsed
 * Mode. Each entry follows the same rules as [sideravenMenuEntries]; selecting one hands its
 * Sidebar intent to this window's [SidebarMenuLink] and closes the menu, while Synced tabs opens
 * Fenix's synced-tabs page directly.
 */
class SideravenMenuItemProvider(
    private val context: Context,
    private val link: SidebarMenuLink?,
    private val modeStore: SidebarModeStore,
    scope: CoroutineScope,
    private val target: MenuTarget = MenuTarget.BrowserTab,
    private val openSyncedTabs: (Context) -> Unit = { ctx ->
        SidebarMenu.activityOf(ctx)?.let(SidebarPageActions::openSyncedTabs)
    },
) : MenuItemProvider {
    private val placesFlow: Flow<ControlPlaces> =
        combine(
            modeStore.syncedTabsPlace.flow,
            modeStore.togglePlace.flow,
            modeStore.layoutButtonPlace.flow,
        ) { syncedTabs, toggle, layoutButton ->
            ControlPlaces(syncedTabs = syncedTabs, toggle = toggle, layoutButton = layoutButton)
        }

    private val initialPlaces =
        ControlPlaces(
            syncedTabs = modeStore.syncedTabsPlace.value,
            toggle = modeStore.togglePlace.value,
            layoutButton = modeStore.layoutButtonPlace.value,
        )

    override val itemsFlow: StateFlow<List<MenuItem>> =
        if (target == MenuTarget.CustomizeMenu) {
            MutableStateFlow(listOf(previewItem()))
        } else {
            val sidebarFlow: Flow<SidebarMenuInfo?> = link?.sidebar ?: flowOf(null)
            combine(placesFlow, sidebarFlow) { places, sidebar -> itemsFor(places, sidebar) }
                .stateIn(
                    scope = scope,
                    started = SharingStarted.Eagerly,
                    initialValue = itemsFor(initialPlaces, link?.sidebar?.value),
                )
        }

    override fun handles(event: MenuEvent): Boolean = event is SideravenMenuEvent

    override fun onEvent(event: MenuEvent, menu: MenuHost) {
        val entry = (event as? SideravenMenuEvent)?.entry ?: return
        when (entry) {
            SideravenMenuEntry.SyncedTabs -> {
                menu.dismiss()
                openSyncedTabs(context)
            }
            SideravenMenuEntry.ChangeSidebarMode,
            SideravenMenuEntry.MoveAddressBar,
            SideravenMenuEntry.ArrangeSidebar,
            -> {
                link?.choose(entry)
                menu.dismiss()
            }
        }
    }

    private fun itemsFor(
        places: ControlPlaces,
        sidebar: SidebarMenuInfo?,
    ): List<MenuItem> = sideravenMenuEntries(places, sidebar).map { itemFor(it, sidebar) }

    private fun itemFor(
        entry: SideravenMenuEntry,
        sidebar: SidebarMenuInfo?,
    ): StandardMenuItem {
        val (titleRes, iconRes) =
            when (entry) {
                SideravenMenuEntry.SyncedTabs ->
                    R.string.sideraven_synced_tabs to R.drawable.sideraven_ic_synced_tabs_24
                SideravenMenuEntry.ChangeSidebarMode ->
                    when (sidebar?.nextMode) {
                        SidebarMode.Persistent ->
                            R.string.sideraven_expand_sidebar to R.drawable.sideraven_ic_sidebar_persistent_24
                        SidebarMode.AutoHide ->
                            R.string.sideraven_autohide_sidebar to R.drawable.sideraven_ic_sidebar_autohide_24
                        else ->
                            R.string.sideraven_collapse_sidebar to R.drawable.sideraven_ic_sidebar_collapsed_24
                    }
                SideravenMenuEntry.MoveAddressBar -> {
                    val toToolbar = sidebar?.chosenLayout == AddressBarLayout.Sidebar
                    if (toToolbar) {
                        R.string.sideraven_layout_to_top to R.drawable.sideraven_ic_address_in_toolbar_24
                    } else {
                        R.string.sideraven_layout_to_sidebar to R.drawable.sideraven_ic_address_in_sidebar_24
                    }
                }
                SideravenMenuEntry.ArrangeSidebar ->
                    R.string.sideraven_arrange_sidebar to iconsR.drawable.mozac_ic_edit_24
            }
        return StandardMenuItem(
            title = MenuItemTitle(Text.Resource(titleRes)),
            icon = MenuItemIconRes(iconRes),
            onClickEvent = SideravenMenuEvent(entry),
        )
    }

    private fun previewItem(): StandardMenuItem =
        StandardMenuItem(
            title = MenuItemTitle(Text.Resource(R.string.sideraven_synced_tabs)),
            icon = MenuItemIconRes(R.drawable.sideraven_ic_synced_tabs_24),
        )
}
