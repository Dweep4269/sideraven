/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.content.Context
import androidx.navigation.NavDirections
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import mozilla.components.compose.base.text.Text as MenuText
import mozilla.components.compose.menu.data.MenuItem
import mozilla.components.compose.menu.data.StandardMenuItem
import mozilla.components.compose.menu.ui.MenuItemIconRes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.fenix.R
import org.mozilla.fenix.components.menu.CustomizedMenuInfo
import org.mozilla.fenix.components.menu.MenuHost
import org.mozilla.fenix.components.menu.MenuTarget
import org.mozilla.fenix.components.menu.configuration.BrowserMenuConfiguration
import org.mozilla.fenix.components.menu.configuration.FenixMenuItem
import org.mozilla.fenix.components.menu.configuration.HomeMenuConfiguration
import org.mozilla.fenix.components.menu.configuration.MenuPresentationMode
import org.mozilla.fenix.components.menu.reconciledWith
import mozilla.components.ui.icons.R as iconsR

/** Sideraven's entries in the unified 3-dot menu (menu 03). */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class SideravenMenuItemProviderTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun scope() = CoroutineScope(UnconfinedTestDispatcher())

    private fun storeWith(
        syncedTabs: ControlPlace = ControlPlace.InMenu,
        toggle: ControlPlace = ControlPlace.InSidebar,
        layoutButton: ControlPlace = ControlPlace.InSidebar,
    ): InMemorySidebarModeStore =
        InMemorySidebarModeStore().apply {
            syncedTabsPlace.set(syncedTabs)
            togglePlace.set(toggle)
            layoutButtonPlace.set(layoutButton)
        }

    private fun provider(
        link: SidebarMenuLink?,
        store: InMemorySidebarModeStore,
        target: MenuTarget = MenuTarget.BrowserTab,
        openSyncedTabs: (Context) -> Unit = {},
    ) = SideravenMenuItemProvider(
        context = context,
        link = link,
        modeStore = store,
        scope = scope(),
        target = target,
        openSyncedTabs = openSyncedTabs,
    )

    private fun StandardMenuItem.titleResource(): Int = (title.text as MenuText.Resource).value

    private fun StandardMenuItem.iconResource(): Int = (icon as MenuItemIconRes).iconRes

    @Test
    fun `all four entries appear in order with their labels and icons`() {
        val link = SidebarMenuLink().apply {
            publish(
                SidebarMenuInfo(
                    nextMode = SidebarMode.Collapsed,
                    layoutMovable = true,
                    chosenLayout = AddressBarLayout.Top,
                    mode = SidebarMode.Collapsed,
                    arrangeable = true,
                ),
            )
        }
        val provider =
            provider(
                link = link,
                store = storeWith(ControlPlace.InMenu, ControlPlace.InMenu, ControlPlace.InMenu),
            )

        val items = provider.itemsFlow.value.filterIsInstance<StandardMenuItem>()
        assertEquals(4, items.size)
        assertEquals(
            listOf(
                R.string.sideraven_synced_tabs,
                R.string.sideraven_collapse_sidebar,
                R.string.sideraven_layout_to_sidebar,
                R.string.sideraven_arrange_sidebar,
            ),
            items.map { it.titleResource() },
        )
        assertEquals(
            listOf(
                R.drawable.sideraven_ic_synced_tabs_24,
                R.drawable.sideraven_ic_sidebar_collapsed_24,
                R.drawable.sideraven_ic_address_in_sidebar_24,
                iconsR.drawable.mozac_ic_edit_24,
            ),
            items.map { it.iconResource() },
        )
        items.forEach { item ->
            assertNotNull(item.onClickEvent)
            assertTrue(provider.handles(item.onClickEvent!!))
        }
    }

    @Test
    fun `entries follow ControlPlaces and Sidebar info and react to updates`() {
        val link = SidebarMenuLink().apply {
            publish(SidebarMenuInfo(nextMode = SidebarMode.Persistent, layoutMovable = true, chosenLayout = AddressBarLayout.Sidebar))
        }
        val store = storeWith(syncedTabs = ControlPlace.InMenu, toggle = ControlPlace.InMenu, layoutButton = ControlPlace.InMenu)
        val provider = provider(link = link, store = store)

        assertEquals(
            listOf(SideravenMenuEntry.SyncedTabs, SideravenMenuEntry.ChangeSidebarMode, SideravenMenuEntry.MoveAddressBar),
            provider.itemsFlow.value.filterIsInstance<StandardMenuItem>().map { it.titleResource() }.map { resource ->
                when (resource) {
                    R.string.sideraven_synced_tabs -> SideravenMenuEntry.SyncedTabs
                    R.string.sideraven_expand_sidebar -> SideravenMenuEntry.ChangeSidebarMode
                    R.string.sideraven_layout_to_top -> SideravenMenuEntry.MoveAddressBar
                    else -> error("unexpected $resource")
                }
            },
        )

        link.publish(SidebarMenuInfo(nextMode = SidebarMode.AutoHide, layoutMovable = true, chosenLayout = AddressBarLayout.Top))
        assertEquals(
            listOf(R.string.sideraven_synced_tabs, R.string.sideraven_autohide_sidebar, R.string.sideraven_layout_to_sidebar),
            provider.itemsFlow.value.filterIsInstance<StandardMenuItem>().map { it.titleResource() },
        )

        link.publish(null)
        assertEquals(listOf(R.string.sideraven_synced_tabs), provider.itemsFlow.value.filterIsInstance<StandardMenuItem>().map { it.titleResource() })
    }

    @Test
    fun `without a Sidebar or with the controls in the Sidebar no Sidebar entries are offered`() {
        val link = SidebarMenuLink().apply { publish(SidebarMenuInfo(nextMode = null, layoutMovable = false, mode = SidebarMode.Persistent)) }
        val none = provider(link = link, store = storeWith(syncedTabs = ControlPlace.InSidebar))
        assertTrue(none.itemsFlow.value.isEmpty())

        val nullLink = provider(link = null, store = storeWith(syncedTabs = ControlPlace.InSidebar))
        assertTrue(nullLink.itemsFlow.value.isEmpty())
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `regular entries choose the entry on the link and dismiss the menu`() =
        runTest(UnconfinedTestDispatcher()) {
            val link = SidebarMenuLink().apply {
                publish(
                    SidebarMenuInfo(
                        nextMode = SidebarMode.Collapsed,
                        layoutMovable = true,
                        chosenLayout = AddressBarLayout.Top,
                        mode = SidebarMode.Collapsed,
                        arrangeable = true,
                    ),
                )
            }
            val provider =
                provider(
                    link = link,
                    store = storeWith(ControlPlace.InMenu, ControlPlace.InMenu, ControlPlace.InMenu),
                )
            val received = mutableListOf<SidebarIntent>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                link.requests.collect { received += it }
            }
            val items = provider.itemsFlow.value.filterIsInstance<StandardMenuItem>()
            val host = RecordingMenuHost()

            listOf(1, 2, 3).forEach { index ->
                provider.onEvent(items[index].onClickEvent!!, host)
            }

            assertEquals(
                listOf(SidebarIntent.ToggleMode, SidebarIntent.ToggleAddressBarLayout, SidebarIntent.StartArranging),
                received,
            )
            assertEquals(3, host.dismisses)
        }

    @Test
    fun `Synced Tabs opens Fenix's synced-tabs page directly and dismisses the menu`() {
        var opened: Context? = null
        val link = SidebarMenuLink().apply { publish(SidebarMenuInfo(nextMode = SidebarMode.Collapsed)) }
        val provider =
            provider(
                link = link,
                store = storeWith(syncedTabs = ControlPlace.InMenu),
                openSyncedTabs = { opened = it },
            )
        val item = provider.itemsFlow.value.filterIsInstance<StandardMenuItem>().first()
        val host = RecordingMenuHost()

        provider.onEvent(item.onClickEvent!!, host)

        assertEquals(context, opened)
        assertEquals(1, host.dismisses)
        assertFalse(link.choose(SideravenMenuEntry.SyncedTabs))
    }

    @Test
    fun `the provider ignores events it does not own`() {
        val provider = provider(link = null, store = storeWith())
        val foreign = object : mozilla.components.compose.menu.store.MenuEvent {}

        assertFalse(provider.handles(foreign))
        val host = RecordingMenuHost()
        provider.onEvent(foreign, host)
        assertEquals(0, host.dismisses)
    }

    @Test
    fun `customize menu target shows a preview item for the Sideraven section`() {
        val provider = provider(link = null, store = storeWith(), target = MenuTarget.CustomizeMenu)
        val items = provider.itemsFlow.value
        assertEquals(1, items.size)
        val item = items.single() as StandardMenuItem
        assertEquals(R.string.sideraven_synced_tabs, item.titleResource())
        assertEquals(R.drawable.sideraven_ic_synced_tabs_24, item.iconResource())
        assertEquals(null, item.onClickEvent)
    }

    @Test
    fun `browser menu configuration includes the customizable sideraven row section`() {
        val section =
            BrowserMenuConfiguration.sections(isToolbarAtBottom = true, isExpandedToolbarEnabled = false)
                .single { it.id == BrowserMenuConfiguration.SIDERAVEN_ID }
        assertEquals(MenuPresentationMode.Row, section.presentationMode)
        assertEquals(listOf(FenixMenuItem.Sideraven), section.items)
        assertFalse(BrowserMenuConfiguration.SIDERAVEN_ID in BrowserMenuConfiguration.REQUIRED_SECTION_IDS)

        val homeSection = HomeMenuConfiguration.sections().single { it.id == HomeMenuConfiguration.SIDERAVEN_ID }
        assertEquals(MenuPresentationMode.Row, homeSection.presentationMode)
        assertEquals(listOf(FenixMenuItem.Sideraven), homeSection.items)
    }

    @Test
    fun `existing menu customizations get the sideraven section added or keep it hidden`() {
        val default = BrowserMenuConfiguration.defaultMenuInfo(isToolbarAtBottom = true, isExpandedToolbarEnabled = false)
        assertTrue(BrowserMenuConfiguration.SIDERAVEN_ID in default.visibleSectionIds)

        val oldSaved =
            CustomizedMenuInfo(
                visibleSectionIds = default.visibleSectionIds - BrowserMenuConfiguration.SIDERAVEN_ID,
                hiddenSectionIds = emptyList(),
            )
        val migrated = oldSaved.reconciledWith(default, BrowserMenuConfiguration.REQUIRED_SECTION_IDS)
        assertTrue(BrowserMenuConfiguration.SIDERAVEN_ID in migrated.visibleSectionIds)
        assertTrue(BrowserMenuConfiguration.SIDERAVEN_ID !in migrated.hiddenSectionIds)
        assertTrue(
            BrowserMenuConfiguration.sections(
                isToolbarAtBottom = true,
                isExpandedToolbarEnabled = false,
                customizationInfo = migrated,
            ).any { it.id == BrowserMenuConfiguration.SIDERAVEN_ID },
        )

        val hiddenSaved =
            CustomizedMenuInfo(
                visibleSectionIds = default.visibleSectionIds - BrowserMenuConfiguration.SIDERAVEN_ID,
                hiddenSectionIds = listOf(BrowserMenuConfiguration.SIDERAVEN_ID),
            )
        val keptHidden = hiddenSaved.reconciledWith(default, BrowserMenuConfiguration.REQUIRED_SECTION_IDS)
        assertTrue(BrowserMenuConfiguration.SIDERAVEN_ID in keptHidden.hiddenSectionIds)
        assertTrue(BrowserMenuConfiguration.SIDERAVEN_ID !in keptHidden.visibleSectionIds)
        assertTrue(
            BrowserMenuConfiguration.sections(
                isToolbarAtBottom = true,
                isExpandedToolbarEnabled = false,
                customizationInfo = keptHidden,
            ).none { it.id == BrowserMenuConfiguration.SIDERAVEN_ID },
        )
        assertEquals(
            listOf(BrowserMenuConfiguration.SIDERAVEN_ID),
            BrowserMenuConfiguration.hiddenSections(keptHidden).map { it.id },
        )
    }

    @Test
    fun `existing home menu customizations get the home sideraven section added on load`() {
        val default =
            CustomizedMenuInfo(
                visibleSectionIds = HomeMenuConfiguration.sections().map { it.id },
                hiddenSectionIds = emptyList(),
            )
        val oldSaved =
            CustomizedMenuInfo(
                visibleSectionIds = default.visibleSectionIds - HomeMenuConfiguration.SIDERAVEN_ID,
                hiddenSectionIds = emptyList(),
            )

        val migrated = oldSaved.reconciledWith(default, BrowserMenuConfiguration.REQUIRED_SECTION_IDS)

        assertTrue(HomeMenuConfiguration.SIDERAVEN_ID in migrated.visibleSectionIds)
        assertTrue(HomeMenuConfiguration.SIDERAVEN_ID !in migrated.hiddenSectionIds)
        assertEquals(default.visibleSectionIds, migrated.visibleSectionIds)
    }

    private class RecordingMenuHost : MenuHost {
        var dismisses = 0
        val navigations = mutableListOf<NavDirections>()
        var backTo = 0

        override fun dismiss() {
            dismisses++
        }

        override fun navigate(directions: NavDirections) {
            navigations += directions
        }

        override fun navigateBackTo(destinationId: Int): Boolean {
            backTo++
            return true
        }
    }
}
