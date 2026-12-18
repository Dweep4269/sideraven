/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import mozilla.components.concept.engine.window.WindowRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Stage G (ticket 23): same registrable-domain target=_blank routing. Domain extraction covers
 * subdomains, multi-part suffixes, IPs, localhost and internal/non-web URLs; route decisions only
 * pull same-site opens from a displayed split pane into that same pane.
 */
class SplitLinkRoutingTest {
    @Test
    fun `subdomains and www share their registrable domain`() {
        assertEquals("example.com", splitRegistrableDomainForUrl("https://example.com/a"))
        assertEquals("example.com", splitRegistrableDomainForUrl("https://www.example.com/a"))
        assertEquals("example.com", splitRegistrableDomainForUrl("https://mail.example.com/a"))
        assertEquals("example.com", splitRegistrableDomainForUrl("HTTPS://WWW.Example.COM.:8443/a"))
        assertTrue(splitSameRegistrableDomain("https://www.example.com/", "http://blog.example.com/post"))
        assertFalse(splitSameRegistrableDomain("https://example.com/", "https://example.com.evil.test/"))
        assertFalse(splitSameRegistrableDomain("https://example.com/", "https://notexample.com/"))
        assertFalse(splitSameRegistrableDomain("https://a.example/", "https://b.example/"))
    }

    @Test
    fun `multi-part public suffixes use the effective top-level domain plus one label`() {
        assertEquals("bbc.co.uk", splitRegistrableDomainForUrl("https://www.bbc.co.uk/news"))
        assertEquals("bbc.co.uk", splitRegistrableDomainForUrl("https://news.bbc.co.uk/"))
        assertTrue(splitSameRegistrableDomain("https://www.bbc.co.uk/", "https://news.bbc.co.uk/"))
        assertFalse(splitSameRegistrableDomain("https://www.bbc.co.uk/", "https://foo.co.uk/"))
        assertEquals("example.com.au", splitRegistrableDomain("www.example.com.au"))
        assertEquals("user.github.io", splitRegistrableDomain("www.user.github.io"))
        assertTrue(splitSameRegistrableDomain("https://user.github.io/", "https://docs.user.github.io/"))
        assertFalse(splitSameRegistrableDomain("https://user.github.io/", "https://other.github.io/"))
        // A bare public suffix has no registrable domain to match.
        assertNull(splitRegistrableDomain("co.uk"))
    }

    @Test
    fun `IP addresses match only themselves and localhost matches its subdomains`() {
        assertEquals("192.168.1.20", splitRegistrableDomainForUrl("http://192.168.1.20:8080/a"))
        assertTrue(splitSameRegistrableDomain("http://192.168.1.20/a", "http://192.168.1.20:9000/b"))
        assertFalse(splitSameRegistrableDomain("http://192.168.1.20/", "http://192.168.1.21/"))
        assertEquals("[2001:db8::1]", splitRegistrableDomainForUrl("http://[2001:DB8::1]:8080/"))
        assertTrue(splitSameRegistrableDomain("http://[2001:db8::1]/a", "http://[2001:db8::1]:81/b"))
        assertEquals("localhost", splitRegistrableDomainForUrl("http://localhost:3000/"))
        assertTrue(splitSameRegistrableDomain("http://localhost:3000/a", "http://localhost:4000/b"))
        assertTrue(splitSameRegistrableDomain("http://app.localhost/", "http://api.localhost/"))
        assertFalse(splitSameRegistrableDomain("http://localhost/", "http://localhost.evil.test/"))
    }

    @Test
    fun `internal and non-web schemes are not registrable domains and fail safely`() {
        assertNull(splitLinkHost("about:blank"))
        assertNull(splitLinkHost("about:config"))
        assertNull(splitLinkHost("file:///sdcard/page.html"))
        assertNull(splitLinkHost("data:text/html,<h1>Hi</h1>"))
        assertNull(splitLinkHost("javascript:void(0)"))
        assertNull(splitLinkHost("https://"))
        assertNull(splitLinkHost("not a url"))
        assertFalse(splitSameRegistrableDomain("about:blank", "about:blank"))
        assertFalse(splitSameRegistrableDomain("about:config", "about:preferences"))
        assertFalse(splitSameRegistrableDomain(null, "https://example.com/"))
        assertFalse(splitSameRegistrableDomain("https://example.com/", ""))
    }

    @Test
    fun `a same-domain new-window request from a displayed pane routes into that pane`() {
        assertEquals(
            SplitNewWindowRoute.InPane,
            splitNewWindowRoute(
                requestTabId = "a",
                requestType = WindowRequest.Type.OPEN,
                requestUrl = "https://sub.example.com/article",
                sourceUrl = "https://example.com/page",
                paneIds = listOf("a", "b"),
                splitDisplayed = true,
            ),
        )
        assertEquals(
            SplitNewWindowRoute.InPane,
            splitNewWindowRoute(
                requestTabId = "b",
                requestType = WindowRequest.Type.OPEN,
                requestUrl = "https://news.example.com/article",
                sourceUrl = "https://www.example.com/page",
                paneIds = listOf("a", "b", "c"),
                splitDisplayed = true,
            ),
        )
    }

    @Test
    fun `external, internal and non-pane new-window requests keep the existing new-tab route`() {
        assertEquals(
            SplitNewWindowRoute.NewTab,
            splitNewWindowRoute(
                requestTabId = "a",
                requestType = WindowRequest.Type.OPEN,
                requestUrl = "https://other.example/article",
                sourceUrl = "https://example.com/page",
                paneIds = listOf("a", "b"),
                splitDisplayed = true,
            ),
        )
        assertEquals(
            SplitNewWindowRoute.NewTab,
            splitNewWindowRoute(
                requestTabId = "a",
                requestType = WindowRequest.Type.OPEN,
                requestUrl = "about:blank",
                sourceUrl = "https://example.com/page",
                paneIds = listOf("a", "b"),
                splitDisplayed = true,
            ),
        )
        assertEquals(
            SplitNewWindowRoute.NotApplicable,
            splitNewWindowRoute(
                requestTabId = "a",
                requestType = WindowRequest.Type.CLOSE,
                requestUrl = "https://sub.example.com/",
                sourceUrl = "https://example.com/",
                paneIds = listOf("a", "b"),
                splitDisplayed = true,
            ),
        )
        assertEquals(
            SplitNewWindowRoute.NotApplicable,
            splitNewWindowRoute(
                requestTabId = "outside",
                requestType = WindowRequest.Type.OPEN,
                requestUrl = "https://sub.example.com/",
                sourceUrl = "https://example.com/",
                paneIds = listOf("a", "b"),
                splitDisplayed = true,
            ),
        )
        assertEquals(
            SplitNewWindowRoute.NotApplicable,
            splitNewWindowRoute(
                requestTabId = "a",
                requestType = WindowRequest.Type.OPEN,
                requestUrl = "https://sub.example.com/",
                sourceUrl = "https://example.com/",
                paneIds = listOf("a", "b"),
                splitDisplayed = false,
            ),
        )
    }
}
