/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import pt.dweep.sideraven.SplitConnector
import pt.dweep.sideraven.SidebarIntent
import pt.dweep.sideraven.SidebarTab
import pt.dweep.sideraven.SidebarUiState
import pt.dweep.sideraven.theme.SideravenTheme

/** Stage G (ticket 24): split rows announce their group state and accessible close action. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w1280dp-h800dp")
class SidebarSplitAccessibilityUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `a split row announces Split view and offers Close tab as a TalkBack action`() {
        val state =
            SidebarUiState(
                isVisible = true,
                isPrivate = true,
                tabs =
                    listOf(
                        SidebarTab(
                            "a",
                            "Pane one",
                            "https://a.example",
                            icon = null,
                            isSelected = true,
                            split = true,
                            splitConnector = SplitConnector.Below,
                            splitFocused = true,
                        ),
                        SidebarTab("b", "Pane two", "https://b.example", icon = null, isSelected = false, split = true),
                    ),
            )
        composeRule.setContent { SideravenTheme { SidebarContent(state = state, onIntent = {}) } }

        val row = composeRule.onNodeWithContentDescription("Pane one")
        row.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Split view"))
        row.assert(
            SemanticsMatcher("has Close tab action") { node ->
                node.config.getOrNull(SemanticsActions.CustomActions).orEmpty().any { it.label == "Close tab" }
            },
        )
    }
}
