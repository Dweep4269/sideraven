/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Ticket 21 (Q4a): website search option and its URL/fallback builder. */
@RunWith(AndroidJUnit4::class)
class WebsiteSearchTest {
    @Test
    fun `only http and https pages qualify for a website search option`() {
        assertNull(websiteSearchOption(null))
        assertNull(websiteSearchOption(""))
        assertNull(websiteSearchOption("about:blank"))
        assertNull(websiteSearchOption("file:///sdcard/index.html"))
        assertNull(websiteSearchOption("not a url"))

        val option = websiteSearchOption("https://www.Example.com/article?x=1")!!
        assertEquals("example.com", option.host)
        assertEquals("www.example.com", option.authority)
        assertEquals("https", option.scheme)
        assertEquals("/article", option.path)
        assertNull(option.queryParam)
        assertTrue(option.usesSiteFallback)
    }

    @Test
    fun `a q parameter on the page builds the site's own search URL`() {
        val option = websiteSearchOption("https://www.example.com/search?q=old#top")!!

        assertEquals("q", option.queryParam)
        assertFalse(option.usesSiteFallback)
        assertEquals("https://www.example.com/search?q=cats%20%26%20dogs#top", option.searchUrl("cats & dogs"))
        assertEquals("search?q=new#top", option.searchUrl("new")!!.substringAfter("example.com/"))

        // Other query parameters and the fragment are preserved; only the matched q/s pair changes.
        val rich = websiteSearchOption("https://example.com/search?lang=en&q=old&s=keep#frag")!!
        assertEquals("https://example.com/search?lang=en&q=new&s=keep#frag", rich.searchUrl("new"))
        assertEquals("s", websiteSearchOption("https://example.com/search?lang=en&s=old")!!.queryParam)
    }

    @Test
    fun `an s parameter on the page also builds a site search URL and keeps http and ports`() {
        val option = websiteSearchOption("http://www.example.org/find/?s=old")!!

        assertEquals("example.org", option.host)
        assertEquals("www.example.org", option.authority)
        assertEquals("http", option.scheme)
        assertEquals("s", option.queryParam)
        assertEquals("http://www.example.org/find/?s=news", option.searchUrl("news"))

        val local = websiteSearchOption("http://localhost:8080/search?q=x")!!
        assertEquals("localhost:8080", local.authority)
        assertEquals("http://localhost:8080/search?q=hello%20world", local.searchUrl("hello world"))
    }

    @Test
    fun `q wins over s when both appear and a site without either uses the site operator`() {
        val both = websiteSearchOption("https://example.com/search?q=one&s=two")!!
        assertEquals("q", both.queryParam)
        // The other parameter (here s) is preserved; only the matched q pair changes.
        assertEquals("https://example.com/search?q=two&s=two", both.searchUrl("two"))

        val plain = websiteSearchOption("https://example.com/docs/page")!!
        assertNull(plain.searchUrl("cats"))
        assertTrue(plain.usesSiteFallback)
        assertEquals("site:example.com cats", plain.siteOperatorQuery(" cats "))
        assertEquals("site:example.com dogs and cats", plain.siteOperatorQuery("dogs and cats"))

        // Non-ASCII/IDN hosts fall back to Android's Uri parser instead of being rejected.
        val idn = websiteSearchOption("https://bücher.example/suche?q=alt#x")!!
        assertEquals("bücher.example", idn.host)
        assertEquals("https://bücher.example/suche?q=neu#x", idn.searchUrl("neu"))
    }
}
