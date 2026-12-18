/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.net.Uri
import java.net.URI
import java.net.URLEncoder

/**
 * The Search Pop-up's website search option (ticket 21, Q4a): the current tab's site when it is
 * http/https. A `?q=` or `?s=` parameter already on the page gives the site's own search URL; a site
 * with neither falls back to a `site:` query on the chosen search engine.
 */
data class WebsiteSearchOption(
    /** The site's host for display and the `site:` operator, without `www.`. */
    val host: String,
    /** The site's authority as the URL spells it (host, with the port when present). */
    val authority: String,
    val scheme: String,
    /** The path of the page the option was built from. */
    val path: String,
    /** `q` or `s` when the current URL shows the site's search parameter; otherwise null. */
    val queryParam: String?,
    /** The current URL's raw query, so other parameters survive a site search. */
    val rawQuery: String? = null,
    val rawFragment: String? = null,
) {
    /** Whether this site falls back to a `site:` engine query. */
    val usesSiteFallback: Boolean get() = queryParam == null

    /** The site's own search URL for [query], or null when the site falls back to `site:`. */
    fun searchUrl(query: String): String? {
        val param = queryParam ?: return null
        val encoded = URLEncoder.encode(query, Charsets.UTF_8.name()).replace("+", "%20")
        val parts = rawQuery?.split('&')?.filter { it.isNotEmpty() }.orEmpty()
        var replaced = false
        val updated =
            parts.mapNotNull { part ->
                if (part.substringBefore('=').lowercase() == param) {
                    if (replaced) {
                        null
                    } else {
                        replaced = true
                        "$param=$encoded"
                    }
                } else {
                    part
                }
            }.let { if (replaced) it else it + "$param=$encoded" }
        val queryString = if (updated.isEmpty()) "" else "?${updated.joinToString("&")}"
        val fragment = rawFragment?.let { "#$it" }.orEmpty()
        return "$scheme://$authority$path$queryString$fragment"
    }

    /** The engine query that searches [query] within this site. */
    fun siteOperatorQuery(query: String): String = "site:$host ${query.trim()}"
}

/**
 * Builds the website search option from the current tab's URL. Only http/https pages qualify;
 * a `q` or `s` query parameter on the URL is used for the site's own search, otherwise the
 * `site:` fallback is used.
 */
fun websiteSearchOption(url: String?): WebsiteSearchOption? {
    if (url.isNullOrBlank()) return null
    val uri = runCatching { URI(url) }.getOrNull()
    val fallback = if (runCatching { uri?.host }.getOrNull().isNullOrBlank()) runCatching { Uri.parse(url) }.getOrNull() else null
    val scheme = (uri?.scheme ?: fallback?.scheme)?.lowercase()
    if (scheme != "http" && scheme != "https") return null
    val javaHost = uri?.host?.takeIf { it.isNotBlank() }
    val androidHost = fallback?.host?.takeIf { it.isNotBlank() }
    val rawHost = (javaHost ?: androidHost)?.lowercase() ?: return null
    val host = rawHost.removePrefix("www.")
    val port = if (javaHost != null) uri.port else fallback?.port ?: -1
    val authority = if (port != -1) "$rawHost:$port" else rawHost
    val rawQuery = uri?.rawQuery ?: fallback?.encodedQuery
    val rawFragment = uri?.rawFragment ?: fallback?.encodedFragment
    val params = rawQuery?.split('&').orEmpty()
    val queryParam =
        listOf("q", "s").firstOrNull { key ->
            params.any { part -> part.substringBefore('=').lowercase() == key }
        }
    val path =
        uri?.rawPath?.takeIf { it.isNotEmpty() }
            ?: fallback?.encodedPath?.takeIf { it.isNotEmpty() }
            ?: "/"
    return WebsiteSearchOption(
        host = host,
        authority = authority,
        scheme = scheme,
        path = path,
        queryParam = queryParam,
        rawQuery = rawQuery,
        rawFragment = rawFragment,
    )
}
