/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.content.Context
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import pt.dweep.sideraven.sync.PreferencesDesktopViewStore
import pt.dweep.sideraven.sync.PreferencesSyncBaseRepository
import pt.dweep.sideraven.sync.PreferencesZenSyncSettingsStore

/**
 * Sideraven's part of app startup. Its stores read their files from disk once; doing
 * that on a background thread as the process starts, alongside Gecko's own start-up, means the
 * Sidebar's first frame finds them loaded instead of reading on the main thread. A store asked
 * for while its preload is still running waits for it (each `get` is synchronised), never reading twice.
 */
object SideravenStartup {
    /** Starts loading every store on [dispatcher]; called once from the main process's start. */
    fun preload(
        context: Context,
        dispatcher: CoroutineDispatcher = Dispatchers.IO,
    ): Job {
        val app = context.applicationContext
        return CoroutineScope(dispatcher).launch {
            // The sleeping marks load first, so the Sidebar's first frame still finds them in
            // place, but the read stays off the caller's thread (ticket 46's marks, 38's diet).
            SidebarGate.sleepingTabs.value = SleepingTabsStore.load(app)
            // The Essential links restore before session restore relinks them; a tab left on a
            // subpage is reattached by id, not by its (now different) URL.
            Essentials.processLinks.value = EssentialLinksStore.get(app)
            pt.dweep.sideraven.sync.ZenBlobs.useFiles(app)
            stores(app)
            // Automatic backup catches up on the next start if a background export was missed.
            BackupAuto.onAppStart(app)
        }
    }

    /** Every store the Sidebar opens on its first frame, loaded. */
    internal fun stores(context: Context): List<Any> =
        listOf(
            PreferencesSidebarModeStore.get(context),
            PreferencesSplitGroupStore.get(context),
            PreferencesEssentialsRepository.get(context),
            EssentialLinksStore.get(context),
            Spaces.get(context),
            PreferencesZenSyncSettingsStore.get(context),
            PreferencesSyncBaseRepository.get(context),
            PreferencesDesktopViewStore.get(context),
            IconStore.get(context),
        )
}
