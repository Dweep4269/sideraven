/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.test.runTest
import mozilla.components.concept.awesomebar.AwesomeBar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.fenix.browser.browsingmode.BrowsingMode

/** Ticket 53: open tabs on top of the Search Pop-up, and the Go-to row for address-like text. */
@RunWith(AndroidJUnit4::class)
class SearchPopupTabsFirstTest {
    private class FakeProvider : AwesomeBar.SuggestionProvider {
        override val id = "session"
        override suspend fun onInputChanged(text: String): List<AwesomeBar.SuggestionItem> =
            listOf(
                AwesomeBar.Suggestion(
                    provider = this,
                    id = "tab1",
                    title = "Tab one",
                    description = "Switch to tab",
                    score = 0,
                ),
            )
    }

    @Test
    fun `WHEN the session provider is wrapped THEN its rows are pinned above every source`() = runTest {
        val provider = OpenTabsFirstProvider(FakeProvider(), spaceName = { "Work" })

        val suggestion = provider.onInputChanged("tab").single() as AwesomeBar.Suggestion

        assertEquals(Int.MAX_VALUE, suggestion.score)
        assertEquals("Switch to tab · Work", suggestion.description)
        // Its own headerless group, above Fenix's search action and engine rows.
        assertNull(provider.groupTitle())
    }

    @Test
    fun `THEN the wrapped rows name the wrapper, so the bar replaces them instead of appending`() = runTest {
        val provider = OpenTabsFirstProvider(FakeProvider(), spaceName = { null })

        val suggestion = provider.onInputChanged("tab").single() as AwesomeBar.Suggestion

        assertSame(provider, suggestion.provider)
    }

    @Test
    fun `WHEN there is no Space THEN Fenix's switch hint stays`() = runTest {
        val provider = OpenTabsFirstProvider(FakeProvider(), spaceName = { null })

        val suggestion = provider.onInputChanged("tab").single() as AwesomeBar.Suggestion

        assertEquals("Switch to tab", suggestion.description)
    }

    @Test
    fun `WHEN the text is address-like THEN the Go-to row appears and navigates directly`() = runTest {
        var navigated: String? = null
        val provider =
            GoToProvider(
                goLabel = { "Go to $it" },
                onGo = { navigated = it },
                score = Int.MAX_VALUE - 1,
            )

        assertTrue(provider.onInputChanged("best chairs").isEmpty())
        assertNull(provider.groupTitle())
        val row = provider.onInputChanged("example.com").single() as AwesomeBar.Suggestion
        assertEquals("Go to example.com", row.title)
        assertEquals(Int.MAX_VALUE - 1, row.score)
        row.onSuggestionClicked?.invoke()
        assertEquals("example.com", navigated)
    }

    @Test
    fun `THEN address-like text is detected`() {
        assertTrue("example.com".isAddressLike())
        assertTrue("http://example.com".isAddressLike())
        assertTrue("localhost:8080".isAddressLike())
        assertFalse("best chairs".isAddressLike())
        assertFalse("".isAddressLike())
    }

    @Test
    fun `THEN opening and submitting searches use the current private browsing context`() {
        assertTrue(SidebarSearch.opensInPrivate(BrowsingMode.Private))
        assertFalse(SidebarSearch.opensInPrivate(BrowsingMode.Normal))
    }
}
