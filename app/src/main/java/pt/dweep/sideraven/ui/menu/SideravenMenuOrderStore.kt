/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui.menu

import android.content.Context
import android.content.SharedPreferences
import java.util.WeakHashMap

/**
 * Device-local order of the 3-dot menu's items, keyed by their stable identities
 * ([menuItemIdentity]). It only orders items the current menu state provides; sections hidden by
 * Fenix's own menu customization stay hidden and new items append in their default place.
 */
class SideravenMenuOrderStore(
    private val prefs: SharedPreferences,
) {
    fun load(): List<String> =
        prefs.getString(KEY, null)
            ?.split(SEPARATOR)
            ?.filter { it.isNotEmpty() }
            .orEmpty()

    /** The Fenix menu section order when the custom order was saved, for re-anchoring. */
    fun loadSections(): List<String> =
        prefs.getString(KEY_SECTIONS, null)
            ?.split(SEPARATOR)
            ?.filter { it.isNotEmpty() }
            .orEmpty()

    fun save(
        order: List<String>,
        sections: List<String> = emptyList(),
    ) {
        prefs
            .edit()
            .putString(KEY, order.joinToString(SEPARATOR))
            .putString(KEY_SECTIONS, sections.joinToString(SEPARATOR))
            .apply()
    }

    fun reset() {
        prefs.edit().remove(KEY).remove(KEY_SECTIONS).apply()
    }

    companion object {
        private const val PREFS = "sideraven_menu_order"
        private const val KEY = "item_order"
        private const val KEY_SECTIONS = "section_order"
        private const val SEPARATOR = "\u001E"
        private val instances = WeakHashMap<Context, SideravenMenuOrderStore>()

        /** One store per application context. */
        fun get(context: Context): SideravenMenuOrderStore {
            val app = context.applicationContext
            synchronized(instances) {
                return instances.getOrPut(app) {
                    SideravenMenuOrderStore(app.getSharedPreferences(PREFS, Context.MODE_PRIVATE))
                }
            }
        }
    }
}
