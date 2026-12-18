/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.content.Context
import org.json.JSONObject

/**
 * The Essential Tab links (Essential URL -> tab id) saved on this device, so session restore can
 * reattach an Essential to the tab it had, including one left on a subpage whose URL no longer
 * matches the pinned URL. Zen Sync replaces the Essentials themselves, so the links live here
 * rather than on the synced records.
 */
object EssentialLinksStore {
    private const val PREFS = "sideraven_essential_links"
    private const val KEY = "links"

    @Volatile private var cached: Map<String, String>? = null

    /** The saved links, read once; safe from any thread. */
    fun get(context: Context): Map<String, String> =
        cached ?: synchronized(this) {
            cached ?: read(context).also { cached = it }
        }

    /** Saves [links]; called whenever an Essential is linked, relinked or unlinked. */
    fun save(
        context: Context,
        links: Map<String, String>,
    ) {
        cached = links
        val json = JSONObject()
        links.forEach { (url, tabId) -> json.put(url, tabId) }
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, json.toString())
            .apply()
    }

    private fun read(context: Context): Map<String, String> =
        runCatching {
            val raw = context.applicationContext
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY, null)
            if (raw.isNullOrBlank()) return emptyMap()
            val json = JSONObject(raw)
            buildMap {
                json.keys().forEach { url -> put(url, json.getString(url)) }
            }
        }.getOrDefault(emptyMap())
}
