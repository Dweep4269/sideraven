/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import org.junit.Assert.assertEquals
import org.junit.Test

/** Unload Others puts every other tab of the pressed one's kind to sleep. */
class UnloadOthersTest {
    private fun tab(
        id: String,
        selected: Boolean = false,
        sleeping: Boolean = false,
    ) = SidebarTab(id, id, "https://$id.example", icon = null, isSelected = selected, sleeping = sleeping)

    private fun pane(
        id: String,
        selected: Boolean = false,
        sleeping: Boolean = false,
    ) = tab(id, selected, sleeping).copy(split = true)

    private fun essential(
        url: String,
        tabId: String?,
        selected: Boolean = false,
        sleeping: Boolean = false,
    ) = SidebarEssential(url, url, icon = null, linkedTabId = tabId, isSelected = selected, sleeping = sleeping)

    private fun pin(
        id: String,
        tabId: String?,
        selected: Boolean = false,
        sleeping: Boolean = false,
    ) = SidebarPinnedTab(id, id, "https://$id.example", icon = null, linkedTabId = tabId, isSelected = selected, sleeping = sleeping)

    // The Sidebar state holds only the current Space's tabs and pins, in the current Browsing Mode.
    private val state =
        SidebarUiState(
            isVisible = true,
            isPrivate = false,
            tabs = listOf(tab("a", selected = true), tab("b"), tab("c"), tab("asleep", sleeping = true)),
            inactive = SidebarInactiveSection(listOf(tab("old")), expanded = false),
            essentials = listOf(essential("mail", "tm"), essential("docs", "td"), essential("ghost", null), essential("cal", "tc", sleeping = true)),
            pinned = listOf(pin("p1", "tp1"), pin("p2", "tp2", selected = false), pin("p3", null)),
        )

    @Test
    fun `GIVEN a normal tab THEN the other awake normal tabs sleep, never the pressed one or the one on screen`() {
        assertEquals(listOf("c", "old"), unloadOthersTargets(state, UnloadOthersFrom.Tab("b")))
        // From the tab on screen: everything else awake.
        assertEquals(listOf("b", "c", "old"), unloadOthersTargets(state, UnloadOthersFrom.Tab("a")))
    }

    @Test
    fun `GIVEN an Essential THEN the other Essential Tabs sleep, not Ghosts or sleeping ones`() {
        assertEquals(listOf("td"), unloadOthersTargets(state, UnloadOthersFrom.Essential("mail")))
    }

    @Test
    fun `GIVEN a Pinned Tab THEN the other Pinned Tabs of the Space sleep`() {
        assertEquals(listOf("tp2"), unloadOthersTargets(state, UnloadOthersFrom.Pinned("p1")))
    }

    @Test
    fun `THEN the handler puts the targets to sleep`() {
        val slept = mutableListOf<List<String>>()
        val handler = SidebarIntentHandler(selectTab = {}, openNewTab = {}, sleepTabs = { slept += it })

        handler.handle(SidebarIntent.UnloadOthers(UnloadOthersFrom.Tab("b")), state)

        assertEquals(listOf(listOf("c", "old")), slept)
    }

    @Test
    fun `GIVEN a two-pane split THEN Unload others never targets either pane, whether focused or not`() {
        val split =
            state.copy(
                tabs = listOf(pane("a", selected = true), pane("b"), tab("c"), tab("d")),
                inactive = SidebarInactiveSection(listOf(tab("old")), expanded = false),
            )

        // From an unrelated tab: the other awake non-pane tabs sleep, neither pane does.
        assertEquals(listOf("d", "old"), unloadOthersTargets(split, UnloadOthersFrom.Tab("c")))
        // From the focused pane: the other pane and the focused pane are both kept open.
        assertEquals(listOf("c", "d", "old"), unloadOthersTargets(split, UnloadOthersFrom.Tab("a")))
        // From the unfocused pane's own menu: both panes remain.
        assertEquals(listOf("c", "d", "old"), unloadOthersTargets(split, UnloadOthersFrom.Tab("b")))
    }

    @Test
    fun `GIVEN a three-pane split THEN Unload others leaves all three panes open`() {
        val split =
            state.copy(
                tabs = listOf(pane("a", selected = true), pane("b"), pane("c"), tab("d"), tab("e")),
                inactive = null,
            )

        assertEquals(listOf("d", "e"), unloadOthersTargets(split, UnloadOthersFrom.Tab("b")))
        assertEquals(listOf("d", "e"), unloadOthersTargets(split, UnloadOthersFrom.Tab("a")))
        assertEquals(listOf("e"), unloadOthersTargets(split, UnloadOthersFrom.Tab("d")))
    }

    @Test
    fun `GIVEN the split is waiting outside its group THEN Unload others still keeps its pane tabs awake`() {
        val waiting =
            state.copy(
                tabs = listOf(pane("a"), pane("b"), tab("c", selected = true), tab("d")),
                inactive = null,
            )

        assertEquals(listOf("d"), unloadOthersTargets(waiting, UnloadOthersFrom.Tab("c")))
        assertEquals(listOf("d"), unloadOthersTargets(waiting, UnloadOthersFrom.Tab("a")))
    }

    @Test
    fun `WHEN Unload others comes from an Essential or Pinned Tab THEN a linked split pane is protected too`() {
        val split =
            state.copy(
                tabs = listOf(pane("a"), pane("b"), tab("c", selected = true), tab("tp2"), tab("tp3")),
                inactive = null,
                essentials =
                    listOf(
                        essential("pressed", "c"),
                        essential("pane", "a"),
                        essential("other", "tp2"),
                        essential("other2", "tp3"),
                        essential("ghost", null),
                    ),
                pinned =
                    listOf(
                        pin("p1", "c"),
                        pin("p2", "b"),
                        pin("p3", "tp2"),
                        pin("p4", "tp3"),
                        pin("p5", null),
                    ),
            )

        assertEquals(
            listOf("tp2", "tp3"),
            unloadOthersTargets(split, UnloadOthersFrom.Essential("pressed")),
        )
        assertEquals(
            listOf("tp2", "tp3"),
            unloadOthersTargets(split, UnloadOthersFrom.Pinned("p1")),
        )
    }

    @Test
    fun `GIVEN a Space THEN Unload space skips the tab on screen and every split pane tab`() {
        assertEquals(
            listOf("c", "old"),
            unloadSpaceTargets(
                tabsInSpace = listOf("a", "b", "c", "old", "d"),
                selectedTabId = "d",
                splitPaneIds = setOf("a", "b"),
            ),
        )
        assertEquals(
            listOf("d", "old"),
            unloadSpaceTargets(
                tabsInSpace = listOf("a", "b", "c", "d", "old"),
                selectedTabId = "c",
                splitPaneIds = setOf("a", "b", "c"),
            ),
        )
    }

    @Test
    fun `WHEN the handler unloads others in a split THEN it only sleeps non-pane tabs and the group stays`() {
        val slept = mutableListOf<List<String>>()
        val handler = SidebarIntentHandler(selectTab = {}, openNewTab = {}, sleepTabs = { slept += it })
        val split =
            state.copy(
                tabs = listOf(pane("a", selected = true), pane("b"), tab("c"), tab("d")),
                inactive = null,
            )

        handler.handle(SidebarIntent.UnloadOthers(UnloadOthersFrom.Tab("c")), split)

        assertEquals(listOf(listOf("d")), slept)
    }
}
