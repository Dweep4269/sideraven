/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.settings

import android.content.Context
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceManager
import androidx.preference.SwitchPreferenceCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import pt.dweep.sideraven.BackupAutoConfig
import pt.dweep.sideraven.BackupAutoConfigStore
import pt.dweep.sideraven.BackupAutoFailure
import pt.dweep.sideraven.InMemorySettingsBackend
import pt.dweep.sideraven.SidebarTier
import java.time.LocalDate

/** Sideraven Settings has a Backup screen with export and import. */
@RunWith(AndroidJUnit4::class)
class BackupScreenTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun `THEN the menu offers Backup, even without a Sidebar`() {
        val screen = PreferenceManager(context).createPreferenceScreen(context)
        SideravenSettings.installMenu(context, screen, SidebarTier.None) {}

        assertTrue(screen.findPreference<Preference>(SideravenSettings.CATEGORY_PREFIX + "Backup")!!.isVisible)
    }

    @Test
    fun `WHEN Export and Import are tapped THEN they open the file pickers, and the export suggests a dated name`() {
        val screen = PreferenceManager(context).createPreferenceScreen(context)
        val tapped = mutableListOf<String>()
        BackupPreferences.install(context, screen, onExport = { tapped += "export" }, onImport = { tapped += "import" })

        screen.findPreference<Preference>(BackupPreferences.EXPORT_KEY)!!.performClick()
        screen.findPreference<Preference>(BackupPreferences.IMPORT_KEY)!!.performClick()

        assertEquals(listOf("export", "import"), tapped)
        assertEquals("sideraven-backup-2026-10-10.json", BackupPreferences.fileName(LocalDate.of(2026, 10, 10)))
    }

    @Test
    fun `WHEN the Automatic backup group is shown THEN it has the switch, folder picker, keep choice, status and nudge`() {
        val screen = PreferenceManager(context).createPreferenceScreen(context)
        val store = BackupAutoConfigStore(InMemorySettingsBackend())
        var folderPicks = 0
        BackupPreferences.install(
            context,
            screen,
            onExport = {},
            onImport = {},
            onChooseFolder = { folderPicks++ },
            store = store,
        )

        val group = screen.findPreference<PreferenceCategory>(BackupPreferences.AUTO_GROUP)!!
        assertEquals("Automatic backup", group.title.toString())
        val enabled = screen.findPreference<SwitchPreferenceCompat>(BackupPreferences.AUTO_ENABLED_KEY)!!
        assertFalse(enabled.isChecked)
        enabled.callChangeListener(true)
        assertTrue(store.load().enabled)

        val folder = screen.findPreference<Preference>(BackupPreferences.AUTO_FOLDER_KEY)!!
        assertEquals("Not chosen", folder.summary.toString())
        folder.performClick()
        assertEquals(1, folderPicks)

        val keep = screen.findPreference<ChoiceRowPreference<Int>>(BackupPreferences.AUTO_KEEP_KEY)!!
        assertEquals(5, keep.selected)
        keep.choose(10)
        assertEquals(10, store.load().keepCount)
        assertEquals("10 backups", keep.summary.toString())

        assertEquals("No backup yet", screen.findPreference<Preference>(BackupPreferences.AUTO_STATUS_KEY)!!.summary.toString())
        val nudge = screen.findPreference<Preference>(BackupPreferences.AUTO_NUDGE_KEY)!!
        assertTrue(nudge.isVisible)
        assertEquals("Automatic backup is off — export a backup or turn it on.", nudge.summary.toString())
        val search = SettingsSearch.entries(context, SidebarTier.None, pt.dweep.sideraven.InMemorySidebarModeStore())
        assertTrue(search.any { it.key == BackupPreferences.AUTO_ENABLED_KEY })
        assertTrue(search.any { it.key == BackupPreferences.AUTO_FOLDER_KEY })
        assertTrue(search.any { it.key == BackupPreferences.AUTO_KEEP_KEY })
    }

    @Test
    fun `THEN the status line shows the chosen folder, last export or failure, and stale nudge`() {
        val screen = PreferenceManager(context).createPreferenceScreen(context)
        val store = BackupAutoConfigStore(InMemorySettingsBackend())
        val recent = LocalDate.now().minusDays(2)
        store.config =
            BackupAutoConfig(
                enabled = true,
                folderUri = "content://tree/backups",
                folderName = "My Backups",
                keepCount = 5,
                lastExportDay = recent.toString(),
                lastHash = "h",
                lastAttemptDay = recent.toString(),
            )
        BackupPreferences.install(context, screen, onExport = {}, onImport = {}, store = store)

        assertEquals("My Backups", screen.findPreference<Preference>(BackupPreferences.AUTO_FOLDER_KEY)!!.summary.toString())
        assertEquals("Last backup: $recent", screen.findPreference<Preference>(BackupPreferences.AUTO_STATUS_KEY)!!.summary.toString())
        assertFalse(screen.findPreference<Preference>(BackupPreferences.AUTO_NUDGE_KEY)!!.isVisible)

        store.config =
            store.load().copy(
                lastExportDay = LocalDate.now().minusDays(45).toString(),
                lastFailure = BackupAutoFailure.PermissionLost,
            )
        BackupPreferences.install(context, screen, onExport = {}, onImport = {}, store = store)

        assertEquals(
            "Last backup failed: permission lost for the folder",
            screen.findPreference<Preference>(BackupPreferences.AUTO_STATUS_KEY)!!.summary.toString(),
        )
        val nudge = screen.findPreference<Preference>(BackupPreferences.AUTO_NUDGE_KEY)!!
        assertTrue(nudge.isVisible)
        assertEquals("No recent automatic backup — check the folder or export a backup.", nudge.summary.toString())
    }
}
