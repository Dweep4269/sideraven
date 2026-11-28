/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.content.Context

/**
 * The tabs put to sleep by Unload or Auto-Sleep (ticket 46), persisted so a cold start opens with
 * their marks already in place instead of showing every tab awake and unloading them again. Tab
 * ids survive restarts (the session restore keeps them), so the set still names the same tabs.
 */
object SleepingTabsStore {
    private const val PREFS = "sideraven_sleeping_tabs"
    private const val KEY = "tabs"

    /** The sleeping tab ids saved on this device; empty when none were saved. */
    fun load(context: Context): Set<String> =
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getStringSet(KEY, emptySet())
            ?.toSet()
            .orEmpty()

    /** Saves [ids] as the sleeping tabs; called whenever a tab sleeps or wakes. */
    fun save(
        context: Context,
        ids: Set<String>,
    ) {
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY, ids)
            .apply()
    }
}
