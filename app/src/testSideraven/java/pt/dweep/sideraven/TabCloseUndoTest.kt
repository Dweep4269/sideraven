/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Ticket 12: one tab-close undo prompt, its context wording, close paths and split restore. */
@RunWith(AndroidJUnit4::class)
class TabCloseUndoTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        SplitView.attach(SplitGroupStore(InMemorySettingsBackend()))
        TabCloseUndo.presenter = null
    }

    @After
    fun tearDown() {
        TabCloseUndo.presenter = null
        SplitView.dissolve()
    }

    private fun tab(
        id: String,
        selected: Boolean = false,
        sleeping: Boolean = false,
    ) = SidebarTab(id, id, "https://$id.example", icon = null, isSelected = selected, sleeping = sleeping)

    private fun pane(id: String, selected: Boolean = false) =
        tab(id, selected).copy(split = true, splitConnector = if (selected) SplitConnector.Below else SplitConnector.Above)

    private fun essential(url: String, tabId: String?) =
        SidebarEssential(url, url, icon = null, linkedTabId = tabId, isSelected = false)

    private fun pin(id: String, tabId: String?) =
        SidebarPinnedTab(id, id, "https://$id.example", icon = null, linkedTabId = tabId, isSelected = false)

    @Test
    fun `WHEN closes replace each other THEN only the latest prompt and its undo remain`() {
        val controller = TabCloseUndoController()
        var first = 0
        var second = 0

        controller.show("Tab closed") { first++ }
        controller.show("Closed 2 tabs") { second++ }

        assertEquals("Closed 2 tabs", controller.prompt?.message)
        assertTrue(controller.undo())
        assertEquals(0, first)
        assertEquals(1, second)
        assertNull(controller.prompt)
        assertFalse(controller.undo())
    }

    @Test
    fun `WHEN a prompt expires THEN only that same prompt clears and a replaced one survives`() {
        val controller = TabCloseUndoController()
        val first = controller.show("Tab closed") {}
        val second = controller.show("Pane closed") {}

        assertFalse(controller.expire(first.id))
        assertEquals(second, controller.prompt)
        assertTrue(controller.expire(second.id))
        assertNull(controller.prompt)
    }

    @Test
    fun `THEN every close context has count-aware prompt wording`() {
        assertEquals("Tab closed", tabCloseUndoMessage(context, TabCloseSource.Tab, 1, isPrivate = false))
        assertEquals("Private tab closed", tabCloseUndoMessage(context, TabCloseSource.Tab, 1, isPrivate = true))
        assertEquals("Pane closed", tabCloseUndoMessage(context, TabCloseSource.Pane, 1))
        assertEquals("Pinned tab closed", tabCloseUndoMessage(context, TabCloseSource.PinnedTab, 1))
        assertEquals("Essential tab closed", tabCloseUndoMessage(context, TabCloseSource.EssentialTab, 1))
        assertEquals("Closed 1 inactive tab", tabCloseUndoMessage(context, TabCloseSource.InactiveTabs, 1))
        assertEquals("Closed 3 inactive tabs", tabCloseUndoMessage(context, TabCloseSource.InactiveTabs, 3))
        assertEquals("Closed 1 tab", tabCloseUndoMessage(context, TabCloseSource.SpaceTabs, 1))
        assertEquals("Closed 4 tabs", tabCloseUndoMessage(context, TabCloseSource.SpaceTabs, 4))
        assertEquals("Deleted Work", tabCloseUndoMessage(context, TabCloseSource.SpaceDeleted, 0, spaceName = "Work"))
    }

    @Test
    fun `WHEN every Sidebar close path runs THEN each offers undo once with its context and split snapshot`() {
        SplitView.start("a", "b")
        val group = SplitView.group.value
        val closed = mutableListOf<String>()
        val closedBatches = mutableListOf<List<String>>()
        val offers = mutableListOf<TabCloseUndoInfo>()
        val handler =
            SidebarIntentHandler(
                selectTab = {},
                openNewTab = {},
                closeTab = { closed += it },
                closeTabs = { closedBatches += it },
                onCloseUndo = { offers += it },
            )

        val base =
            SidebarUiState(
                isVisible = true,
                isPrivate = false,
                tabs = listOf(pane("a", selected = true), pane("b"), tab("c")),
                inactive = SidebarInactiveSection(listOf(tab("old1"), tab("old2")), expanded = true),
                essentials = listOf(essential("mail", "mailTab")),
                pinned = listOf(pin("p1", "pinTab")),
            )

        handler.handle(SidebarIntent.CloseTab("c"), base)
        assertEquals(TabCloseUndoInfo(TabCloseSource.Tab, 1, false, group), offers.last())

        handler.handle(SidebarIntent.ClosePinnedTab("p1"), base)
        assertEquals(TabCloseUndoInfo(TabCloseSource.PinnedTab, 1, false, group), offers.last())

        handler.handle(SidebarIntent.CloseEssentialTab("mail"), base)
        assertEquals(TabCloseUndoInfo(TabCloseSource.EssentialTab, 1, false, group), offers.last())

        handler.handle(SidebarIntent.CloseAllInactive, base)
        assertEquals(TabCloseUndoInfo(TabCloseSource.InactiveTabs, 2, false, group), offers.last())
        assertEquals(listOf("old1", "old2"), closedBatches.last())
        assertEquals(listOf("c", "pinTab", "mailTab"), closed)
        assertEquals(4, offers.size)
    }

    @Test
    fun `WHEN unload actions run THEN none offers an undo or prompt`() {
        val offers = mutableListOf<TabCloseUndoInfo>()
        val slept = mutableListOf<List<String>>()
        val handler =
            SidebarIntentHandler(
                selectTab = {},
                openNewTab = {},
                sleepTabs = { slept += it },
                onCloseUndo = { offers += it },
            )
        val state =
            SidebarUiState(
                isVisible = true,
                isPrivate = false,
                tabs = listOf(tab("a", selected = true), tab("b"), tab("c")),
                essentials = listOf(essential("mail", "mailTab")),
                pinned = listOf(pin("p1", "pinTab")),
            )

        handler.handle(SidebarIntent.UnloadTab("b"), state)
        handler.handle(SidebarIntent.UnloadPinnedTab("p1"), state)
        handler.handle(SidebarIntent.UnloadEssential("mail"), state)
        handler.handle(SidebarIntent.UnloadOthers(UnloadOthersFrom.Tab("b")), state)
        handler.handle(SidebarIntent.UnloadSpace(state.currentSpace?.id ?: "space"), state)

        assertTrue(offers.isEmpty())
        assertTrue(slept.isNotEmpty())
    }

    @Test
    fun `WHEN a close removes a split and its prompt is undone THEN split tabs and group return`() {
        SplitView.start("a", "b")
        val old = SplitView.group.value
        val controller = TabCloseUndoController()
        val presenter = TabCloseUndoPresenter(controller) { group -> SplitView.replaceGroup(group) }
        TabCloseUndo.presenter = presenter
        var undoWorkRan = false
        var splitDuringUndo: SplitGroup? = null

        // Simulate the split controller dissolving/removing before the undo work runs.
        SplitView.dissolve()
        assertNull(SplitView.group.value)
        TabCloseUndo.offer("Pane closed", old) {
            undoWorkRan = true
            splitDuringUndo = SplitView.group.value
        }
        assertEquals("Pane closed", controller.prompt?.message)

        assertTrue(controller.undo())
        assertTrue(undoWorkRan)
        assertNull(splitDuringUndo)
        assertEquals(old, SplitView.group.value)
    }
}
