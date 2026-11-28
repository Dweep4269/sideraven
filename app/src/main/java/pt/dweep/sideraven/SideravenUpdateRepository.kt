/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.os.Build
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** One release the public repo offers: its version, its notes and where to get it (ticket 37). */
data class SideravenUpdate(
    val version: String,
    val notes: String,
    val apkUrl: String?,
    val releaseUrl: String,
)

/** What the last update check found. */
sealed interface UpdateCheck {
    data object Checking : UpdateCheck

    data object UpToDate : UpdateCheck

    data class Available(val update: SideravenUpdate) : UpdateCheck

    data object Failed : UpdateCheck
}

/**
 * The update check (ticket 37), Essentials-style: one result carries the new version, the release's
 * notes (the GitHub release body, which is the changelog) and its APK. The check reads
 * `releases/latest` on the public repo once per session, caches the result in memory, and turns
 * every failure — offline, rate limited, malformed — into [UpdateCheck.Failed], never a crash.
 */
object SideravenUpdateRepository {
    /** The public repo is the one that ships; the private one never does. */
    const val LATEST_RELEASE_URL = "https://api.github.com/repos/Dweep4269/sideraven/releases/latest"

    private const val TIMEOUT_MS = 10_000
    private val userAgent = "Sideraven/${SideravenWhatsNew.CURRENT_VERSION}"
    private val mutex = Mutex()
    private val state = MutableStateFlow<UpdateCheck?>(null)

    /** The session's check, observed by the sheet; null until the first check finishes. */
    val result: StateFlow<UpdateCheck?> = state.asStateFlow()

    /** The session's last result, without starting a check. */
    fun cached(): UpdateCheck? = state.value

    /**
     * Checks once per session unless [force]. Safe from any coroutine: the network runs off the
     * main thread, concurrent callers share one check, and a failure becomes [UpdateCheck.Failed].
     * [fetch] is a test seam; production always reads [LATEST_RELEASE_URL].
     */
    suspend fun check(
        currentVersion: String = SideravenWhatsNew.CURRENT_VERSION,
        force: Boolean = false,
        fetch: suspend (String) -> String = { fetchRelease(it) },
    ): UpdateCheck =
        mutex.withLock {
            val cached = state.value
            if (!force && cached != null && cached != UpdateCheck.Checking) return@withLock cached
            state.value = UpdateCheck.Checking
            val result =
                try {
                    withContext(Dispatchers.IO) {
                        parseLatestRelease(
                            json = fetch(LATEST_RELEASE_URL),
                            currentVersion = currentVersion,
                            supportedAbis = Build.SUPPORTED_ABIS.toList(),
                        )
                    }
                } catch (e: CancellationException) {
                    // A dying activity must not leave a failed check behind.
                    state.value = null
                    throw e
                } catch (e: Exception) {
                    UpdateCheck.Failed
                }
            state.value = result
            result
        }

    /** Clears the session cache; tests only. */
    internal fun reset() {
        state.value = null
    }

    private suspend fun fetchRelease(url: String): String {
        val connection =
            (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", userAgent)
            }
        try {
            val code = connection.responseCode
            if (code !in 200..299) error("GitHub answered $code")
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}

/**
 * Reads `releases/latest`: a newer tag is [UpdateCheck.Available] with its notes and the APK for
 * the device's ABI; the same or an older tag is [UpdateCheck.UpToDate]; anything malformed is
 * [UpdateCheck.Failed]. Pure, so tests use canned JSON and never the network.
 */
internal fun parseLatestRelease(
    json: String,
    currentVersion: String,
    supportedAbis: List<String> = emptyList(),
): UpdateCheck {
    val release = runCatching { JSONObject(json) }.getOrNull() ?: return UpdateCheck.Failed
    val tag = release.optString("tag_name").trim()
    if (tag.isEmpty()) return UpdateCheck.Failed
    val version = normalizeVersion(tag)
    if (version.isEmpty()) return UpdateCheck.Failed
    if (compareVersions(version, currentVersion) <= 0) return UpdateCheck.UpToDate
    val assets =
        buildList {
            release.optJSONArray("assets")?.let { array ->
                for (index in 0 until array.length()) {
                    val asset = array.optJSONObject(index) ?: continue
                    val name = asset.optString("name")
                    val url = asset.optString("browser_download_url")
                    if (name.isNotEmpty() && url.isNotEmpty()) add(name to url)
                }
            }
        }
    return UpdateCheck.Available(
        SideravenUpdate(
            version = version,
            notes = release.optString("body"),
            apkUrl = selectApkUrl(assets, supportedAbis),
            releaseUrl = release.optString("html_url"),
        ),
    )
}

/** The tag without its leading `v`, e.g. `v1.3.0` -> `1.3.0`. */
internal fun normalizeVersion(tag: String): String =
    tag.trim().removePrefix("v").removePrefix("V").substringBefore('+').trim()

/**
 * A semantic compare, pre-release aware: `1.10.0` beats `1.9.9`, `1.3.0` beats `1.3.0-beta.1`,
 * and a missing component counts as zero (`1.3` equals `1.3.0`).
 */
internal fun compareVersions(a: String, b: String): Int {
    fun split(version: String): Pair<List<String>, List<String>> {
        val core = normalizeVersion(version)
        val main = core.substringBefore('-').split('.').filter { it.isNotEmpty() }
        val preRelease = core.substringAfter('-', "").split('.').filter { it.isNotEmpty() }
        return main to preRelease
    }
    val (mainA, preA) = split(a)
    val (mainB, preB) = split(b)
    for (index in 0 until maxOf(mainA.size, mainB.size)) {
        val x = mainA.getOrNull(index)?.toIntOrNull() ?: 0
        val y = mainB.getOrNull(index)?.toIntOrNull() ?: 0
        if (x != y) return x.compareTo(y)
    }
    // A release outranks its pre-releases.
    if (preA.isEmpty() && preB.isEmpty()) return 0
    if (preA.isEmpty()) return 1
    if (preB.isEmpty()) return -1
    for (index in 0 until maxOf(preA.size, preB.size)) {
        val x = preA.getOrNull(index) ?: return -1
        val y = preB.getOrNull(index) ?: return 1
        val xNumber = x.toIntOrNull()
        val yNumber = y.toIntOrNull()
        val order =
            when {
                xNumber != null && yNumber != null -> xNumber.compareTo(yNumber)
                // Numeric identifiers have lower precedence than alphanumeric ones (semver).
                xNumber != null -> -1
                yNumber != null -> 1
                else -> x.compareTo(y)
            }
        if (order != 0) return order
    }
    return 0
}

/** The APK for the first supported ABI, else the first APK the release carries. */
internal fun selectApkUrl(
    assets: List<Pair<String, String>>,
    supportedAbis: List<String>,
): String? {
    val apks = assets.filter { (name, _) -> name.endsWith(".apk", ignoreCase = true) }
    return supportedAbis.firstNotNullOfOrNull { abi ->
        apks.firstOrNull { (name, _) -> name.contains(abi, ignoreCase = true) }?.second
    } ?: apks.firstOrNull()?.second
}
