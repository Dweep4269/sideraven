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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Stage B: the Sidebar's split group. The pair gathers at the first pane's row, joined by a
 * link mark whether the split is displayed or waiting, stays gathered while waiting, and a
 * reorder of a group tab dissolves the group.
 */
@RunWith(AndroidJUnit4::class)
class SplitSidebarGroupTest {
    @Before
    fun setUp() {
        SplitView.attach(SplitGroupStore(InMemorySettingsBackend()))
    }

    @After
    fun tearDown() {
        SplitView.dissolve()
    }

    /** A browser store whose tabs are added oldest-first, so its Tab List shows them reversed. */
    private fun store(
        vararg ids: String,
        selected: String = ids.first(),
    ): BrowserStore =
        BrowserStore().apply {
            ids.forEach { id ->
                dispatch(TabListAction.AddTabAction(createTab("https://$id.example", title = id, id = id)))
            }
            dispatch(TabListAction.SelectTabAction(selected))
        }

    private fun state(
        store: BrowserStore,
        paneIds: List<String> = emptyList(),
    ): SidebarUiState =
        store.state.toSidebarUiState(
            isPrivate = false,
            tier = SidebarTier.Tablet,
            screen = SidebarScreen.Browser,
            splitPaneIds = paneIds,
        )

    private fun rows(vararg ids: String) =
        ids.map { SidebarTab(id = it, title = it, url = "https://$it.example", icon = null, isSelected = false) }

    private fun handler(
        moved: MutableList<Triple<String, String, Boolean>>? = null,
    ) = SidebarIntentHandler(
        selectTab = {},
        openNewTab = {},
        moveTab = { tabId, targetTabId, placeAfter ->
            moved?.add(Triple(tabId, targetTabId, placeAfter))
        },
        dissolveSplit = { SplitView.dissolve() },
    )

    @Test
    fun `WHEN the pair is apart in the displayed list THEN the rows gather at the first pane with the second right below`() {
        val gathered = gatherSplitGroup(rows("d", "b", "c", "a", "e"), listOf("a", "b")) { it.id }

        assertEquals(listOf("d", "c", "a", "b", "e"), gathered.map { it.id })
    }

    @Test
    fun `WHEN the pair is already together THEN the displayed order is unchanged`() {
        val gathered = gatherSplitGroup(rows("d", "a", "b", "c"), listOf("a", "b")) { it.id }

        assertEquals(listOf("d", "a", "b", "c"), gathered.map { it.id })
    }

    @Test
    fun `GIVEN a group tab is missing from the displayed list THEN the list is unchanged`() {
        assertEquals(
            listOf("d", "a", "c"),
            gatherSplitGroup(rows("d", "a", "c"), listOf("a", "b")) { it.id }.map { it.id },
        )
        assertEquals(
            listOf("d", "b", "c"),
            gatherSplitGroup(rows("d", "b", "c"), listOf("a", "b")) { it.id }.map { it.id },
        )
    }

    @Test
    fun `WHEN the pair is apart in the store THEN the Sidebar gathers it and marks its active link and focus`() {
        // Store oldest-first [e, a, c, b, d]; the Tab List shows [d, b, c, a, e], selected a.
        val store = store("e", "a", "c", "b", "d", selected = "a")

        val ui = state(store, listOf("a", "b"))
        val tabs = ui.tabs

        assertEquals(listOf("d", "c", "a", "b", "e"), tabs.map { it.id })
        assertEquals(
            listOf(SplitConnector.None, SplitConnector.None, SplitConnector.Below, SplitConnector.Above, SplitConnector.None),
            tabs.map { it.splitConnector },
        )
        assertEquals(listOf(false, false, true, false, false), tabs.map { it.splitFocused })
        assertEquals(listOf(false, false, true, true, false), tabs.map { it.split })
        assertTrue(ui.splitDisplayed)
    }

    @Test
    fun `WHEN focus moves to the other pane THEN the highlight and focused flag move and the rows stay put`() {
        val store = store("e", "a", "c", "b", "d", selected = "b")

        val tabs = state(store, listOf("a", "b")).tabs

        assertEquals(listOf("d", "c", "a", "b", "e"), tabs.map { it.id })
        assertEquals(listOf(false, false, false, true, false), tabs.map { it.splitFocused })
        assertEquals(listOf(false, false, false, true, false), tabs.map { it.isSelected })
        assertEquals(SplitConnector.Below, tabs.first { it.id == "a" }.splitConnector)
        assertEquals(SplitConnector.Above, tabs.first { it.id == "b" }.splitConnector)
    }

    @Test
    fun `GIVEN a tab outside the group is selected THEN the rows stay gathered with a waiting link mark until a group tab returns`() {
        val store = store("e", "a", "c", "b", "d", selected = "d")
        val waitingState = state(store, listOf("a", "b"))
        val waiting = waitingState.tabs

        assertEquals(listOf("d", "c", "a", "b", "e"), waiting.map { it.id })
        assertFalse(waitingState.splitDisplayed)
        assertTrue(waiting.first { it.id == "a" }.split)
        assertTrue(waiting.first { it.id == "b" }.split)
        assertEquals(
            listOf(SplitConnector.Below, SplitConnector.Above),
            waiting.filter { it.split }.map { it.splitConnector },
        )
        assertEquals(SplitConnector.None, waiting.first { it.id == "d" }.splitConnector)
        assertTrue(waiting.none { it.splitFocused })

        store.dispatch(TabListAction.SelectTabAction("b"))
        val backState = state(store, listOf("a", "b"))
        val back = backState.tabs
        assertEquals(listOf("d", "c", "a", "b", "e"), back.map { it.id })
        assertTrue(backState.splitDisplayed)
        assertEquals(SplitConnector.Below, back.first { it.id == "a" }.splitConnector)
        assertEquals(SplitConnector.Above, back.first { it.id == "b" }.splitConnector)
        assertTrue(back.first { it.id == "b" }.splitFocused)
    }

    @Test
    fun `GIVEN no group THEN no row carries split group information`() {
        val store = store("e", "a", "c", "b", "d", selected = "a")

        val ui = state(store)
        val tabs = ui.tabs

        assertEquals(listOf("d", "b", "c", "a", "e"), tabs.map { it.id })
        assertFalse(ui.splitDisplayed)
        assertTrue(tabs.none { it.split || it.splitFocused || it.splitConnector != SplitConnector.None })
    }

    @Test
    fun `GIVEN an un-split gathered pair THEN the adjacent rows carry no link mark`() {
        val store = store("a", "c", "b", selected = "a")
        val tabs = TabsUseCases(store)
        SplitView.start("a", "b")
        tabs.moveTabs(listOf("b"), "a", placeAfter = false)
        SplitView.dissolve()

        val ui = state(store)
        val list = ui.tabs.map { it.id }

        assertEquals(list.indexOf("a") + 1, list.indexOf("b"))
        assertFalse(ui.splitDisplayed)
        assertTrue(ui.tabs.none { it.split || it.splitFocused || it.splitConnector != SplitConnector.None })
    }

    @Test
    fun `GIVEN only one group tab is present THEN the missing partner leaves no link mark on its row`() {
        val store = store("a", "c", selected = "a")

        val ui = state(store, listOf("a", "b"))

        assertFalse(ui.splitDisplayed)
        assertEquals(SplitConnector.None, ui.tabs.first { it.id == "a" }.splitConnector)
    }

    @Test
    fun `GIVEN splitTabIds alone THEN its tabs are still marked as part of the group`() {
        val store = store("a", "b", "c", selected = "a")

        val tabs =
            store.state
                .toSidebarUiState(
                    isPrivate = false,
                    tier = SidebarTier.Tablet,
                    screen = SidebarScreen.Browser,
                    splitTabIds = setOf("a", "b"),
                ).tabs

        assertEquals(setOf("a", "b"), tabs.filter { it.split }.map { it.id }.toSet())
    }

    @Test
    fun `WHEN three panes are apart in the displayed list THEN the rows gather at the first pane in pane order`() {
        val gathered = gatherSplitGroup(rows("d", "b", "c", "a", "e"), listOf("a", "b", "c")) { it.id }

        assertEquals(listOf("d", "a", "b", "c", "e"), gathered.map { it.id })
    }

    @Test
    fun `WHEN three panes are apart in the store THEN the Sidebar gathers all three with connectors between adjacent rows`() {
        val store = store("e", "a", "c", "b", "d", selected = "b")

        val ui = state(store, listOf("a", "b", "c"))
        val tabs = ui.tabs

        assertEquals(listOf("d", "a", "b", "c", "e"), tabs.map { it.id })
        assertEquals(
            listOf(SplitConnector.None, SplitConnector.Below, SplitConnector.Both, SplitConnector.Above, SplitConnector.None),
            tabs.map { it.splitConnector },
        )
        assertEquals(listOf(false, false, true, false, false), tabs.map { it.splitFocused })
        assertEquals(listOf(false, true, true, true, false), tabs.map { it.split })
        assertTrue(ui.splitDisplayed)
    }

    @Test
    fun `GIVEN an un-split gathered triple THEN the three adjacent rows carry no link mark`() {
        val store = store("e", "a", "c", "b", "d", selected = "a")
        val tabs = TabsUseCases(store)

        SplitView.start("a", "b")
        SplitView.addPane("c")
        // Keep the gathered order in the store after the split goes away.
        tabs.moveTabs(listOf("b"), "a", placeAfter = false)
        tabs.moveTabs(listOf("c"), "b", placeAfter = false)
        assertEquals(listOf("d", "a", "b", "c", "e"), state(store, listOf("a", "b", "c")).tabs.map { it.id })

        SplitView.dissolve()

        val after = state(store).tabs
        assertEquals(listOf("d", "a", "b", "c", "e"), after.map { it.id })
        assertTrue(after.none { it.split || it.splitFocused || it.splitConnector != SplitConnector.None })
    }

    @Test
    fun `WHEN a group tab is reordered to a row outside the pair THEN the group dissolves`() {
        val group = SplitGroup(listOf("a", "b"))

        assertTrue(SplitView.reorderDissolves(group, "a", "c"))
        assertTrue(SplitView.reorderDissolves(group, "b", "c"))
        assertFalse(SplitView.reorderRemovesPane(group, "a", "c"))
    }

    @Test
    fun `WHEN the two group rows are swapped onto each other THEN the group dissolves`() {
        val group = SplitGroup(listOf("a", "b"))

        assertTrue(SplitView.reorderDissolves(group, "a", "b"))
        assertTrue(SplitView.reorderDissolves(group, "b", "a"))
    }

    @Test
    fun `WHEN a tab outside the group is reordered THEN the group stays`() {
        val group = SplitGroup(listOf("a", "b"))

        assertFalse(SplitView.reorderDissolves(group, "c", "a"))
        assertFalse(SplitView.reorderDissolves(group, "c", "b"))
        assertFalse(SplitView.reorderDissolves(group, "c", "d"))
        assertFalse(SplitView.reorderDissolves(null, "a", "c"))
    }

    @Test
    fun `GIVEN a three-pane group WHEN a group row is reordered out THEN only that pane is removed and the other two stay split`() {
        val triple = SplitGroup(listOf("a", "b", "c"), ratios = listOf(0.25f, 0.75f))
        val pair = SplitGroup(listOf("a", "b"))

        assertFalse(SplitView.reorderDissolves(triple, "b", "d"))
        assertTrue(SplitView.reorderRemovesPane(triple, "b", "d"))
        assertTrue(SplitView.reorderRemovesPane(triple, "b", "c"))
        assertFalse(SplitView.reorderRemovesPane(triple, "b", "b"))
        assertFalse(SplitView.reorderRemovesPane(triple, "d", "a"))
        assertFalse(SplitView.reorderRemovesPane(pair, "a", "c"))
        assertFalse(SplitView.reorderRemovesPane(null, "a", "c"))
    }

    @Test
    fun `WHEN a focused pane is dragged out of a three-pane split THEN two panes stay gathered, focus moves adjacent and the dragged row is normal`() {
        // Store oldest-first [e, a, c, b, d] -> Tab List [d, b, c, a, e], selected b.
        val store = store("e", "a", "c", "b", "d", selected = "b")
        val tabs = TabsUseCases(store)
        val selected = mutableListOf<String>()
        val handler =
            SidebarIntentHandler(
                selectTab = { id ->
                    selected += id
                    store.dispatch(TabListAction.SelectTabAction(id))
                },
                openNewTab = {},
                moveTab = { tabId, targetTabId, placeAfter ->
                    tabs.moveTabs(listOf(tabId), targetTabId, placeAfter = placeAfter)
                },
                dissolveSplit = { SplitView.dissolve() },
            )
        SplitView.start("a", "b")
        SplitView.addPane("c")
        SplitView.setRatios(listOf(0.25f, 0.75f))

        handler.handle(SidebarIntent.MoveTab("b", "e", movedDown = true), state(store, listOf("a", "b", "c")))

        val group = SplitView.group.value!!
        assertEquals(listOf("a", "c"), group.paneIds)
        assertEquals(listOf(0.5f), group.ratios)
        assertEquals(listOf("c"), selected)
        assertEquals("c", store.state.selectedTabId)
        assertEquals(1, SplitView.focusedPane(store.state.selectedTabId))

        val ui = state(store, group.paneIds)
        val after = ui.tabs
        assertEquals(listOf("d", "a", "c", "e", "b"), after.map { it.id })
        assertEquals(SplitConnector.Below, after.first { it.id == "a" }.splitConnector)
        assertEquals(SplitConnector.Above, after.first { it.id == "c" }.splitConnector)
        assertTrue(after.first { it.id == "c" }.splitFocused)
        val dragged = after.first { it.id == "b" }
        assertFalse(dragged.split)
        assertEquals(SplitConnector.None, dragged.splitConnector)
        assertTrue(ui.splitDisplayed)
    }

    @Test
    fun `WHEN a three-pane group row is dragged onto another group row THEN the dragged pane leaves the group as a normal row`() {
        // Store oldest-first [e, a, c, b, d] -> Tab List [d, b, c, a, e], selected a.
        val store = store("e", "a", "c", "b", "d", selected = "a")
        val tabs = TabsUseCases(store)
        val selected = mutableListOf<String>()
        val handler =
            SidebarIntentHandler(
                selectTab = { selected += it },
                openNewTab = {},
                moveTab = { tabId, targetTabId, placeAfter ->
                    tabs.moveTabs(listOf(tabId), targetTabId, placeAfter = placeAfter)
                },
                dissolveSplit = { SplitView.dissolve() },
            )
        SplitView.start("a", "b")
        SplitView.addPane("c")
        SplitView.setRatios(listOf(0.25f, 0.75f))

        handler.handle(SidebarIntent.MoveTab("b", "c", movedDown = true), state(store, listOf("a", "b", "c")))

        val group = SplitView.group.value!!
        assertEquals(listOf("a", "c"), group.paneIds)
        assertEquals(listOf(0.5f), group.ratios)
        assertTrue(selected.isEmpty())
        assertEquals("a", store.state.selectedTabId)

        val ui = state(store, group.paneIds)
        val after = ui.tabs
        assertEquals(listOf("d", "b", "a", "c", "e"), after.map { it.id })
        assertFalse(after.first { it.id == "b" }.split)
        assertEquals(SplitConnector.None, after.first { it.id == "b" }.splitConnector)
        assertEquals(SplitConnector.Below, after.first { it.id == "a" }.splitConnector)
        assertEquals(SplitConnector.Above, after.first { it.id == "c" }.splitConnector)
        assertTrue(ui.splitDisplayed)
    }

    @Test
    fun `WHEN Close is chosen from the three-pane divider menu THEN the focused pane follows the same removal rule`() {
        SplitView.start("a", "b")
        SplitView.addPane("c")
        SplitView.setRatios(listOf(0.25f, 0.75f))
        val group = SplitView.group.value!!
        val command =
            splitDividerMenuCommand(SplitDividerMenuAction.Close, group.paneIds, "b") as
                SplitDividerMenuCommand.CloseTab

        SplitView.removePane(command.tabId)

        val after = SplitView.group.value!!
        assertEquals(listOf("a", "c"), after.paneIds)
        assertEquals(listOf(0.5f), after.ratios)
        assertEquals(0, SplitView.focusedPane("a"))
        assertEquals(1, SplitView.focusedPane("c"))
    }

    @Test
    fun `GIVEN the partner is old enough for the Inactive section THEN it stays in the Tab List and gathers`() {
        val current = 51_000L
        val store =
            BrowserStore().apply {
                listOf("e", "a", "c", "b", "d").forEach { id ->
                    val created = if (id == "b") 1_000L else 50_000L
                    dispatch(TabListAction.AddTabAction(createTab("https://$id.example", title = id, id = id, createdAt = created)))
                }
                dispatch(TabListAction.SelectTabAction("a"))
            }

        val state =
            store.state.toSidebarUiState(
                isPrivate = false,
                tier = SidebarTier.Tablet,
                screen = SidebarScreen.Browser,
                splitPaneIds = listOf("a", "b"),
                inactiveTabsEnabled = true,
                maxActiveTime = 1_000L,
                now = current,
            )

        // The list is [d, b, c, a, e] reversed; b is old enough for the Inactive section, but as a
        // pane tab it stays in the Tab List and gathers below the first pane.
        assertEquals(listOf("d", "c", "a", "b", "e"), state.tabs.map { it.id })
        assertEquals(SplitConnector.Above, state.tabs.first { it.id == "b" }.splitConnector)
        assertFalse(state.inactive?.tabs.orEmpty().any { it.id == "b" })
    }

    @Test
    fun `WHEN a row is moved down THEN the handler places it before its target in browser order`() {
        val moved = mutableListOf<Triple<String, String, Boolean>>()
        val handler = SidebarIntentHandler(selectTab = {}, openNewTab = {}, moveTab = { id, target, after -> moved += Triple(id, target, after) })

        handler.handle(SidebarIntent.MoveTab("a", "b", movedDown = true), SidebarUiState.Hidden)
        handler.handle(SidebarIntent.MoveTab("b", "a", movedDown = false), SidebarUiState.Hidden)

        assertEquals(listOf(Triple("a", "b", false), Triple("b", "a", true)), moved)
    }

    @Test
    fun `WHEN a group row is moved out via MoveTab THEN the split dissolves and the move proceeds`() {
        val store = store("a", "b", "c", selected = "a")
        SplitView.start("a", "b")
        val moved = mutableListOf<Triple<String, String, Boolean>>()

        handler(moved).handle(SidebarIntent.MoveTab("a", "c", movedDown = true), state(store, listOf("a", "b")))

        assertNull(SplitView.group.value)
        assertEquals(listOf(Triple("a", "c", false)), moved)
    }

    @Test
    fun `WHEN a group row is moved onto its partner via MoveTab THEN the split dissolves`() {
        val store = store("a", "b", "c", selected = "a")
        SplitView.start("a", "b")

        handler().handle(SidebarIntent.MoveTab("a", "b", movedDown = true), state(store, listOf("a", "b")))

        assertNull(SplitView.group.value)
    }

    @Test
    fun `WHEN a tab outside the group is moved THEN the group stays and the move proceeds`() {
        val store = store("a", "b", "c", selected = "a")
        SplitView.start("a", "b")
        val moved = mutableListOf<Triple<String, String, Boolean>>()

        handler(moved).handle(SidebarIntent.MoveTab("c", "a", movedDown = false), state(store, listOf("a", "b")))

        assertEquals(listOf("a", "b"), SplitView.group.value?.paneIds)
        assertEquals(listOf(Triple("c", "a", true)), moved)
    }

    @Test
    fun `WHEN the third pane is arranged before the second in the store THEN its row lands under the second after un-split`() {
        val store = store("a", "b", "c", selected = "a")
        val tabs = TabsUseCases(store)
        SplitView.start("a", "b")
        // Host's split-with-tab move puts the second pane below the first in the reversed Tab List.
        tabs.moveTabs(listOf("b"), "a", placeAfter = false)
        SplitView.addPane("c")
        val move = splitAddedPaneMove("c", "b")
        tabs.moveTabs(move.tabIds, move.targetTabId, move.placeAfter)

        SplitView.dissolve()

        assertEquals(listOf("a", "b", "c"), state(store).tabs.map { it.id })
    }

    @Test
    fun `WHEN the partner is gathered before the first pane THEN after un-split the two rows stay adjacent`() {
        // Store oldest-first [a, c, b]; the Tab List shows it reversed: [b, c, a], selected a.
        val store = store("a", "c", "b", selected = "a")
        val tabs = TabsUseCases(store)
        SplitView.start("a", "b")
        // The host does this when splitting from the tab menu: the display is reversed store order,
        // so before the first pane in the store is directly below it in the Tab List.
        tabs.moveTabs(listOf("b"), "a", placeAfter = false)

        assertEquals(listOf("c", "a", "b"), state(store, listOf("a", "b")).tabs.map { it.id })

        SplitView.dissolve()

        val after = state(store).tabs.map { it.id }
        assertEquals(listOf("c", "a", "b"), after)
        assertEquals(after.indexOf("a") + 1, after.indexOf("b"))
    }
}
