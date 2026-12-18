/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.mockk.mockk
import mozilla.components.browser.state.state.BrowserState
import mozilla.components.browser.state.state.createTab
import mozilla.components.browser.state.store.BrowserStore
import mozilla.components.concept.engine.EngineSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Per-pane binding for N panes on Dejavu's protocol: a tab without a session asks for one first, a
 * session another view holds is waited for, and only then does the view let go of its page and
 * show the new one. No two views ever hold one session.
 */
@RunWith(AndroidJUnit4::class)
class SplitPaneBinderTest {
    private val sessionA = mockk<EngineSession>(relaxed = true)
    private val sessionB = mockk<EngineSession>(relaxed = true)

    private class FakePane(
        private val name: String = "",
        private val holders: MutableMap<EngineSession, String>? = null,
    ) : PaneView {
        val calls = mutableListOf<String>()
        val rendered = mutableListOf<EngineSession>()
        var current: EngineSession? = null
            private set

        override fun release() {
            calls += "release"
            current?.let { holders?.remove(it) }
            current = null
        }

        override fun render(session: EngineSession) {
            calls += "render"
            rendered += session
            holders?.let { held ->
                assertNull("session is already held by ${held[session]}", held[session])
                held[session] = name
            }
            current = session
        }
    }

    private class FakeScheduler : RetryScheduler {
        val posted = mutableListOf<Pair<Long, () -> Unit>>()

        override fun post(
            delayMs: Long,
            retry: () -> Unit,
        ): () -> Unit {
            val entry = delayMs to retry
            posted += entry
            return { posted.remove(entry) }
        }

        fun runNext() {
            val (_, retry) = posted.removeAt(0)
            retry()
        }
    }

    private fun storeWith(
        sessionA: EngineSession?,
        sessionB: EngineSession?,
    ): BrowserStore =
        BrowserStore(
            BrowserState(
                tabs =
                    listOf(
                        createTab("https://a.example", id = "a", engineSession = sessionA),
                        createTab("https://b.example", id = "b", engineSession = sessionB),
                        createTab("https://c.example", id = "c", engineSession = mockk(relaxed = true)),
                    ),
                selectedTabId = "a",
            ),
        )

    @Test
    fun `GIVEN a pane tab has no engine session WHEN the pane binds THEN it asks for one and shows nothing`() {
        val store = storeWith(sessionA, sessionB = null)
        val pane = FakePane()
        val created = mutableListOf<String>()
        val binder =
            SplitPaneBinder(
                store,
                listOf(pane),
                FakeScheduler(),
                onCreateSession = { created += it },
            )

        binder.bind(0, "b")

        assertEquals(listOf("b"), created)
        assertEquals(emptyList<String>(), pane.calls)
        assertNull(binder.shownTabId(0))
    }

    @Test
    fun `GIVEN another view still holds the tab WHEN the pane binds THEN it waits and shows it only after the release`() {
        val store = storeWith(sessionA, sessionB)
        val main = FakePane()
        val pane = FakePane()
        val scheduler = FakeScheduler()
        val binder = SplitPaneBinder(store, listOf(main, pane), scheduler)

        binder.bind(0, "a")
        binder.bind(1, "b")
        assertEquals(listOf(sessionA), main.rendered)
        assertEquals(listOf(sessionB), pane.rendered)

        // The pane is about to show A while the main view still holds it.
        binder.bind(1, "a")
        assertEquals(listOf("render"), pane.calls)

        // The main view lets go of A; the pending retry binds the pane to it.
        binder.release(0)
        scheduler.runNext()

        assertEquals(listOf("render", "release", "render"), pane.calls)
        assertEquals(listOf(sessionB, sessionA), pane.rendered)
        assertEquals("a", binder.shownTabId(1))
        assertEquals(sessionA, binder.shownSession(1))
    }

    @Test
    fun `GIVEN the pane already shows the tab and session WHEN the pane binds again THEN nothing happens`() {
        val store = storeWith(sessionA, sessionB)
        val pane = FakePane()
        val binder = SplitPaneBinder(store, listOf(pane), FakeScheduler())

        binder.bind(0, "b")
        pane.calls.clear()
        binder.bind(0, "b")

        assertEquals(emptyList<String>(), pane.calls)
    }

    @Test
    fun `GIVEN another view keeps holding the tab WHEN the pane binds THEN it retries quickly and then slowly`() {
        val store = storeWith(sessionA, sessionB)
        val main = FakePane()
        val pane = FakePane()
        val scheduler = FakeScheduler()
        val binder = SplitPaneBinder(store, listOf(main, pane), scheduler)
        binder.bind(0, "a")

        binder.bind(1, "a")
        val delays = mutableListOf<Long>()
        repeat(22) {
            val (delay, retry) = scheduler.posted.removeAt(0)
            delays += delay
            retry()
        }

        assertTrue(delays.take(20).all { it == SplitPaneBinder.QUICK_RETRY_MS })
        assertEquals(SplitPaneBinder.SLOW_RETRY_MS, delays[20])
        assertEquals(SplitPaneBinder.SLOW_RETRY_MS, delays[21])
        assertEquals(emptyList<String>(), pane.calls.filter { it == "render" })
    }

    @Test
    fun `WHEN the binder is released THEN it stops retrying and lets go of every view`() {
        val store = storeWith(sessionA, sessionB)
        val main = FakePane()
        val pane = FakePane()
        val scheduler = FakeScheduler()
        val binder = SplitPaneBinder(store, listOf(main, pane), scheduler)
        binder.bind(0, "a")
        binder.bind(1, "a")

        binder.release()

        assertEquals(emptyList<Pair<Long, () -> Unit>>(), scheduler.posted)
        assertNull(main.current)
        assertNull(pane.current)
        assertNull(binder.shownTabId(0))
        assertNull(binder.shownTabId(1))
    }

    @Test
    fun `GIVEN three pane views WHEN they bind in order THEN each shows its own tab and never one session twice`() {
        val store = storeWith(sessionA, sessionB)
        val holders = mutableMapOf<EngineSession, String>()
        val views = listOf(FakePane("c", holders), FakePane("a", holders), FakePane("b", holders))
        val shown = mutableListOf<Int>()
        val binder = SplitPaneBinder(store, views, FakeScheduler(), onShown = { shown += it })

        binder.bind(1, "a")
        binder.bind(2, "b")
        binder.bind(0, "c")

        assertEquals(listOf(1, 2, 0), shown)
        assertEquals("a", binder.shownTabId(1))
        assertEquals("b", binder.shownTabId(2))
        assertEquals("c", binder.shownTabId(0))
    }

    @Test
    fun `WHEN a pane is invalidated and then released twice THEN its view detaches its session only once`() {
        val store = storeWith(sessionA, sessionB)
        val pane = FakePane()
        val binder = SplitPaneBinder(store, listOf(pane), FakeScheduler())
        binder.bind(0, "a")
        pane.calls.clear()

        binder.invalidate(0)
        binder.release(0)
        binder.release(0)

        assertEquals(listOf("release"), pane.calls)
        assertNull(pane.current)
        assertNull(binder.shownTabId(0))
    }

    @Test
    fun `GIVEN two views WHEN one asks for the session the other holds THEN it waits and no two views ever share it`() {
        val store = storeWith(sessionA, sessionB)
        val holders = mutableMapOf<EngineSession, String>()
        val first = FakePane("first", holders)
        val second = FakePane("second", holders)
        val scheduler = FakeScheduler()
        val binder = SplitPaneBinder(store, listOf(first, second), scheduler)

        binder.bind(0, "a")
        binder.bind(1, "a")
        assertEquals(emptyList<EngineSession>(), second.rendered)

        binder.bind(0, "b")
        scheduler.runNext()

        assertEquals(listOf(sessionA, sessionB), first.rendered)
        assertEquals(listOf(sessionA), second.rendered)
        assertEquals("first", holders[sessionB])
        assertEquals("second", holders[sessionA])
        assertTrue(holders.size == 2)
    }
}
