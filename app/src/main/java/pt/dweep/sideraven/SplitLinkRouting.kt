/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import java.net.URI
import mozilla.components.concept.engine.window.WindowRequest

/** Where a pane's new-window request should go. */
enum class SplitNewWindowRoute {
    /** A same-site popup requested by a displayed pane tab: load it in that same pane. */
    InPane,

    /** An open request from a displayed pane tab for another site (or an internal URL). */
    NewTab,

    /** Not a pane's open request while split is displayed: leave Fenix's handling untouched. */
    NotApplicable,
}

/**
 * Common multi-part public suffixes (including the private suffixes browsers treat as shared
 * hosting domains). The default `last-two-labels` rule applies to every other host.
 *
 * Accepted approximation (ticket 27): this is not the full Public Suffix List (adding the full
 * updated PSL would be a heavy dependency). Unknown multi-part suffixes use last-two-labels, so a
 * same-site popup may conservatively open as a new tab rather than in the pane; the in-pane route
 * is limited to these well-known shared suffixes.
 */
private val MULTI_PART_SUFFIXES =
    setOf(
        // Private suffixes: distinct subdomains are distinct sites.
        "github.io", "gitlab.io", "blogspot.com", "appspot.com", "netlify.app", "vercel.app",
        "pages.dev", "workers.dev", "web.app", "firebaseapp.com", "herokuapp.com",
        "azurewebsites.net", "cloudfront.net", "amazonaws.com",
        // Common country-code second levels.
        "ac.uk", "co.uk", "gov.uk", "ltd.uk", "me.uk", "mod.uk", "net.uk", "nhs.uk",
        "org.uk", "plc.uk", "sch.uk",
        "asn.au", "com.au", "edu.au", "gov.au", "id.au", "net.au", "org.au",
        "ac.jp", "ad.jp", "co.jp", "ed.jp", "go.jp", "gr.jp", "lg.jp", "ne.jp", "or.jp",
        "com.br", "net.br", "org.br", "gov.br", "edu.br", "mil.br", "art.br", "blog.br",
        "eco.br", "ind.br", "inf.br", "med.br", "nom.br", "pro.br", "rec.br", "srv.br",
        "tv.br", "vet.br",
        "com.cn", "net.cn", "org.cn", "gov.cn", "edu.cn",
        "com.mx", "org.mx", "gob.mx", "edu.mx",
        "com.ar", "org.ar", "gov.ar", "edu.ar", "net.ar",
        "com.tr", "net.tr", "org.tr", "gov.tr", "edu.tr",
        "co.in", "net.in", "org.in", "firm.in", "gen.in", "ind.in", "ac.in", "edu.in",
        "gov.in", "mil.in",
        "co.nz", "net.nz", "org.nz", "govt.nz", "ac.nz", "school.nz",
        "co.za", "org.za", "gov.za", "ac.za", "net.za",
        "co.kr", "or.kr", "ac.kr", "go.kr", "re.kr",
        "com.tw", "org.tw", "edu.tw", "gov.tw", "net.tw", "idv.tw",
        "com.hk", "org.hk", "edu.hk", "gov.hk", "net.hk",
        "com.sg", "org.sg", "edu.sg", "gov.sg", "net.sg",
        "com.my", "org.my", "edu.my", "gov.my", "net.my",
        "co.id", "or.id", "ac.id", "go.id", "web.id",
        "co.th", "or.th", "ac.th", "go.th", "in.th",
        "com.vn", "org.vn", "edu.vn", "gov.vn", "net.vn",
        "com.ph", "net.ph", "org.ph", "edu.ph", "gov.ph",
        "com.pk", "net.pk", "org.pk", "gov.pk", "edu.pk",
        "com.eg", "org.eg", "edu.eg", "gov.eg", "net.eg",
        "com.sa", "org.sa", "edu.sa", "gov.sa", "net.sa",
        "com.ng", "org.ng", "edu.ng", "gov.ng", "net.ng",
        "co.ke", "or.ke", "ac.ke", "go.ke",
        "com.ua", "org.ua", "net.ua", "gov.ua", "edu.ua",
        "com.pl", "net.pl", "org.pl", "info.pl", "biz.pl",
        "co.il", "org.il", "ac.il", "gov.il", "net.il", "muni.il",
        "co.at", "or.at", "ac.at", "gv.at",
        "com.ru", "net.ru", "org.ru", "pp.ru",
        "com.pe", "net.pe", "org.pe", "edu.pe", "gob.pe", "mil.pe",
        "com.co", "net.co", "org.co", "edu.co", "gov.co", "mil.co",
        "com.ve", "co.ve", "net.ve", "org.ve", "edu.ve", "gov.ve", "mil.ve",
        "com.ec", "net.ec", "org.ec", "edu.ec", "gov.ec", "gob.ec", "mil.ec",
        "com.uy", "net.uy", "org.uy", "edu.uy", "gub.uy", "mil.uy",
        "com.py", "net.py", "org.py", "edu.py", "gov.py", "mil.py",
        "com.bo", "net.bo", "org.bo", "edu.bo", "gov.bo", "mil.bo",
        "com.do", "net.do", "org.do", "edu.do", "gov.do", "mil.do",
        "com.gt", "net.gt", "org.gt", "edu.gt", "gob.gt", "mil.gt",
        "com.sv", "org.sv", "edu.sv", "gob.sv", "red.sv",
        "com.hn", "org.hn", "edu.hn", "gob.hn", "mil.hn", "net.hn",
        "com.ni", "net.ni", "org.ni", "edu.ni", "gob.ni", "mil.ni",
        "com.pa", "net.pa", "org.pa", "edu.pa", "gob.pa", "ac.pa",
        "com.pr", "net.pr", "org.pr", "edu.pr", "gov.pr",
        "com.cy", "net.cy", "org.cy", "ltd.cy", "biz.cy", "info.cy",
        "com.mt", "net.mt", "org.mt", "edu.mt", "gov.mt",
        "com.gr", "net.gr", "org.gr", "edu.gr", "gov.gr",
        "com.pt", "org.pt", "edu.pt", "gov.pt", "net.pt", "publ.pt",
        "com.es", "nom.es", "org.es", "gob.es", "edu.es",
    )

private val IPV4_HOST = Regex("""^\d{1,3}(\.\d{1,3}){3}$""")

/** A URL's normalized host for http(s) URLs, or null for internal/non-web/malformed URLs. */
fun splitLinkHost(url: String?): String? {
    val trimmed = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
    val scheme = uri.scheme?.lowercase()
    if (scheme != "http" && scheme != "https") return null
    val host = uri.host?.takeIf { it.isNotBlank() } ?: return null
    return host.trim().trimEnd('.').lowercase().takeIf { it.isNotEmpty() }
}

/**
 * The registrable domain (eTLD+1) of [host]: `www.example.com` and `sub.example.com` give
 * `example.com`, `www.bbc.co.uk` gives `bbc.co.uk`, IPs and localhost stay themselves, and a bare
 * public suffix (or blank host) gives null.
 */
fun splitRegistrableDomain(host: String): String? {
    val normalized = host.trim().trimEnd('.').lowercase()
    if (normalized.isEmpty()) return null
    if (normalized.startsWith("[") || normalized.contains(':')) return normalized
    if (IPV4_HOST.matches(normalized)) return normalized
    if (normalized == "localhost" || normalized.endsWith(".localhost")) return "localhost"
    val labels = normalized.split('.').filter { it.isNotEmpty() }
    if (labels.isEmpty()) return null
    if (labels.size == 1) return labels.single()
    val multiPart = labels.takeLast(2).joinToString(".")
    val suffixLabels = if (multiPart in MULTI_PART_SUFFIXES) 2 else 1
    if (labels.size <= suffixLabels) return null
    return labels.takeLast(suffixLabels + 1).joinToString(".")
}

/** The registrable domain of [url], or null for internal/non-web URLs. */
fun splitRegistrableDomainForUrl(url: String?): String? =
    splitLinkHost(url)?.let(::splitRegistrableDomain)

/** Whether two URLs share a registrable domain (both must be web URLs with one). */
fun splitSameRegistrableDomain(
    sourceUrl: String?,
    targetUrl: String?,
): Boolean {
    val source = splitRegistrableDomainForUrl(sourceUrl) ?: return false
    val target = splitRegistrableDomainForUrl(targetUrl) ?: return false
    return source == target
}

/**
 * Decides whether a window request should be handled by the split pane itself, by Fenix's normal
 * new-tab path, or left untouched. Only an OPEN request from a pane tab while the split is
 * displayed can route into the same pane, and only for a same registrable-domain destination.
 */
fun splitNewWindowRoute(
    requestTabId: String,
    requestType: WindowRequest.Type,
    requestUrl: String,
    sourceUrl: String?,
    paneIds: List<String>,
    splitDisplayed: Boolean,
): SplitNewWindowRoute {
    if (requestType != WindowRequest.Type.OPEN) return SplitNewWindowRoute.NotApplicable
    if (!splitDisplayed || requestTabId !in paneIds) return SplitNewWindowRoute.NotApplicable
    if (requestUrl.isBlank()) return SplitNewWindowRoute.NewTab
    return if (splitSameRegistrableDomain(sourceUrl, requestUrl)) {
        SplitNewWindowRoute.InPane
    } else {
        SplitNewWindowRoute.NewTab
    }
}
