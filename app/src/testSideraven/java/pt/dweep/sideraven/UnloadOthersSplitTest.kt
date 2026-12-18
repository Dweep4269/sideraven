/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import androidx.test.ext.junit.runners.AndroidJUnit4
import mozilla.components.browser.state.action.TabListAction
import mozilla.components.browser.state.state.BrowserState
import mozilla.components.browser.state.state.createTab
import mozilla.components.browser.state.store.BrowserStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Ticket 17: Unload Others on any entry sleeps only the non-pane tabs; the group (two or three
 * panes, displayed or waiting) is neither dissolved nor changed by the suspend actions.
 */
@RunWith(AndroidJUnit4::class)
class UnloadOthersSplitTest {
    private val leaving = mutableListOf<String>()

    private val pane =
        object : SplitPaneListener {
            override fun pinPanes(group: SplitGroup) = Unit

            override fun unpinPanes() = Unit

            override fun onTabsLeaving(tabIds: Collection<String>) {
                leaving += tabIds
                if (tabIds.any { it in SplitView.tabIds() }) SplitView.dissolve()
            }

            override fun onActionApplied() = Unit
        }

    @Before
    fun setUp() {
        SplitView.attach(SplitGroupStore(InMemorySettingsBackend()))
        SplitPanes.active = pane
    }

    @After
    fun tearDown() {
        SplitPanes.active = null
        SplitView.dissolve()
    }

    private fun store(
        ids: List<String>,
        selected: String = "a",
    ): BrowserStore =
        BrowserStore(
            BrowserState(
                tabs = ids.map { createTab("https://$it.example", id = it) },
                selectedTabId = selected,
            ),
            middleware = listOf(SplitPaneMiddleware(isMainThread = { true })),
        )

    private fun handler(
        store: BrowserStore,
        slept: MutableList<String>,
    ) = SidebarIntentHandler(
        selectTab = {},
        openNewTab = {},
        sleepTabs = { ids ->
            slept += ids
            // What the app's suspend actions lead to: the split is told these tabs are leaving.
            pane.onTabsLeaving(ids)
        },
    )

    private fun state(store: BrowserStore) =
        store.state.toSidebarUiState(
            isPrivate = false,
            tier = SidebarTier.Tablet,
            screen = SidebarScreen.Browser,
            splitPaneIds = SplitView.tabIds().toList(),
        )

    @Test
    fun `WHEN Unload others runs in a two-pane split THEN only the other non-pane tabs sleep and the pair stays`() {
        val store = store(listOf("a", "b", "c", "d"))
        SplitView.start("a", "b")
        val before = SplitView.group.value
        val slept = mutableListOf<String>()

        handler(store, slept).handle(SidebarIntent.UnloadOthers(UnloadOthersFrom.Tab("c")), state(store))

        assertEquals(listOf("d"), slept)
        assertEquals(listOf("d"), leaving)
        assertEquals(before, SplitView.group.value)
        assertEquals(listOf("a", "b", "c", "d"), store.state.tabs.map { it.id })
        assertEquals("a", store.state.selectedTabId)
    }

    @Test
    fun `WHEN Unload others is chosen from an unfocused pane menu THEN both panes stay and the other tabs sleep`() {
        val store = store(listOf("a", "b", "c", "d"))
        SplitView.start("a", "b")
        val before = SplitView.group.value
        val slept = mutableListOf<String>()

        handler(store, slept).handle(SidebarIntent.UnloadOthers(UnloadOthersFrom.Tab("b")), state(store))

        assertEquals(listOf("d", "c"), slept)
        assertEquals(listOf("d", "c"), leaving)
        assertEquals(before, SplitView.group.value)
        assertEquals(listOf("a", "b", "c", "d"), store.state.tabs.map { it.id })
    }

    @Test
    fun `WHEN Unload others runs in a three-pane split THEN all three panes stay and the rest sleep`() {
        val store = store(listOf("a", "b", "c", "d", "e"))
        SplitView.start("a", "b")
        SplitView.addPane("c")
        val before = SplitView.group.value
        val slept = mutableListOf<String>()

        handler(store, slept).handle(SidebarIntent.UnloadOthers(UnloadOthersFrom.Tab("d")), state(store))

        assertEquals(listOf("e"), slept)
        assertEquals(listOf("e"), leaving)
        val after = SplitView.group.value
        assertEquals(before, after)
        assertEquals(listOf("a", "b", "c"), after?.paneIds)
        assertEquals(listOf("a", "b", "c", "d", "e"), store.state.tabs.map { it.id })
    }

    @Test
    fun `WHEN the split is hidden THEN Unload others keeps its waiting pane tabs and only sleeps others`() {
        val store = store(listOf("a", "b", "c", "d"))
        SplitView.start("a", "b")
        store.dispatch(TabListAction.SelectTabAction("d"))
        val before = SplitView.group.value
        val slept = mutableListOf<String>()

        handler(store, slept).handle(SidebarIntent.UnloadOthers(UnloadOthersFrom.Tab("a")), state(store))

        assertEquals(listOf("c"), slept)
        assertEquals(listOf("c"), leaving)
        assertEquals(before, SplitView.group.value)
        assertEquals(listOf("a", "b", "c", "d"), store.state.tabs.map { it.id })
        assertNotNull(store.state.tabs.firstOrNull { it.id == "a" })
    }

    @Test
    fun `WHEN a hidden split's Space is unloaded THEN the Space targets skip its pane tabs and the selected tab`() {
        SplitView.start("a", "b")
        assertEquals(
            listOf("c"),
            unloadSpaceTargets(
                tabsInSpace = listOf("a", "b", "c", "d"),
                selectedTabId = "d",
                splitPaneIds = SplitView.tabIds(),
            ),
        )
        assertEquals(listOf("a", "b"), SplitView.group.value?.paneIds)
    }
}
