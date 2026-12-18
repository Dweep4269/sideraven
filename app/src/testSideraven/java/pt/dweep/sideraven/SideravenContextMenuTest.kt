/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import mozilla.components.browser.state.action.ContentAction
import mozilla.components.browser.state.selector.findTab
import mozilla.components.browser.state.state.BrowserState
import mozilla.components.browser.state.state.SessionState
import mozilla.components.browser.state.state.createTab
import mozilla.components.browser.state.store.BrowserStore
import mozilla.components.concept.engine.HitResult
import mozilla.components.feature.contextmenu.ContextMenuCandidate
import mozilla.components.feature.contextmenu.ContextMenuUseCases
import mozilla.components.support.base.facts.Action
import mozilla.components.support.base.facts.processor.CollectionProcessor
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Ticket 41: Sideraven's link/image long-press menu keeps upstream candidates and behaviour. */
@RunWith(AndroidJUnit4::class)
class SideravenContextMenuTest {
    private val testDispatcher = StandardTestDispatcher()
    private lateinit var store: BrowserStore

    @Before
    fun setUp() {
        store =
            BrowserStore(
                BrowserState(
                    tabs = listOf(createTab("https://example.com", id = "tab")),
                    selectedTabId = "tab",
                ),
            )
    }

    @After
    fun tearDown() {
        store.dispatch(ContentAction.ConsumeHitResultAction("tab"))
    }

    private fun candidate(
        id: String,
        label: String,
        show: (SessionState, HitResult) -> Boolean = { _, _ -> true },
        action: (SessionState, HitResult) -> Unit = { _, _ -> },
    ) = ContextMenuCandidate(id = id, label = label, showFor = show, action = action)

    @Test
    fun `WHEN a link is long-pressed THEN only matching candidates are listed with their labels and title`() =
        runTest(testDispatcher) {
            val view = FakeContextMenuView()
            var haptics = 0
            val candidates =
                listOf(
                    candidate("open", "Open link in new tab"),
                    candidate("image", "Copy image", show = { _, _ -> false }),
                    candidate("share", "Share link"),
                )
            val feature =
                SideravenContextMenuFeature(
                    store = store,
                    candidates = candidates,
                    useCases = ContextMenuUseCases(store),
                    view = view,
                    haptic = { haptics++ },
                    mainDispatcher = testDispatcher,
                )
            CollectionProcessor.withFactCollection { facts ->
                feature.start()
                store.dispatch(
                    ContentAction.UpdateHitResultAction("tab", HitResult.UNKNOWN("https://link.example")),
                )
                testDispatcher.scheduler.advanceUntilIdle()

                assertEquals(1, view.shows.size)
                val show = view.shows.single()
                assertEquals("tab", show.tabId)
                assertEquals("https://link.example", show.title)
                assertEquals(listOf("open", "share"), show.entries.map { it.id })
                assertEquals(
                    listOf("Open link in new tab", "Share link"),
                    show.entries.map { it.label },
                )
                assertEquals(1, haptics)
                val display = facts.single { it.action == Action.DISPLAY }
                assertEquals("Open link in new tab, Share link", display.value)
            }
            feature.stop()
        }

    @Test
    fun `WHEN a menu item is selected THEN the candidate action runs and the hit result is consumed`() =
        runTest(testDispatcher) {
            val view = FakeContextMenuView()
            var actedLink: String? = null
            val candidates =
                listOf(
                    candidate("open", "Open link in new tab") { _, hitResult ->
                        actedLink = (hitResult as HitResult.UNKNOWN).src
                    },
                )
            val feature =
                SideravenContextMenuFeature(
                    store = store,
                    candidates = candidates,
                    useCases = ContextMenuUseCases(store),
                    view = view,
                    mainDispatcher = testDispatcher,
                )
            CollectionProcessor.withFactCollection { facts ->
                feature.start()
                store.dispatch(
                    ContentAction.UpdateHitResultAction("tab", HitResult.UNKNOWN("https://link.example")),
                )
                testDispatcher.scheduler.advanceUntilIdle()

                view.feature!!.onMenuItemSelected("tab", "open")
                testDispatcher.scheduler.advanceUntilIdle()

                assertEquals("https://link.example", actedLink)
                assertNull(store.state.findTab("tab")?.content?.hitResult)
                val click = facts.single { it.action == Action.CLICK }
                assertEquals("open", click.metadata?.get("item"))
                assertFalse(view.showing)
                assertTrue(view.hides >= 1)
            }
            feature.stop()
        }

    @Test
    fun `WHEN the menu is cancelled THEN the hit result is consumed and no action runs`() =
        runTest(testDispatcher) {
            val view = FakeContextMenuView()
            var actions = 0
            val candidates =
                listOf(
                    candidate("open", "Open link in new tab") { _, _ -> actions++ },
                )
            val feature =
                SideravenContextMenuFeature(
                    store = store,
                    candidates = candidates,
                    useCases = ContextMenuUseCases(store),
                    view = view,
                    mainDispatcher = testDispatcher,
                )
            feature.start()
            store.dispatch(
                ContentAction.UpdateHitResultAction("tab", HitResult.UNKNOWN("https://link.example")),
            )
            testDispatcher.scheduler.advanceUntilIdle()
            assertTrue(view.showing)

            view.feature!!.onMenuCancelled("tab")
            testDispatcher.scheduler.advanceUntilIdle()

            assertEquals(0, actions)
            assertNull(store.state.findTab("tab")?.content?.hitResult)
            assertFalse(view.showing)
            feature.stop()
        }

    @Test
    fun `WHEN no candidate matches THEN the hit result is consumed without haptic or menu`() =
        runTest(testDispatcher) {
            val view = FakeContextMenuView()
            var haptics = 0
            val feature =
                SideravenContextMenuFeature(
                    store = store,
                    candidates = listOf(candidate("open", "Open link in new tab", show = { _, _ -> false })),
                    useCases = ContextMenuUseCases(store),
                    view = view,
                    haptic = { haptics++ },
                    mainDispatcher = testDispatcher,
                )
            feature.start()
            store.dispatch(
                ContentAction.UpdateHitResultAction("tab", HitResult.IMAGE_SRC("https://img.example/a.png", "https://img.example/a.png")),
            )
            testDispatcher.scheduler.advanceUntilIdle()

            assertTrue(view.shows.isEmpty())
            assertEquals(0, haptics)
            assertNull(store.state.findTab("tab")?.content?.hitResult)
            feature.stop()
        }

    @Test
    fun `WHEN the hit result clears THEN the visible menu is hidden`() =
        runTest(testDispatcher) {
            val view = FakeContextMenuView()
            val feature =
                SideravenContextMenuFeature(
                    store = store,
                    candidates = listOf(candidate("open", "Open link in new tab")),
                    useCases = ContextMenuUseCases(store),
                    view = view,
                    mainDispatcher = testDispatcher,
                )
            feature.start()
            store.dispatch(
                ContentAction.UpdateHitResultAction("tab", HitResult.UNKNOWN("https://link.example")),
            )
            testDispatcher.scheduler.advanceUntilIdle()
            assertTrue(view.showing)
            val hidesBefore = view.hides

            store.dispatch(ContentAction.ConsumeHitResultAction("tab"))
            testDispatcher.scheduler.advanceUntilIdle()

            assertEquals(hidesBefore + 1, view.hides)
            assertFalse(view.showing)
            feature.stop()
        }

    @Test
    fun `WHEN the hit result changes while the menu shows THEN the existing menu is reattached without another haptic`() =
        runTest(testDispatcher) {
            val view = FakeContextMenuView()
            var haptics = 0
            val feature =
                SideravenContextMenuFeature(
                    store = store,
                    candidates = listOf(candidate("open", "Open link in new tab")),
                    useCases = ContextMenuUseCases(store),
                    view = view,
                    haptic = { haptics++ },
                    mainDispatcher = testDispatcher,
                )
            feature.start()
            store.dispatch(ContentAction.UpdateHitResultAction("tab", HitResult.UNKNOWN("https://one.example")))
            testDispatcher.scheduler.advanceUntilIdle()
            store.dispatch(ContentAction.UpdateHitResultAction("tab", HitResult.UNKNOWN("https://two.example")))
            testDispatcher.scheduler.advanceUntilIdle()

            assertEquals(1, view.shows.size)
            assertEquals(1, haptics)
            assertEquals(1, view.reattaches)
            feature.stop()
        }

    @Test
    fun `WHEN the Private screen locks and the feature stops THEN the menu hides only if shouldHide says so`() =
        runTest(testDispatcher) {
            val view = FakeContextMenuView()
            val feature =
                SideravenContextMenuFeature(
                    store = store,
                    candidates = listOf(candidate("open", "Open link in new tab")),
                    useCases = ContextMenuUseCases(store),
                    view = view,
                    mainDispatcher = testDispatcher,
                    shouldHide = { true },
                )
            feature.start()
            store.dispatch(
                ContentAction.UpdateHitResultAction("tab", HitResult.UNKNOWN("https://link.example")),
            )
            testDispatcher.scheduler.advanceUntilIdle()
            assertTrue(view.showing)
            val hidesBefore = view.hides

            feature.stop()

            assertFalse(view.showing)
            assertEquals(hidesBefore + 1, view.hides)

            store.dispatch(ContentAction.ConsumeHitResultAction("tab"))
        }

    @Test
    fun `WHEN the feature stops without shouldHide THEN the menu stays for normal tab switches`() =
        runTest(testDispatcher) {
            val view = FakeContextMenuView()
            val feature =
                SideravenContextMenuFeature(
                    store = store,
                    candidates = listOf(candidate("open", "Open link in new tab")),
                    useCases = ContextMenuUseCases(store),
                    view = view,
                    mainDispatcher = testDispatcher,
                    shouldHide = { false },
                )
            feature.start()
            store.dispatch(
                ContentAction.UpdateHitResultAction("tab", HitResult.UNKNOWN("https://link.example")),
            )
            testDispatcher.scheduler.advanceUntilIdle()
            val hidesBefore = view.hides

            feature.stop()

            assertTrue(view.showing)
            assertEquals(hidesBefore, view.hides)
            store.dispatch(ContentAction.ConsumeHitResultAction("tab"))
        }

    @Test
    fun `THEN the title and entry mapping matches the upstream hit-result choices`() {
        assertEquals("https://link.example", sideravenContextMenuTitle(HitResult.UNKNOWN("https://link.example")))
        assertEquals("https://img.example/a.png", sideravenContextMenuTitle(HitResult.IMAGE_SRC("src", "https://img.example/a.png")))
        assertEquals("Photo", sideravenContextMenuTitle(HitResult.IMAGE("https://img.example/a.png", title = "Photo")))
        assertEquals("https://img.example/a.png", sideravenContextMenuTitle(HitResult.IMAGE("https://img.example/a.png")))
        assertEquals("https://video.example/v.mp4", sideravenContextMenuTitle(HitResult.VIDEO("https://video.example/v.mp4")))
        assertEquals("Song", sideravenContextMenuTitle(HitResult.AUDIO("https://audio.example/a.mp3", title = "Song")))
        assertEquals("about:blank", sideravenContextMenuTitle(HitResult.PHONE("tel:123")))

        val tab = createTab("https://example.com", id = "tab")
        val entries =
            sideravenContextMenuEntries(
                candidates =
                    listOf(
                        candidate("a", "First"),
                        candidate("b", "Second", show = { _, _ -> false }),
                        candidate("c", "Third"),
                    ),
                tab = tab,
                hitResult = HitResult.UNKNOWN("https://link.example"),
            )
        assertEquals(
            listOf(SideravenContextMenuEntry("a", "First"), SideravenContextMenuEntry("c", "Third")),
            entries,
        )
    }

    private data class ShowCall(
        val tabId: String,
        val title: String,
        val entries: List<SideravenContextMenuEntry>,
    )

    private class FakeContextMenuView : SideravenContextMenuView {
        var showing = false
        var hides = 0
        var reattaches = 0
        val shows = mutableListOf<ShowCall>()
        var feature: SideravenContextMenuFeature? = null

        override fun isShowing(): Boolean = showing

        override fun show(
            tabId: String,
            title: String,
            entries: List<SideravenContextMenuEntry>,
            feature: SideravenContextMenuFeature,
        ) {
            showing = true
            shows += ShowCall(tabId, title, entries)
            this.feature = feature
        }

        override fun reattach(feature: SideravenContextMenuFeature) {
            reattaches++
            this.feature = feature
        }

        override fun hide() {
            showing = false
            hides++
        }
    }
}
