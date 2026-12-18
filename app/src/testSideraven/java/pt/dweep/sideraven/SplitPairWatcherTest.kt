/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import mozilla.components.browser.state.action.RestoreCompleteAction
import mozilla.components.browser.state.action.TabListAction
import mozilla.components.browser.state.state.BrowserState
import mozilla.components.browser.state.state.createTab
import mozilla.components.browser.state.store.BrowserStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The split group's show/hide/dissolve rules: selection outside hides the split but keeps the
 * group; returning shows it again; only a missing pane tab after restore dissolves it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class SplitPairWatcherTest {
    private val tabA = createTab("https://a.example", id = "a")
    private val tabB = createTab("https://b.example", id = "b")
    private val tabC = createTab("https://c.example", id = "c")

    @Before
    fun setUp() {
        SplitView.attach(SplitGroupStore(InMemorySettingsBackend()))
    }

    @After
    fun tearDown() {
        SplitView.dissolve()
    }

    private fun watch(
        store: BrowserStore,
        scope: kotlinx.coroutines.CoroutineScope,
        events: MutableList<String>,
    ) = SplitPairWatcher(
        store,
        onShown = { group -> events += "shown ${group.paneIds}" },
        onHidden = { events += "hidden" },
        onEnded = {
            events += "ended"
            SplitView.dissolve()
        },
    ).watch(scope)

    @Test
    fun `GIVEN a split group and its first tab selected WHEN the watcher starts THEN the split is shown`() {
        val store = BrowserStore(BrowserState(tabs = listOf(tabA, tabB, tabC), selectedTabId = "a"))
        SplitView.start("a", "b")
        val events = mutableListOf<String>()

        runTest(UnconfinedTestDispatcher()) {
            watch(store, backgroundScope, events)
        }

        assertEquals(listOf("shown [a, b]"), events)
    }

    @Test
    fun `GIVEN the split is shown WHEN a tab outside the group is selected THEN it hides and the group waits`() {
        val store = BrowserStore(BrowserState(tabs = listOf(tabA, tabB, tabC), selectedTabId = "a"))
        SplitView.start("a", "b")
        val events = mutableListOf<String>()

        runTest(UnconfinedTestDispatcher()) {
            watch(store, backgroundScope, events)
            store.dispatch(TabListAction.SelectTabAction("c"))
        }

        assertEquals(listOf("shown [a, b]", "hidden"), events)
        assertEquals(listOf("a", "b"), SplitView.group.value?.paneIds)
        assertTrue(SplitView.tabIds().isNotEmpty())
    }

    @Test
    fun `GIVEN the split is hidden WHEN a group tab is selected THEN it returns with the same panes`() {
        val store = BrowserStore(BrowserState(tabs = listOf(tabA, tabB, tabC), selectedTabId = "a"))
        SplitView.start("a", "b")
        val events = mutableListOf<String>()

        runTest(UnconfinedTestDispatcher()) {
            watch(store, backgroundScope, events)
            store.dispatch(TabListAction.SelectTabAction("c"))
            store.dispatch(TabListAction.SelectTabAction("b"))
        }

        assertEquals(listOf("shown [a, b]", "hidden", "shown [a, b]"), events)
        assertEquals(listOf("a", "b"), SplitView.group.value?.paneIds)
    }

    @Test
    fun `WHEN the group is dissolved THEN the split hides and its tabs no longer show it`() {
        val store = BrowserStore(BrowserState(tabs = listOf(tabA, tabB, tabC), selectedTabId = "a"))
        SplitView.start("a", "b")
        val events = mutableListOf<String>()

        runTest(UnconfinedTestDispatcher()) {
            watch(store, backgroundScope, events)
            SplitView.dissolve()
            store.dispatch(TabListAction.SelectTabAction("c"))
            store.dispatch(TabListAction.SelectTabAction("b"))
        }

        assertEquals(listOf("shown [a, b]", "hidden"), events)
        assertNull(SplitView.group.value)
    }

    @Test
    fun `GIVEN a persisted group with a pane tab missing before restore completes THEN the watcher waits and keeps the group`() {
        val prefs = InMemorySettingsBackend()
        SplitGroupStore(prefs).group.set(SplitGroup(listOf("a", "b")))
        SplitView.attach(SplitGroupStore(prefs))
        val store =
            BrowserStore(
                BrowserState(
                    tabs = listOf(tabA, tabC),
                    selectedTabId = "a",
                    restoreComplete = false,
                ),
            )
        val events = mutableListOf<String>()

        runTest(UnconfinedTestDispatcher()) {
            watch(store, backgroundScope, events)
            assertEquals(emptyList<String>(), events)
            assertNotNull(SplitView.group.value)

            store.dispatch(TabListAction.AddTabAction(tabB, select = false))
        }

        assertEquals(listOf("shown [a, b]"), events)
        assertNotNull(SplitView.group.value)
    }

    @Test
    fun `GIVEN a persisted group with a pane tab genuinely missing WHEN restore completes THEN the group dissolves`() {
        val prefs = InMemorySettingsBackend()
        SplitGroupStore(prefs).group.set(SplitGroup(listOf("a", "b")))
        SplitView.attach(SplitGroupStore(prefs))
        val store =
            BrowserStore(
                BrowserState(
                    tabs = listOf(tabA, tabC),
                    selectedTabId = "a",
                    restoreComplete = false,
                ),
            )
        val events = mutableListOf<String>()

        runTest(UnconfinedTestDispatcher()) {
            watch(store, backgroundScope, events)
            store.dispatch(RestoreCompleteAction)
        }

        assertEquals(listOf("ended"), events)
        assertNull(SplitView.group.value)
    }

    @Test
    fun `GIVEN a persisted group and restored tabs WHEN a group tab is selected after restart THEN the split returns`() {
        val prefs = InMemorySettingsBackend()
        SplitGroupStore(prefs).group.set(SplitGroup(listOf("a", "b"), SplitOrientation.Horizontal, 0.62f))
        SplitView.attach(SplitGroupStore(prefs))
        val store =
            BrowserStore(
                BrowserState(
                    tabs = listOf(tabA, tabB, tabC),
                    selectedTabId = "b",
                    restoreComplete = true,
                ),
            )
        val events = mutableListOf<String>()

        runTest(UnconfinedTestDispatcher()) {
            watch(store, backgroundScope, events)
        }

        assertEquals(listOf("shown [a, b]"), events)
        assertTrue(SplitView.displayed(store.state))
        assertEquals(0.62f, SplitView.group.value?.ratio ?: 0f, 0.001f)
    }

    @Test
    fun `GIVEN a persisted three-pane group with one pane genuinely missing WHEN restore completes THEN the group dissolves`() {
        val prefs = InMemorySettingsBackend()
        SplitGroupStore(prefs).group.set(SplitGroup(listOf("a", "b", "c")))
        SplitView.attach(SplitGroupStore(prefs))
        val store =
            BrowserStore(
                BrowserState(
                    tabs = listOf(tabA, tabB),
                    selectedTabId = "a",
                    restoreComplete = false,
                ),
            )
        val events = mutableListOf<String>()

        runTest(UnconfinedTestDispatcher()) {
            watch(store, backgroundScope, events)
            store.dispatch(RestoreCompleteAction)
        }

        assertEquals(listOf("ended"), events)
        assertNull(SplitView.group.value)
    }

    @Test
    fun `GIVEN a pane tab restored asynchronously after close WHEN its group is restored THEN the split waits for the tab and shows`() {
        val store = BrowserStore(BrowserState(tabs = listOf(tabA, tabB, tabC), selectedTabId = "b", restoreComplete = true))
        SplitView.start("a", "b")
        val old = SplitView.group.value!!
        val events = mutableListOf<String>()

        runTest(UnconfinedTestDispatcher()) {
            watch(store, backgroundScope, events)
            // Close the focused pane: the group dissolves and its tab leaves the store.
            SplitView.dissolve()
            store.dispatch(TabListAction.RemoveTabAction("b"))
            events.clear()
            // Tab-close undo restores the group snapshot right away, while UndoMiddleware posts
            // the tab restore asynchronously: the split must wait for the tab to come back.
            val restorer = backgroundScope.launch { SplitView.restoreGroupWhenReady(old, store) }
            store.dispatch(TabListAction.AddTabAction(tabB, select = true))
            restorer.join()
        }

        assertEquals(old, SplitView.group.value)
        assertTrue(SplitView.displayed(store.state))
        assertEquals("shown [a, b]", events.last())
    }

    @Test
    fun `GIVEN no group WHEN tabs change THEN the watcher does nothing`() {
        val store = BrowserStore(BrowserState(tabs = listOf(tabA, tabB, tabC), selectedTabId = "a"))
        val events = mutableListOf<String>()

        runTest(UnconfinedTestDispatcher()) {
            watch(store, backgroundScope, events)
            store.dispatch(TabListAction.SelectTabAction("c"))
            store.dispatch(TabListAction.RemoveTabAction("b"))
        }

        assertEquals(emptyList<String>(), events)
    }
}
