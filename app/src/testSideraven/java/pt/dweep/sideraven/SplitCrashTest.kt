/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import mozilla.components.browser.state.state.BrowserState
import mozilla.components.browser.state.state.createTab
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.fenix.R

/** Stage G (ticket 24): per-pane crash covers and their view actions. */
@RunWith(AndroidJUnit4::class)
class SplitCrashTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val colors =
        SideravenChromeColors(
            frameTop = 0xFF112233.toInt(),
            frameBottom = 0xFF112233.toInt(),
            headerBackground = 0xFF222222.toInt(),
            headerText = 0xFFFFFFFF.toInt(),
            accent = 0xFFDDBBAA.toInt(),
            outline = 0xFF444444.toInt(),
            divider = 0xFF555555.toInt(),
        )

    @Before
    fun setUp() {
        SplitView.attach(SplitGroupStore(InMemorySettingsBackend()))
    }

    @After
    fun tearDown() {
        SplitView.dissolve()
    }

    private fun tab(
        id: String,
        crashed: Boolean = false,
    ) = createTab("https://$id.example", id = id, title = "Page $id").let { tab ->
        tab.copy(engineState = tab.engineState.copy(crashed = crashed))
    }

    @Test
    fun `a crash cover covers only the crashed pane among main and extra panes`() {
        val group = SplitGroup(listOf("a", "b", "c"), SplitOrientation.Horizontal, equalSplitRatios(3))
        val state = BrowserState(tabs = listOf(tab("a"), tab("b", crashed = true), tab("c"), tab("outside", crashed = true)))

        val covers = SplitCrashCovers.forState(group, state)

        assertEquals(listOf("a", "b", "c"), covers.paneIds)
        assertFalse(covers.paneIsCovered(0))
        assertTrue(covers.paneIsCovered(1))
        assertFalse(covers.paneIsCovered(2))
        assertEquals(setOf("b"), covers.coveredTabIds)
        assertNull(SplitCrashCovers.forState(null, state).coveredTabIds.firstOrNull())
    }

    @Test
    fun `crash, reload and pane removal transition the per-pane cover cleanly`() {
        val group = SplitGroup(listOf("a", "b", "c"), SplitOrientation.Horizontal, equalSplitRatios(3))
        val initial = SplitCrashCovers.forState(group, BrowserState())

        val crashed = initial.crashed("b")
        assertEquals(setOf("b"), crashed.coveredTabIds)
        assertFalse(crashed.crashed("outside").paneIds.contains("outside"))

        val restored = crashed.restored("b")
        assertTrue(restored.coveredTabIds.isEmpty())

        val twoPanes = SplitCrashCovers.forState(group, BrowserState()).crashed("c").removed("c")
        assertEquals(listOf("a", "b"), twoPanes.paneIds)
        assertTrue(twoPanes.coveredTabIds.isEmpty())

        // Closing a crashed pane follows the normal removal rules: 3 panes -> 2 keep the split;
        // 2 panes -> 1 dissolve it.
        SplitView.start("a", "b")
        SplitView.addPane("c")
        assertTrue(SplitView.removePane("c"))
        assertEquals(listOf("a", "b"), SplitView.group.value?.paneIds)
        assertTrue(SplitView.removePane("b"))
        assertNull(SplitView.group.value)
    }

    @Test
    fun `the global crash banner is hidden only while a displayed split owns the crash UI`() {
        val group = SplitGroup(listOf("a", "b"))
        val displayed = BrowserState(tabs = listOf(tab("a"), tab("b", crashed = true)), selectedTabId = "a")

        assertTrue(splitCrashBannerHidden(splitActive = true, group = group, state = displayed))
        assertFalse(splitCrashBannerHidden(splitActive = false, group = group, state = displayed))
        assertFalse(splitCrashBannerHidden(splitActive = true, group = null, state = displayed))
        // Selection leaving the group hides the split: Fenix's global banner must return.
        val outside = displayed.copy(selectedTabId = "outside")
        assertFalse(splitCrashBannerHidden(splitActive = true, group = group, state = outside))
        // A missing pane tab also stops the split from being displayed.
        val missing = displayed.copy(tabs = listOf(tab("a", crashed = true)))
        assertFalse(splitCrashBannerHidden(splitActive = true, group = group, state = missing))
    }

    @Test
    fun `the crash cover names the page and offers Restore and Close actions`() {
        var restored = 0
        var closed = 0
        val view =
            SplitPaneCrashView(context).apply {
                style(colors)
                onRestore = { restored++ }
                onClose = { closed++ }
            }

        assertTrue(view.isClickable)
        assertEquals("Restore tab", view.restoreButton.text.toString())
        assertEquals("Close tab", view.closeButton.text.toString())
        assertTrue(view.restoreButton.performClick())
        assertTrue(view.closeButton.performClick())
        assertEquals(1, restored)
        assertEquals(1, closed)
        assertEquals(context.getString(R.string.tab_crash_title_2, context.getString(R.string.app_name)), view.titleText)
    }
}
