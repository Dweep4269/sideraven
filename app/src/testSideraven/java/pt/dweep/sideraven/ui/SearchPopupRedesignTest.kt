/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import pt.dweep.sideraven.theme.SideravenTheme
import pt.dweep.sideraven.ui.menu.SideravenMenuTokens
import pt.dweep.sideraven.websiteSearchOption

/** Ticket 20: the floating Search pop-up wears the shared Sideraven menu language. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w1280dp-h800dp")
class SearchPopupRedesignTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `the search panel style comes straight from the shared menu tokens`() {
        val style = searchPopupPanelStyle()

        assertEquals(SideravenMenuTokens.PanelCorner, style.cornerDp)
        assertEquals(SideravenMenuTokens.PanelStroke, style.strokeDp)
        assertEquals(SideravenMenuTokens.PanelElevation, style.elevationDp)
        assertEquals(SideravenMenuTokens.PanelPadding, style.paddingDp)
    }

    @Test
    fun `the website search action row is a full menu row at least 48dp tall`() {
        val site = websiteSearchOption("https://example.com/search?q=old")!!
        composeRule.setContent {
            SideravenTheme(darkTheme = true) {
                SearchPopup(
                    request = SearchRequest(newTab = false, initialText = "cats"),
                    providers = emptyList(),
                    onSubmit = {},
                    onSuggestion = {},
                    onDismiss = {},
                    options = SearchOptions(websiteSearch = site),
                )
            }
        }

        composeRule.onNodeWithTag(SidebarTestTag.SEARCH_POPUP, useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("Search example.com").assertExists()
        composeRule.onNodeWithTag(SidebarTestTag.SEARCH_WEBSITE).assertHeightIsAtLeast(SideravenMenuTokens.RowMinHeight)
    }

    @Test
    fun `the open home row is a full menu row at least 48dp tall`() {
        composeRule.setContent {
            SideravenTheme(isPrivate = true) {
                SearchPopup(
                    request = SearchRequest(newTab = true),
                    providers = emptyList(),
                    onSubmit = {},
                    onSuggestion = {},
                    onDismiss = {},
                    onOpenHome = {},
                )
            }
        }

        composeRule.onNodeWithTag(SidebarTestTag.SEARCH_OPEN_HOME).assertHeightIsAtLeast(48.dp)
    }
}
