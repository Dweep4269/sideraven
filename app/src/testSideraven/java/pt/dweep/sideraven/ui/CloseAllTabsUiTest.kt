/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import pt.dweep.sideraven.SidebarIntent
import pt.dweep.sideraven.SidebarMode
import pt.dweep.sideraven.SidebarSpace
import pt.dweep.sideraven.SidebarTab
import pt.dweep.sideraven.SidebarUiState
import pt.dweep.sideraven.theme.SideravenTheme

/** "Close all tabs" in every tab's long-press menu (#22). */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w1280dp-h800dp")
class CloseAllTabsUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val intents = mutableListOf<SidebarIntent>()

    private fun render() {
        val state =
            SidebarUiState(
                isVisible = true,
                isPrivate = false,
                tabs =
                    listOf(
                        SidebarTab("1", "One", "https://one.example", icon = null, isSelected = true),
                        SidebarTab("2", "Two", "https://two.example", icon = null, isSelected = false),
                    ),
                mode = SidebarMode.Persistent,
                spaces = listOf(SidebarSpace("h", "Home", "🏠", "ember", isCurrent = true, unpinnedCount = 2)),
            )
        composeRule.setContent { SideravenTheme { SidebarContent(state = state, onIntent = { intents += it }) } }
    }

    @Test
    fun `THEN a tab's long-press menu offers Close all tabs`() {
        render()

        composeRule.onNodeWithContentDescription("One").performTouchInput { longClick() }
        composeRule.onNodeWithText("Close all tabs").assertIsDisplayed()
    }

    @Test
    fun `WHEN Close all tabs is chosen THEN the current Space's tab list closes`() {
        render()

        composeRule.onNodeWithContentDescription("One").performTouchInput { longClick() }
        composeRule.onNodeWithTag(SidebarTestTag.CLOSE_ALL_TABS).performClick()

        assertEquals(listOf<SidebarIntent>(SidebarIntent.CloseUnpinnedTabs("h")), intents)
    }
}
