/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import mozilla.components.browser.state.action.ContentAction
import mozilla.components.browser.state.action.EngineAction
import mozilla.components.browser.state.action.TabListAction
import mozilla.components.browser.state.state.BrowserState
import mozilla.components.browser.state.state.createTab
import mozilla.components.browser.state.store.BrowserStore
import mozilla.components.concept.engine.EngineSession
import mozilla.components.concept.engine.EngineSession.SessionPriority.HIGH
import mozilla.components.concept.engine.window.WindowRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Split View's store seam: selection changes reaching a group are pre-empted before the store
 * applies them — entering pins the panes first, leaving unpins them first — so the main
 * SessionFeature never briefly renders the wrong tab.
 */
@RunWith(AndroidJUnit4::class)
class SplitPaneMiddlewareTest {
    private val sessionA = mockk<EngineSession>(relaxed = true)
    private val sessionB = mockk<EngineSession>(relaxed = true)

    private class FakePane(
        private val events: MutableList<String> = mutableListOf(),
    ) : SplitPaneListener {
        var store: BrowserStore? = null
        val leaving = mutableListOf<List<String>>()
        val loaded = mutableListOf<Pair<String, String>>()

        override fun loadUrlInPane(
            tabId: String,
            url: String,
        ) {
            loaded += tabId to url
            events += "load:$tabId:$url"
        }

        override fun pinPanes(group: SplitGroup) {
            events += "pin:${store?.state?.selectedTabId}:${group.paneIds}"
        }

        override fun unpinPanes() {
            events += "unpin:${store?.state?.selectedTabId}"
        }

        override fun onTabsLeaving(tabIds: Collection<String>) {
            leaving += tabIds.toList()
            events += "leaving:${tabIds.joinToString(",")}"
        }

        override fun onActionApplied() {
            events += "applied:${store?.state?.selectedTabId}"
        }
    }

    @Before
    fun setUp() {
        SplitView.attach(SplitGroupStore(InMemorySettingsBackend()))
    }

    @After
    fun tearDown() {
        SplitPanes.active = null
        SplitView.dissolve()
    }

    private fun store(
        pane: SplitPaneListener? = null,
        events: MutableList<String> = mutableListOf(),
        selectedTabId: String = "a",
    ): BrowserStore =
        BrowserStore(
            BrowserState(
                tabs =
                    listOf(
                        createTab("https://a.example", id = "a", engineSession = sessionA),
                        createTab("https://b.example", id = "b", engineSession = sessionB),
                        createTab("https://c.example", id = "c", engineSession = null),
                    ),
                selectedTabId = selectedTabId,
            ),
            middleware =
                listOf(
                    SplitPaneMiddleware(isMainThread = { true }),
                    { store: mozilla.components.lib.state.Store<BrowserState, mozilla.components.browser.state.action.BrowserAction>, next, action ->
                        events += "next:${store.state.selectedTabId}"
                        next(action)
                    },
                ),
        ).also { created ->
            if (pane is FakePane) pane.store = created
            if (pane != null) SplitPanes.active = pane
            // BrowserStore dispatches InitAction while it is constructed, before the pane is active.
            events.clear()
        }

    @Test
    fun `GIVEN the split is hidden WHEN a group tab is selected THEN the panes are pinned before the store applies the selection`() {
        SplitView.start("a", "b")
        val events = mutableListOf<String>()
        val pane = FakePane(events)
        val store = store(pane, events, selectedTabId = "c")

        store.dispatch(TabListAction.SelectTabAction("b"))

        assertEquals(listOf("pin:c:[a, b]", "next:c", "applied:b"), events)
        assertEquals("b", store.state.selectedTabId)
    }

    @Test
    fun `GIVEN the split is shown WHEN a tab outside the group is selected THEN the panes are unpinned before the store applies the selection`() {
        SplitView.start("a", "b")
        val events = mutableListOf<String>()
        val pane = FakePane(events)
        val store = store(pane, events, selectedTabId = "a")

        store.dispatch(TabListAction.SelectTabAction("c"))

        assertEquals(listOf("unpin:a", "next:a", "applied:c"), events)
        assertEquals("c", store.state.selectedTabId)
    }

    @Test
    fun `GIVEN the split is shown WHEN focus moves inside the group THEN nothing is pinned or unpinned and the panes keep their order`() {
        SplitView.start("a", "b")
        val events = mutableListOf<String>()
        val pane = FakePane(events)
        val store = store(pane, events, selectedTabId = "a")

        store.dispatch(TabListAction.SelectTabAction("b"))

        assertEquals(listOf("next:a", "applied:b"), events)
        assertEquals(listOf("a", "b"), SplitView.group.value?.paneIds)
        assertEquals(1, SplitView.focusedPane("b"))
    }

    @Test
    fun `GIVEN no group WHEN the selection changes THEN nothing is pinned or unpinned`() {
        val events = mutableListOf<String>()
        val pane = FakePane(events)
        val store = store(pane, events, selectedTabId = "a")

        store.dispatch(TabListAction.SelectTabAction("b"))

        assertEquals(listOf("next:a", "applied:b"), events)
    }

    @Test
    fun `WHEN a pane tab is closed THEN the pane is told before the store removes it`() {
        SplitView.start("a", "b")
        val events = mutableListOf<String>()
        val pane = FakePane(events)
        val store = store(pane, events, selectedTabId = "a")

        store.dispatch(TabListAction.RemoveTabAction("b"))

        assertEquals(listOf("leaving:b", "next:a", "applied:a"), events)
        assertTrue(pane.leaving == listOf(listOf("b")))
    }

    @Test
    fun `WHEN pane tabs are closed together THEN the pane is told all of them before the action`() {
        SplitView.start("a", "b")
        val events = mutableListOf<String>()
        val pane = FakePane(events)
        val store = store(pane, events, selectedTabId = "a")

        store.dispatch(TabListAction.RemoveTabsAction(listOf("a", "b")))

        assertEquals(listOf("leaving:a,b", "next:a", "applied:c"), events)
    }

    @Test
    fun `WHEN a pane tab is suspended THEN the pane is told it is leaving before the action`() {
        SplitView.start("a", "b")
        val events = mutableListOf<String>()
        val pane = FakePane(events)
        val store = store(pane, events, selectedTabId = "a")
        val middleware = SplitPaneMiddleware(isMainThread = { true })

        middleware.invoke(store, next = { events += "next" }, action = EngineAction.SuspendEngineSessionAction("b"))

        assertEquals(listOf("leaving:b", "next", "applied:a"), events)
    }

    @Test
    fun `WHEN a crashed pane tab is suspended by crash middleware THEN it stays in the split with its cover`() {
        SplitView.start("a", "b")
        val events = mutableListOf<String>()
        val pane = FakePane(events)
        val store = store(pane, events, selectedTabId = "a")
        store.dispatch(mozilla.components.browser.state.action.CrashAction.SessionCrashedAction("b"))
        val middleware = SplitPaneMiddleware(isMainThread = { true })

        middleware.invoke(store, next = { events += "next" }, action = EngineAction.SuspendEngineSessionAction("b"))

        assertTrue(pane.leaving.isEmpty())
        assertEquals(listOf("a", "b"), SplitView.group.value?.paneIds)
        assertTrue(events.none { it.startsWith("leaving") })
    }

    @Test
    fun `WHEN a pane's engine process is killed THEN the pane stays in the split and is not treated as leaving`() {
        SplitView.start("a", "b")
        val events = mutableListOf<String>()
        val pane = FakePane(events)
        val store = store(pane, events, selectedTabId = "a")
        val middleware = SplitPaneMiddleware(isMainThread = { true })

        middleware.invoke(store, next = { events += "next" }, action = EngineAction.KillEngineSessionAction("b"))

        assertTrue(pane.leaving.isEmpty())
        assertEquals(listOf("a", "b"), SplitView.group.value?.paneIds)
        assertEquals(listOf("a", "b"), store.state.tabs.filter { it.id in listOf("a", "b") }.map { it.id })
        assertTrue(events.none { it.startsWith("leaving") })
    }

    @Test
    fun `a renderer crash sequence keeps the pane in the split and restoring keeps the tab URL`() {
        SplitView.start("a", "b")
        val events = mutableListOf<String>()
        val pane = FakePane(events)
        val store = store(pane, events, selectedTabId = "a")
        val middleware = SplitPaneMiddleware(isMainThread = { true })

        // CrashMiddleware marks crashed before suspending; process kill can arrive separately.
        store.dispatch(mozilla.components.browser.state.action.CrashAction.SessionCrashedAction("b"))
        assertTrue(store.state.tabs.first { it.id == "b" }.engineState.crashed)
        middleware.invoke(store, next = { events += "next" }, action = EngineAction.SuspendEngineSessionAction("b"))
        middleware.invoke(store, next = { events += "next" }, action = EngineAction.KillEngineSessionAction("b"))

        assertTrue(pane.leaving.isEmpty())
        assertEquals(listOf("a", "b"), SplitView.group.value?.paneIds)

        store.dispatch(mozilla.components.browser.state.action.CrashAction.RestoreCrashedSessionAction("b"))
        assertTrue(!store.state.tabs.first { it.id == "b" }.engineState.crashed)
        assertEquals("https://b.example", store.state.tabs.first { it.id == "b" }.content.url)
    }

    @Test
    fun `GIVEN a group WHEN the selection changes THEN both pane sessions are boosted to high priority`() {
        SplitView.start("a", "b")
        val store = store(FakePane())

        store.dispatch(TabListAction.SelectTabAction("b"))

        verify { sessionA.updateSessionPriority(HIGH) }
        verify { sessionB.updateSessionPriority(HIGH) }
    }

    @Test
    fun `GIVEN a pane tab's priority was lowered by form-data handling THEN both pane sessions are boosted again`() {
        SplitView.start("a", "b")
        val store = store(FakePane())

        store.dispatch(ContentAction.UpdateHasFormDataAction("b", containsFormData = false))

        verify { sessionA.updateSessionPriority(HIGH) }
        verify { sessionB.updateSessionPriority(HIGH) }
    }

    @Test
    fun `GIVEN a group WHEN a pane tab's priority times out to default THEN both pane sessions are boosted again`() {
        SplitView.start("a", "b")
        val store = store(FakePane())
        val middleware = SplitPaneMiddleware(isMainThread = { true })

        middleware.invoke(store, next = {}, action = ContentAction.UpdatePriorityToDefaultAfterTimeoutAction("a"))

        verify { sessionA.updateSessionPriority(HIGH) }
        verify { sessionB.updateSessionPriority(HIGH) }
    }

    @Test
    fun `GIVEN the form-data action is for a tab outside the group THEN no pane session is touched`() {
        SplitView.start("a", "b")
        val store = store(FakePane())

        store.dispatch(ContentAction.UpdateHasFormDataAction("c", containsFormData = false))

        verify(exactly = 0) { sessionA.updateSessionPriority(any()) }
        verify(exactly = 0) { sessionB.updateSessionPriority(any()) }
    }

    private fun windowRequest(
        url: String,
        kind: WindowRequest.Type = WindowRequest.Type.OPEN,
    ): Pair<WindowRequest, EngineSession> {
        val prepared = mockk<EngineSession>(relaxed = true)
        val request =
            mockk<WindowRequest> {
                every { type } returns kind
                every { this@mockk.url } returns url
                every { prepare() } returns prepared
            }
        return request to prepared
    }

    @Test
    fun `WHEN a pane tab requests a same-site new window THEN it loads in that pane and never reaches Fenix's new-tab feature`() {
        SplitView.start("a", "b")
        val events = mutableListOf<String>()
        val pane = FakePane(events)
        val store = store(pane, events, selectedTabId = "a")
        val (request, prepared) = windowRequest("https://sub.a.example/next")

        store.dispatch(ContentAction.UpdateWindowRequestAction("a", request))

        assertEquals(listOf("a" to "https://sub.a.example/next"), pane.loaded)
        assertTrue(events.none { it.startsWith("next") })
        assertNull(store.state.tabs.first { it.id == "a" }.content.windowRequest)
        verify { prepared.close() }
    }

    @Test
    fun `WHEN a pane tab requests a same-site popup from the extra pane THEN it also loads in that pane`() {
        SplitView.start("a", "b")
        val events = mutableListOf<String>()
        val pane = FakePane(events)
        val store = store(pane, events, selectedTabId = "a")
        val (request, _) = windowRequest("https://news.b.example/story")

        store.dispatch(ContentAction.UpdateWindowRequestAction("b", request))

        assertEquals(listOf("b" to "https://news.b.example/story"), pane.loaded)
        assertTrue(events.none { it.startsWith("next") })
    }

    @Test
    fun `WHEN a pane tab requests an external new window THEN Fenix's new-tab route still receives it`() {
        SplitView.start("a", "b")
        val events = mutableListOf<String>()
        val pane = FakePane(events)
        val store = store(pane, events, selectedTabId = "a")
        val (request, _) = windowRequest("https://external.example/page")

        store.dispatch(ContentAction.UpdateWindowRequestAction("a", request))

        assertTrue(pane.loaded.isEmpty())
        assertEquals(request, store.state.tabs.first { it.id == "a" }.content.windowRequest)
        assertTrue(events.isNotEmpty())
    }

    @Test
    fun `WHEN a request is not from a displayed split pane THEN it passes through untouched`() {
        SplitView.start("a", "b")
        val events = mutableListOf<String>()
        val pane = FakePane(events)
        val store = store(pane, events, selectedTabId = "c")
        val (request, _) = windowRequest("https://sub.a.example/next")

        store.dispatch(ContentAction.UpdateWindowRequestAction("a", request))

        assertTrue(pane.loaded.isEmpty())
        assertEquals(request, store.state.tabs.first { it.id == "a" }.content.windowRequest)
        assertTrue(events.isNotEmpty())
    }

    @Test
    fun `WHEN a pane tab asks to close its popup THEN the close request still passes through`() {
        SplitView.start("a", "b")
        val events = mutableListOf<String>()
        val pane = FakePane(events)
        val store = store(pane, events, selectedTabId = "a")
        val (request, _) = windowRequest("https://sub.b.example/next", WindowRequest.Type.CLOSE)

        store.dispatch(ContentAction.UpdateWindowRequestAction("a", request))

        assertTrue(pane.loaded.isEmpty())
        assertEquals(request, store.state.tabs.first { it.id == "a" }.content.windowRequest)
    }
}
