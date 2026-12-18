/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import androidx.test.ext.junit.runners.AndroidJUnit4
import mozilla.components.browser.state.action.TabListAction
import mozilla.components.browser.state.state.createTab
import mozilla.components.browser.state.store.BrowserStore
import mozilla.components.feature.tabs.TabsUseCases
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import pt.dweep.sideraven.ui.SidebarDropRow
import pt.dweep.sideraven.ui.SidebarTabDrop
import pt.dweep.sideraven.ui.classifySidebarTabDrop

/** Dragging an inactive tab onto an active row starts a split (ticket 15). */
@RunWith(AndroidJUnit4::class)
class InactiveTabDropTest {
    @Before
    fun setUp() {
        SplitView.attach(SplitGroupStore(InMemorySettingsBackend()))
    }

    @After
    fun tearDown() {
        SplitView.dissolve()
    }

    private val rows =
        listOf(
            SidebarDropRow(tabId = "b", inactive = false, offset = 0f, size = 48f),
            SidebarDropRow(tabId = "c", inactive = false, offset = 50f, size = 48f),
            SidebarDropRow(tabId = "old", inactive = true, offset = 150f, size = 48f),
        )

    @Test
    fun `inactive tab dropped onto an active row classifies as a split with active first`() {
        assertEquals(
            SidebarTabDrop.Split(inactiveTabId = "old", activeTabId = "c"),
            classifySidebarTabDrop(
                draggedTabId = "old",
                draggedInactive = true,
                droppedY = 70f,
                rows = rows,
                inactiveHeaderY = 120f,
                inactiveEndY = 198f,
                bottomUp = false,
            ),
        )
    }

    @Test
    fun `inactive tab dropped in the active area but not on a row keeps reactivating`() {
        assertEquals(
            SidebarTabDrop.Reactivate("old"),
            classifySidebarTabDrop(
                draggedTabId = "old",
                draggedInactive = true,
                droppedY = 110f,
                rows = rows,
                inactiveHeaderY = 120f,
                inactiveEndY = 198f,
                bottomUp = false,
            ),
        )
    }

    @Test
    fun `inactive tab dropped in its own section does nothing`() {
        assertEquals(
            SidebarTabDrop.None,
            classifySidebarTabDrop(
                draggedTabId = "old",
                draggedInactive = true,
                droppedY = 170f,
                rows = rows,
                inactiveHeaderY = 120f,
                inactiveEndY = 198f,
                bottomUp = false,
            ),
        )
    }

    @Test
    fun `bottom-up inactive reactivation still uses the end of its section`() {
        assertEquals(
            SidebarTabDrop.Reactivate("old"),
            classifySidebarTabDrop(
                draggedTabId = "old",
                draggedInactive = true,
                droppedY = 220f,
                rows = rows,
                inactiveHeaderY = 120f,
                inactiveEndY = 198f,
                bottomUp = true,
            ),
        )
    }

    @Test
    fun `dragging an active tab onto an active row stays a reorder`() {
        assertEquals(
            SidebarTabDrop.Reorder(draggedTabId = "b", targetTabId = "c", movedDown = true),
            classifySidebarTabDrop(
                draggedTabId = "b",
                draggedInactive = false,
                droppedY = 70f,
                rows = rows,
                inactiveHeaderY = 120f,
                inactiveEndY = 198f,
                bottomUp = false,
            ),
        )
        assertEquals(
            SidebarTabDrop.Reorder(draggedTabId = "c", targetTabId = "b", movedDown = false),
            classifySidebarTabDrop(
                draggedTabId = "c",
                draggedInactive = false,
                droppedY = 20f,
                rows = rows,
                inactiveHeaderY = 120f,
                inactiveEndY = 198f,
                bottomUp = false,
            ),
        )
    }

    @Test
    fun `an active tab dragged onto the inactive section does not reorder or split`() {
        assertEquals(
            SidebarTabDrop.None,
            classifySidebarTabDrop(
                draggedTabId = "b",
                draggedInactive = false,
                droppedY = 170f,
                rows = rows,
                inactiveHeaderY = 120f,
                inactiveEndY = 198f,
                bottomUp = false,
            ),
        )
    }

    private fun store(): BrowserStore =
        BrowserStore().apply {
            listOf("a", "b", "c", "old").forEach { id ->
                dispatch(TabListAction.AddTabAction(createTab("https://$id.example", title = id, id = id)))
            }
            dispatch(TabListAction.SelectTabAction("a"))
        }

    private fun state(
        store: BrowserStore,
        panes: List<String> = emptyList(),
    ) = store.state.toSidebarUiState(
        isPrivate = false,
        tier = SidebarTier.Tablet,
        screen = SidebarScreen.Browser,
        splitPaneIds = panes,
    )

    @Test
    fun `handler SplitWithTab with an active first tab starts the split focused on the active row and gathers the dragged tab`() {
        val store = store()
        val tabs = TabsUseCases(store)
        val handler =
            SidebarIntentHandler(
                selectTab = { id -> store.dispatch(TabListAction.SelectTabAction(id)) },
                openNewTab = {},
                splitWithTab = { tabId, firstTabId, orientation ->
                    val first = firstTabId ?: store.state.selectedTabId ?: return@SidebarIntentHandler
                    startSplitFromSidebar(
                        firstTabId = first,
                        secondTabId = tabId,
                        currentSelectedTabId = store.state.selectedTabId,
                        selectTab = { id -> store.dispatch(TabListAction.SelectTabAction(id)) },
                        moveTab = { id, target, placeAfter -> tabs.moveTabs(listOf(id), target, placeAfter) },
                        orientation = orientation,
                    )
                },
            )

        handler.handle(SidebarIntent.SplitWithTab(tabId = "old", firstTabId = "b"), state(store))

        assertEquals(listOf("b", "old"), SplitView.group.value?.paneIds)
        assertEquals("b", store.state.selectedTabId)
        val displayed = state(store, listOf("b", "old")).tabs
        val order = displayed.map { it.id }
        assertEquals(order.indexOf("b") + 1, order.indexOf("old"))
        assertTrue(state(store, listOf("b", "old")).splitDisplayed)
    }

    @Test
    fun `handler SplitWithTab focused dragged first keeps it selected and puts the target second`() {
        val store = store()
        val tabs = TabsUseCases(store)
        val handler =
            SidebarIntentHandler(
                selectTab = { id -> store.dispatch(TabListAction.SelectTabAction(id)) },
                openNewTab = {},
                splitWithTab = { tabId, firstTabId, orientation ->
                    val first = firstTabId ?: store.state.selectedTabId ?: return@SidebarIntentHandler
                    startSplitFromSidebar(
                        firstTabId = first,
                        secondTabId = tabId,
                        currentSelectedTabId = store.state.selectedTabId,
                        selectTab = { id -> store.dispatch(TabListAction.SelectTabAction(id)) },
                        moveTab = { id, target, placeAfter -> tabs.moveTabs(listOf(id), target, placeAfter) },
                        orientation = orientation,
                    )
                },
            )

        handler.handle(SidebarIntent.SplitWithTab(tabId = "b", firstTabId = "a"), state(store))

        assertEquals(listOf("a", "b"), SplitView.group.value?.paneIds)
        assertEquals("a", store.state.selectedTabId)
        val displayed = state(store, listOf("a", "b")).tabs
        val order = displayed.map { it.id }
        assertEquals(order.indexOf("a") + 1, order.indexOf("b"))
        assertTrue(state(store, listOf("a", "b")).splitDisplayed)
    }
}
