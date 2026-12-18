/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import pt.dweep.sideraven.SidebarMode
import pt.dweep.sideraven.SidebarTab
import pt.dweep.sideraven.SidebarUiState
import pt.dweep.sideraven.theme.SideravenTheme

/** Ticket 31: dragging a tab along the Tab List picks up, ticks on a slot change and settles. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w1280dp-h800dp")
class TabReorderHapticsTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `WHEN a tab is dragged to another slot THEN it picks up once, ticks a slot change and settles once`() {
        val ticks = mutableListOf<HapticFeedbackType>()
        val fake =
            object : HapticFeedback {
                override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                    ticks += hapticFeedbackType
                }
            }
        val tabs =
            (1..3).map { index ->
                SidebarTab("t$index", "Tab $index", "https://$index.example", icon = null, isSelected = index == 1)
            }
        composeRule.setContent {
            CompositionLocalProvider(LocalHapticFeedback provides fake) {
                SideravenTheme {
                    SidebarContent(
                        state = SidebarUiState(isVisible = true, isPrivate = false, tabs = tabs, mode = SidebarMode.Persistent),
                        onIntent = {},
                    )
                }
            }
        }
        val row = composeRule.onNodeWithContentDescription("Tab 1").getBoundsInRoot()
        val target = composeRule.onNodeWithContentDescription("Tab 2").getBoundsInRoot()
        val dy = (target.top + target.bottom) / 2 - (row.top + row.bottom) / 2

        composeRule.onNodeWithContentDescription("Tab 1").performTouchInput {
            down(Offset(30f, height / 2f))
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            repeat(20) {
                moveBy(Offset(0f, dy.toPx() / 20f))
                advanceEventTime(16)
            }
        }
        composeRule.onNodeWithContentDescription("Tab 1").performTouchInput { up() }
        composeRule.waitForIdle()

        assertEquals("ticks=$ticks", 1, ticks.count { it == HapticFeedbackType.LongPress })
        assertTrue("slot tick expected: $ticks", ticks.count { it == HapticFeedbackType.SegmentTick } >= 1)
        assertEquals("ticks=$ticks", 1, ticks.count { it == HapticFeedbackType.GestureEnd })
    }
}
