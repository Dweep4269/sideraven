/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import androidx.test.ext.junit.runners.AndroidJUnit4
import mozilla.components.browser.state.state.createTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/** Ticket 50: the Sidebar's Share goes through Fenix's share sheet, with only the page's URL and title. */
@RunWith(AndroidJUnit4::class)
class SharePageTest {
    @Test
    fun `THEN the share request carries the page's URL, title and privacy`() {
        val request = shareRequest(createTab("https://example.com/a", id = "t", title = "Example"))

        assertEquals("t", request?.tabId)
        assertEquals("https://example.com/a", request?.url)
        assertEquals("Example", request?.title)
        assertEquals(false, request?.private)
    }

    @Test
    fun `WHEN the page has nothing to share THEN there is no request`() {
        assertNull(shareRequest(createTab("about:home", id = "home")))
        assertNull(shareRequest(createTab("about:blank", id = "blank")))
        assertNull(shareRequest(createTab("", id = "empty")))
    }

    @Test
    fun `THEN a private page's request carries its URL, title and privacy, and nothing else`() {
        val request = shareRequest(createTab("https://private.example", id = "p", title = "Private page", private = true))

        assertEquals(true, request?.private)
        assertEquals("Private page", request?.title)
        assertEquals("https://private.example", request?.url)
    }

    @Test
    fun `WHEN the Share intent is handled THEN the page is shared`() {
        var shared = 0
        val handler = SidebarIntentHandler(selectTab = {}, openNewTab = {}, sharePage = { shared++ })

        handler.handle(SidebarIntent.Share, SidebarUiState(isVisible = true, isPrivate = false, tabs = emptyList()))

        assertEquals(1, shared)
    }
}
