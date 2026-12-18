/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui

import android.graphics.Bitmap
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import mozilla.components.browser.state.search.SearchEngine
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import pt.dweep.sideraven.WebsiteSearchOption
import pt.dweep.sideraven.theme.SideravenTheme
import pt.dweep.sideraven.websiteSearchOption

/** Ticket 21: the Search Pop-up's website search row beside the unchanged engines. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w1280dp-h800dp")
class WebsiteSearchOptionUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val icon = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
    private val google = SearchEngine("google", "Google", icon, type = SearchEngine.Type.BUNDLED)
    private val ddg = SearchEngine("ddg", "DuckDuckGo", icon, type = SearchEngine.Type.BUNDLED)
    private val submitted = mutableListOf<String>()
    private val websiteSubmitted = mutableListOf<Pair<String, WebsiteSearchOption>>()
    private var controller: FieldController? = null

    private val edit
        get() = requireNotNull(controller?.edit) { "the field never attached" }

    private fun show(
        site: WebsiteSearchOption?,
        initialText: String = "",
    ) = composeRule.setContent {
        SideravenTheme {
            SearchPopup(
                request = SearchRequest(newTab = false, initialText = initialText),
                providers = emptyList(),
                onSubmit = { submitted += it },
                onSuggestion = {},
                onDismiss = {},
                options =
                    SearchOptions(
                        engines = listOf(google, ddg),
                        defaultEngine = google,
                        websiteSearch = site,
                        onSubmitWebsite = { text, option -> websiteSubmitted += text to option },
                    ),
                fieldController = { controller = it },
            )
        }
    }

    @Test
    fun `WHEN on an http page with text typed THEN the website row sits under the field and searches it`() {
        val site = websiteSearchOption("https://www.example.com/search?q=old")!!
        show(site)

        // Nothing typed yet: the row waits for the query.
        composeRule.onAllNodesWithTag(SidebarTestTag.SEARCH_WEBSITE).assertCountEquals(0)
        composeRule.runOnIdle { edit.setText("cats") }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Search example.com").assertExists()
        composeRule.onNodeWithTag(SidebarTestTag.SEARCH_WEBSITE).performClick()

        assertEquals(listOf("cats" to site), websiteSubmitted)
        assertEquals(emptyList<String>(), submitted)
    }

    @Test
    fun `THEN the engine list entries are unchanged beside the website row`() {
        val site = websiteSearchOption("https://example.com/article")!!
        show(site, initialText = "example.com")
        composeRule.waitForIdle()

        composeRule.onNodeWithTag(SidebarTestTag.SEARCH_WEBSITE).assertExists()
        composeRule.onNodeWithTag(SidebarTestTag.SEARCH_ENGINE_CHIP).performClick()
        composeRule.onNodeWithText("DuckDuckGo").assertExists()
        composeRule.onNodeWithText("Google").assertExists()

        // The fallback site's option uses the site operator rather than a made-up search URL.
        assertEquals(true, site.usesSiteFallback)
        assertEquals("site:example.com cats", site.siteOperatorQuery("cats"))
    }

    @Test
    fun `GIVEN no qualifying site THEN there is no website row`() {
        show(null, initialText = "about:blank")
        composeRule.waitForIdle()

        composeRule.onAllNodesWithTag(SidebarTestTag.SEARCH_WEBSITE).assertCountEquals(0)
    }
}
