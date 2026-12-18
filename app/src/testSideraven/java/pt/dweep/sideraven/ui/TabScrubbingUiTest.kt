/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.fenix.R
import org.robolectric.annotation.Config
import pt.dweep.sideraven.InMemorySidebarModeStore
import pt.dweep.sideraven.SCRUB_HOLD_MS
import pt.dweep.sideraven.SidebarIntent
import pt.dweep.sideraven.SidebarLook
import pt.dweep.sideraven.SidebarMode
import pt.dweep.sideraven.SidebarTab
import pt.dweep.sideraven.SidebarUiState
import pt.dweep.sideraven.settings.SidebarPreferences
import pt.dweep.sideraven.theme.SideravenTheme

/** Tickets 48 and 37: fast tab scrubbing with a visible hold-to-arm edge pill. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w1280dp-h800dp")
class TabScrubbingUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val intents = mutableListOf<SidebarIntent>()
    private val ticks = mutableListOf<HapticFeedbackType>()
    private val fakeHaptics =
        object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                ticks += hapticFeedbackType
            }
        }

    private fun state(
        tabScrubbing: Boolean = true,
        haptics: Boolean = true,
        count: Int = 30,
        mode: SidebarMode = SidebarMode.Persistent,
        arranging: Boolean = false,
    ): SidebarUiState =
        SidebarUiState(
            isVisible = true,
            isPrivate = false,
            mode = mode,
            tabs =
                (1..count).map { index ->
                    SidebarTab(
                        id = "t$index",
                        title = "Tab $index",
                        url = "https://site$index.example",
                        icon = null,
                        isSelected = index == 1,
                    )
                },
            arranging = arranging,
            look = SidebarLook(tabScrubbing = tabScrubbing, haptics = haptics),
        )

    private fun render(state: SidebarUiState) {
        composeRule.setContent {
            CompositionLocalProvider(LocalHapticFeedback provides fakeHaptics) {
                SideravenTheme { SidebarContent(state = state, onIntent = { intents += it }) }
            }
        }
        composeRule.waitForIdle()
    }

    private fun pillBounds(): Rect = composeRule.onNodeWithTag(SidebarTestTag.TAB_SCRUB).fetchSemanticsNode().boundsInRoot

    private fun rowBounds(label: String): Rect = composeRule.onNodeWithContentDescription(label).fetchSemanticsNode().boundsInRoot

    private fun rowAt(y: Float): String? {
        for (index in 1..40) {
            val bounds = runCatching { rowBounds("Tab $index") }.getOrNull() ?: continue
            if (y >= bounds.top && y < bounds.bottom) return "Tab $index"
        }
        return null
    }

    private fun visibleRows(): List<Pair<String, Rect>> =
        (1..40)
            .mapNotNull { index ->
                val label = "Tab $index"
                val bounds = runCatching { rowBounds(label) }.getOrNull() ?: return@mapNotNull null
                label to bounds
            }.sortedBy { it.second.top }

    private fun holdThenDragTo(target: Pair<String, Rect>, holdMs: Long = SCRUB_HOLD_MS + 50L): Float {
        val pill = pillBounds()
        val start = Offset(pill.center.x, pill.center.y)
        val end = Offset(pill.center.x, target.second.center.y)
        composeRule.onRoot().performTouchInput {
            down(start)
            advanceEventTime(holdMs)
            repeat(8) {
                moveBy(Offset(0f, (end.y - start.y) / 8f))
                advanceEventTime(16)
            }
            up()
        }
        composeRule.waitForIdle()
        return end.y
    }

    private fun labelAt(y: Float): String =
        rowAt(y) ?: visibleRows().minByOrNull { kotlin.math.abs(it.second.center.y - y) }!!.first

    private fun tabIdOf(label: String): String = "t${label.removePrefix("Tab ")}"

    @Test
    fun `GIVEN scrubbing off THEN the handle is absent and the switch writes the store`() {
        render(state(tabScrubbing = false))
        composeRule.onAllNodesWithTag(SidebarTestTag.TAB_SCRUB).assertCountEquals(0)

        val context = ApplicationProvider.getApplicationContext<Context>()
        val screen = PreferenceManager(context).createPreferenceScreen(context)
        val store = InMemorySidebarModeStore()
        assertTrue(store.tabScrubbing.value)
        val switch =
            SidebarPreferences.switchFor(
                context,
                screen,
                SidebarPreferences.TAB_SCRUBBING_KEY,
                store.tabScrubbing,
                R.string.sideraven_settings_tab_scrubbing,
                R.string.sideraven_settings_tab_scrubbing_summary,
            )
        switch.callChangeListener(false)
        assertFalse(store.tabScrubbing.value)
    }

    @Test
    fun `WHEN the list is short THEN the handle is hidden`() {
        render(state(count = 2))
        composeRule.onAllNodesWithTag(SidebarTestTag.TAB_SCRUB).assertCountEquals(0)
    }

    @Test
    fun `WHEN labels are hidden or Arrange Mode is on THEN the handle is hidden`() {
        render(state(mode = SidebarMode.Collapsed))
        composeRule.onAllNodesWithTag(SidebarTestTag.TAB_SCRUB).assertCountEquals(0)
    }

    @Test
    fun `WHEN arranging THEN the handle is hidden`() {
        render(state(arranging = true))
        composeRule.onAllNodesWithTag(SidebarTestTag.TAB_SCRUB).assertCountEquals(0)
    }

    @Test
    fun `WHEN the list scrolls THEN the handle sits on the inner edge in the lower half`() {
        render(state())
        val pill = pillBounds()
        val list = composeRule.onNodeWithTag(SidebarTestTag.TAB_LIST).fetchSemanticsNode().boundsInRoot
        assertTrue("pill=$pill list=$list", pill.center.y > list.center.y)
        assertTrue("pill=$pill list=$list", pill.center.x > list.center.x)
        assertTrue("pill should be wider than its hairline", pill.width > pill.height * 0.3f)
    }

    @Test
    fun `WHEN the pill is tapped quickly THEN nothing is selected or scrubbed`() {
        render(state())
        val pill = pillBounds()
        composeRule.onRoot().performTouchInput {
            down(Offset(pill.center.x, pill.center.y))
            advanceEventTime(40)
            up()
        }
        composeRule.waitForIdle()

        assertEquals(emptyList<SidebarIntent>(), intents)
        assertEquals(emptyList<HapticFeedbackType>(), ticks)
    }

    @Test
    fun `WHEN a row is tapped normally THEN it selects once without a haptic`() {
        render(state())
        val row = rowBounds("Tab 2")
        composeRule.onRoot().performTouchInput { click(Offset(row.center.x - 40f, row.center.y)) }
        composeRule.waitForIdle()

        assertEquals(listOf<SidebarIntent>(SidebarIntent.SelectTab("t2")), intents)
        assertEquals(emptyList<HapticFeedbackType>(), ticks)
    }

    @Test
    fun `WHEN the finger moves before the hold threshold THEN nothing scrubs or selects`() {
        render(state())
        val pill = pillBounds()
        composeRule.onRoot().performTouchInput {
            down(Offset(pill.center.x, pill.center.y))
            repeat(6) {
                moveBy(Offset(0f, -20f))
                advanceEventTime(16)
            }
            up()
        }
        composeRule.waitForIdle()

        assertEquals(emptyList<SidebarIntent>(), intents)
        assertEquals(emptyList<HapticFeedbackType>(), ticks)
    }

    @Test
    fun `GIVEN a press just around the pill THEN holding past the long-press timeout starts no Tab Drag`() {
        render(state())
        val pill = pillBounds()
        // Inside the block pad around the trigger, outside the trigger itself.
        val point = Offset(pill.left - 8f, pill.center.y)
        composeRule.onRoot().performTouchInput {
            down(point)
            advanceEventTime(700)
            moveBy(Offset(0f, 80f))
            advanceEventTime(16)
            up()
        }
        composeRule.waitForIdle()

        assertTrue(
            "intents=$intents",
            intents.none { it is SidebarIntent.MoveTab || it is SidebarIntent.CloseTab },
        )
    }

    @Test
    fun `WHEN the pill is held and dragged across a row THEN it confirms, ticks and release selects`() {
        render(state())
        val pill = pillBounds()
        val startLabel = rowAt(pill.center.y)
        val rows = visibleRows()
        val startRow = rows.firstOrNull { it.first == startLabel } ?: rows.first { it.second.top <= pill.center.y && it.second.bottom >= pill.center.y }
        val startIndex = rows.indexOf(startRow)
        val target = rows.getOrNull(startIndex + 1) ?: rows[startIndex - 1]

        val endY = holdThenDragTo(target)
        val selected = labelAt(endY)

        assertEquals(listOf<SidebarIntent>(SidebarIntent.SelectTab(tabIdOf(selected))), intents)
        assertEquals(1, ticks.count { it == HapticFeedbackType.LongPress })
        assertTrue("ticks=$ticks", ticks.count { it == HapticFeedbackType.SegmentTick } >= 1)
        assertEquals(emptyList<SidebarIntent>(), intents.filter { it is SidebarIntent.CloseTab || it is SidebarIntent.MoveTab })
    }

    @Test
    fun `WHEN the scrub bubble is shown THEN it is visible while armed and gone after release`() {
        render(state())
        val pill = pillBounds()
        composeRule.onRoot().performTouchInput {
            down(Offset(pill.center.x, pill.center.y))
            advanceEventTime(SCRUB_HOLD_MS + 50L)
            moveBy(Offset(0f, -12f))
            advanceEventTime(16)
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(SidebarTestTag.TAB_SCRUB_BUBBLE).assertExists()
        assertEquals(emptyList<SidebarIntent>(), intents)

        composeRule.onRoot().performTouchInput { up() }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag(SidebarTestTag.TAB_SCRUB_BUBBLE).assertCountEquals(0)
    }

    @Test
    fun `GIVEN haptic feedback off WHEN holding and dragging THEN nothing ticks and release still selects`() {
        render(state(haptics = false))
        val pill = pillBounds()
        val rows = visibleRows()
        val startIndex = rows.indexOfFirst { pill.center.y >= it.second.top && pill.center.y < it.second.bottom }.coerceAtLeast(0)
        val target = rows.getOrNull(startIndex + 1) ?: rows.getOrNull(startIndex - 1) ?: error("no rows")

        val endY = holdThenDragTo(target)
        val selected = labelAt(endY)

        assertEquals(listOf<SidebarIntent>(SidebarIntent.SelectTab(tabIdOf(selected))), intents)
        assertEquals(emptyList<HapticFeedbackType>(), ticks)
    }

    @Test
    fun `THEN swipe to close on a row still closes the tab while scrubbing is on`() {
        render(state(count = 2))

        composeRule.onNodeWithContentDescription("Tab 1").performTouchInput { swipeLeft() }
        composeRule.waitForIdle()

        assertEquals(listOf<SidebarIntent>(SidebarIntent.CloseTab("t1")), intents)
    }

    @Test
    fun `WHEN a left swipe starts on the pill THEN swipe to close still closes the tab under it`() {
        render(state())
        val pill = pillBounds()
        val label = rowAt(pill.center.y) ?: visibleRows().minByOrNull { kotlin.math.abs(it.second.center.y - pill.center.y) }!!.first
        val id = tabIdOf(label)

        composeRule.onRoot().performTouchInput {
            down(Offset(pill.center.x, pill.center.y))
            repeat(12) {
                moveBy(Offset(-15f, 0f))
                advanceEventTime(16)
            }
            up()
        }
        composeRule.waitForIdle()

        assertEquals(listOf<SidebarIntent>(SidebarIntent.CloseTab(id)), intents)
    }
}
