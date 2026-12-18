/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.settings

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.preference.Preference
import androidx.preference.PreferenceGroup
import androidx.preference.SwitchPreferenceCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.mozilla.fenix.R
import pt.dweep.sideraven.BACKUP_KEEP_DEFAULT
import pt.dweep.sideraven.BACKUP_KEEP_OPTIONS
import pt.dweep.sideraven.BackupAuto
import pt.dweep.sideraven.BackupAutoConfigStore
import pt.dweep.sideraven.BackupAutoFailure
import pt.dweep.sideraven.BackupAutoStatus
import pt.dweep.sideraven.BackupNudge
import pt.dweep.sideraven.Essentials
import pt.dweep.sideraven.PreferencesEssentialsRepository
import pt.dweep.sideraven.PreferencesSidebarModeStore
import pt.dweep.sideraven.SideravenBackup
import pt.dweep.sideraven.Spaces
import pt.dweep.sideraven.backupAutoStatus
import pt.dweep.sideraven.backupNudge
import pt.dweep.sideraven.sync.ZenBlobs
import java.time.LocalDate

/** The Backup screen of Sideraven Settings: export to a file, import from one ([SideravenBackup]). */
internal object BackupPreferences {
    const val EXPORT_KEY = "sideraven_backup_export"
    const val IMPORT_KEY = "sideraven_backup_import"
    const val AUTO_GROUP = "sideraven_group_backup_auto"
    const val AUTO_ENABLED_KEY = "sideraven_backup_auto_enabled"
    const val AUTO_FOLDER_KEY = "sideraven_backup_auto_folder"
    const val AUTO_KEEP_KEY = "sideraven_backup_auto_keep"
    const val AUTO_STATUS_KEY = "sideraven_backup_auto_status"
    const val AUTO_NUDGE_KEY = "sideraven_backup_auto_nudge"

    /** The name the file picker suggests for an export. */
    fun fileName(today: LocalDate = LocalDate.now()): String = "sideraven-backup-$today.json"

    fun install(
        context: Context,
        screen: PreferenceGroup,
        onExport: () -> Unit,
        onImport: () -> Unit,
        onChooseFolder: () -> Unit = {},
        store: BackupAutoConfigStore = BackupAuto.configStore(context),
        onAutoChanged: () -> Unit = {},
    ) {
        val group = SidebarPreferences.group(context, screen, "sideraven_group_backup", R.string.sideraven_group_backup, R.string.sideraven_group_backup_about)
        fun action(
            key: String,
            title: Int,
            summary: Int,
            onClick: () -> Unit,
        ) {
            val preference =
                group.findPreference(key)
                    ?: Preference(context).apply {
                        this.key = key
                        isIconSpaceReserved = false
                        group.addPreference(this)
                    }
            preference.title = context.getString(title)
            preference.summary = context.getString(summary)
            preference.setOnPreferenceClickListener {
                onClick()
                true
            }
        }
        action(EXPORT_KEY, R.string.sideraven_backup_export, R.string.sideraven_backup_export_summary, onExport)
        action(IMPORT_KEY, R.string.sideraven_backup_import, R.string.sideraven_backup_import_summary, onImport)

        val config = store.load()
        val auto =
            SidebarPreferences.group(
                context,
                screen,
                AUTO_GROUP,
                R.string.sideraven_group_backup_auto,
                R.string.sideraven_group_backup_auto_about,
            )
        fun refresh() {
            Handler(Looper.getMainLooper()).post { onAutoChanged() }
        }
        val autoSwitch =
            auto.findPreference<SwitchPreferenceCompat>(AUTO_ENABLED_KEY)
                ?: SwitchPreferenceCompat(context).apply {
                    key = AUTO_ENABLED_KEY
                    isPersistent = false
                    isIconSpaceReserved = false
                    auto.addPreference(this)
                }
        autoSwitch.title = context.getString(R.string.sideraven_backup_auto_enabled)
        autoSwitch.summaryOn = context.getString(R.string.sideraven_backup_auto_enabled_summary)
        autoSwitch.summaryOff = context.getString(R.string.sideraven_backup_auto_enabled_summary_off)
        autoSwitch.isChecked = config.enabled
        autoSwitch.setOnPreferenceChangeListener { _, value ->
            val enabled = value as Boolean
            store.update { it.copy(enabled = enabled) }
            refresh()
            if (enabled) BackupAuto.runDueAsync(context) { refresh() }
            true
        }
        val folder =
            auto.findPreference<Preference>(AUTO_FOLDER_KEY)
                ?: Preference(context).apply {
                    key = AUTO_FOLDER_KEY
                    isIconSpaceReserved = false
                    auto.addPreference(this)
                }
        folder.title = context.getString(R.string.sideraven_backup_auto_folder)
        folder.summary =
            config.folderName?.takeIf { it.isNotBlank() }
                ?: context.getString(R.string.sideraven_backup_auto_folder_none)
        folder.setOnPreferenceClickListener {
            onChooseFolder()
            true
        }
        val keepOptions =
            listOf(
                Option(3, R.string.sideraven_backup_auto_keep_3),
                Option(5, R.string.sideraven_backup_auto_keep_5),
                Option(10, R.string.sideraven_backup_auto_keep_10),
            )
        val keepCount = config.keepCount.takeIf { it in BACKUP_KEEP_OPTIONS } ?: BACKUP_KEEP_DEFAULT
        val keep =
            auto.findPreference<ChoiceRowPreference<Int>>(AUTO_KEEP_KEY)
                ?: ChoiceRowPreference(context, keepOptions, keepCount) { value ->
                    store.update { it.copy(keepCount = value) }
                }.apply {
                    key = AUTO_KEEP_KEY
                    isIconSpaceReserved = false
                    auto.addPreference(this)
                }
        keep.title = context.getString(R.string.sideraven_backup_auto_keep)
        keep.show(keepCount)
        val status =
            auto.findPreference<Preference>(AUTO_STATUS_KEY)
                ?: Preference(context).apply {
                    key = AUTO_STATUS_KEY
                    isSelectable = false
                    isIconSpaceReserved = false
                    auto.addPreference(this)
                }
        status.summary =
            when (val current = backupAutoStatus(config)) {
                BackupAutoStatus.NoBackup -> context.getString(R.string.sideraven_backup_auto_status_none)
                is BackupAutoStatus.Exported -> context.getString(R.string.sideraven_backup_auto_status_last, current.day)
                is BackupAutoStatus.Failed ->
                    when (current.failure) {
                        BackupAutoFailure.PermissionLost -> context.getString(R.string.sideraven_backup_auto_status_permission)
                        BackupAutoFailure.FolderGone -> context.getString(R.string.sideraven_backup_auto_status_folder)
                        BackupAutoFailure.ExportFailed -> context.getString(R.string.sideraven_backup_auto_status_export)
                        BackupAutoFailure.WriteFailed -> context.getString(R.string.sideraven_backup_auto_status_write)
                    }
            }
        val nudge =
            auto.findPreference<Preference>(AUTO_NUDGE_KEY)
                ?: Preference(context).apply {
                    key = AUTO_NUDGE_KEY
                    isSelectable = false
                    isIconSpaceReserved = false
                    auto.addPreference(this)
                }
        val nudgeKind = backupNudge(config, LocalDate.now())
        nudge.isVisible = nudgeKind != null
        nudge.summary =
            when (nudgeKind) {
                null -> null
                BackupNudge.Off -> context.getString(R.string.sideraven_backup_auto_nudge_off)
                BackupNudge.NoFolder -> context.getString(R.string.sideraven_backup_auto_nudge_folder)
                BackupNudge.Stale -> context.getString(R.string.sideraven_backup_auto_nudge_stale)
            }
    }

    /** Backups finish even if the screen is left or turned: they run beyond it. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** Writes the backup to [uri], off the main thread, and says how it went. */
    fun export(
        context: Context,
        uri: Uri,
    ) {
        val app = context.applicationContext
        scope.launch {
            val written =
                withContext(Dispatchers.IO) {
                    runCatching {
                        val text =
                            SideravenBackup.export(
                                Spaces.get(app).data,
                                PreferencesEssentialsRepository.get(app).essentials.value,
                                PreferencesSidebarModeStore.get(app),
                                pt.dweep.sideraven.ui.menu.SideravenMenuOrderStore.get(app),
                            )
                        app.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) }
                    }.isSuccess
                }
            toast(app, if (written) R.string.sideraven_backup_exported else R.string.sideraven_backup_export_failed)
        }
    }

    /** Asks first, then replaces the Spaces, Essentials and settings with the backup in [uri]. */
    fun confirmImport(
        context: Context,
        uri: Uri,
    ) {
        AlertDialog.Builder(context)
            .setTitle(R.string.sideraven_backup_import_title)
            .setMessage(R.string.sideraven_backup_import_message)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.sideraven_backup_import_replace) { _, _ -> import(context, uri) }
            .show()
    }

    private fun import(
        context: Context,
        uri: Uri,
    ) {
        val app = context.applicationContext
        scope.launch {
            // Reading, parsing and putting the favicons back in their store all happen off the main thread.
            val result =
                withContext(Dispatchers.IO) {
                    val text = runCatching { app.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() } }.getOrNull()
                    ZenBlobs.useFiles(app)
                    text?.let {
                        SideravenBackup.import(it, Spaces.get(app), Essentials(PreferencesEssentialsRepository.get(app), Essentials.processLinks), PreferencesSidebarModeStore.get(app), pt.dweep.sideraven.ui.menu.SideravenMenuOrderStore.get(app))
                    } ?: SideravenBackup.Result.NotABackup
                }
            toast(
                app,
                when (result) {
                    SideravenBackup.Result.Restored -> R.string.sideraven_backup_imported
                    SideravenBackup.Result.NotABackup -> R.string.sideraven_backup_not_a_backup
                    SideravenBackup.Result.TooNew -> R.string.sideraven_backup_too_new
                },
            )
        }
    }

    private fun toast(
        context: Context,
        message: Int,
    ) = Toast.makeText(context, message, Toast.LENGTH_LONG).show()
}
