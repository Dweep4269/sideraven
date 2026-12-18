/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import java.security.MessageDigest
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject
import pt.dweep.sideraven.ui.menu.SideravenMenuOrderStore

/** How many automatic backups are kept by default; the setting offers 3, 5 and 10. */
const val BACKUP_KEEP_DEFAULT = 5

/** The choices for "Backups kept". */
val BACKUP_KEEP_OPTIONS = listOf(3, 5, 10)

/** Days without a successful backup before the Backup screen nudges (ticket 07). */
const val BACKUP_NUDGE_DAYS = 30L

/** Why the last automatic backup failed; shown in the Backup screen's status line. */
enum class BackupAutoFailure { PermissionLost, FolderGone, ExportFailed, WriteFailed }

/** One child of the backup folder, for deciding purely what automatic-file pruning may delete. */
data class BackupFileEntry(
    val name: String,
    val isFile: Boolean,
    val canWrite: Boolean = true,
)

/** The Backup screen's nudge when automatic backup is off, has no folder, or is stale. */
enum class BackupNudge { Off, NoFolder, Stale }

/** The Backup screen's status line. */
sealed interface BackupAutoStatus {
    data object NoBackup : BackupAutoStatus

    data class Exported(val day: String) : BackupAutoStatus

    data class Failed(val failure: BackupAutoFailure) : BackupAutoStatus
}

/**
 * Device-local automatic backup configuration (ticket 07). It is kept outside [SidebarModeStore]
 * and outside the backup payload, so a restored backup never carries another device's folder URI.
 */
data class BackupAutoConfig(
    val enabled: Boolean = false,
    val folderUri: String? = null,
    val folderName: String? = null,
    val keepCount: Int = BACKUP_KEEP_DEFAULT,
    /** Last day an automatic backup succeeded (failures retry; only success consumes the day). */
    val lastAttemptDay: String? = null,
    /** Last day a backup succeeded, ISO yyyy-MM-dd. */
    val lastExportDay: String? = null,
    /** SHA-256 of the last backup JSON successfully written. */
    val lastHash: String? = null,
    val lastFailure: BackupAutoFailure? = null,
    val lastFailureAt: Long = 0L,
)

/** The automatic backup file name for [day]; the same name overwrites the same day's backup. */
fun autoBackupFileName(day: LocalDate): String = "sideraven-backup-$day.json"

private val AUTO_BACKUP_NAME = Regex("""^sideraven-backup-(\d{4}-\d{2}-\d{2})\.json$""")

/** The date encoded in an automatic backup file name, or null for any other file. */
fun autoBackupFileDate(name: String): LocalDate? =
    AUTO_BACKUP_NAME.matchEntire(name)?.groupValues?.getOrNull(1)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

/** Whether [name] is one of Sideraven's dated automatic backup files (and nothing else). */
fun isAutoBackupFile(name: String): Boolean = autoBackupFileDate(name) != null

/**
 * The matching automatic backup *files* to delete so only the newest [keep] writable files remain.
 * Directories, non-writable entries and non-matching files are never selected or counted; newer
 * files win by the date in their name.
 */
fun pruneAutoBackupFiles(
    entries: List<BackupFileEntry>,
    keep: Int,
): List<BackupFileEntry> {
    val dated =
        entries.filter { it.isFile && it.canWrite }.mapNotNull { entry ->
            autoBackupFileDate(entry.name)?.let { date -> entry to date }
        }
    if (dated.size <= keep.coerceAtLeast(0)) return emptyList()
    return dated.sortedWith(compareByDescending<Pair<BackupFileEntry, LocalDate>> { it.second }.thenByDescending { it.first.name })
        .drop(keep.coerceAtLeast(0))
        .map { it.first }
}

/** Convenience for file names known to be regular files; [pruneAutoBackupFiles] is the safer seam. */
fun pruneAutoBackupNames(
    names: List<String>,
    keep: Int,
): List<String> = pruneAutoBackupFiles(names.map { BackupFileEntry(it, isFile = true) }, keep).map { it.name }

/** SHA-256 content hash used to notice when Sideraven data changed since the last export. */
fun backupContentHash(text: String): String =
    MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

/**
 * Whether an automatic backup is due on [today]: enabled, a folder chosen, no successful export
 * today yet (only success consumes the day; failures retry), and data changed since the last backup.
 */
fun backupDue(
    config: BackupAutoConfig,
    today: LocalDate,
    currentHash: String,
): Boolean =
    config.enabled &&
        !config.folderUri.isNullOrBlank() &&
        config.lastExportDay != today.toString() &&
        config.lastHash != currentHash

/** The Backup screen's nudge: off, no folder, or no successful backup in the last 30 days. */
fun backupNudge(
    config: BackupAutoConfig,
    today: LocalDate,
): BackupNudge? {
    if (!config.enabled) return BackupNudge.Off
    if (config.folderUri.isNullOrBlank()) return BackupNudge.NoFolder
    val last = config.lastExportDay?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    return if (last == null || ChronoUnit.DAYS.between(last, today) >= BACKUP_NUDGE_DAYS) BackupNudge.Stale else null
}

/** The Backup screen's status line: last failure first, else last successful date, else none. */
fun backupAutoStatus(config: BackupAutoConfig): BackupAutoStatus =
    when {
        config.lastFailure != null -> BackupAutoStatus.Failed(config.lastFailure)
        config.lastExportDay != null -> BackupAutoStatus.Exported(config.lastExportDay)
        else -> BackupAutoStatus.NoBackup
    }

/** Stores [BackupAutoConfig] in a [SettingsBackend] separate from the Sidebar settings. */
class BackupAutoConfigStore(
    private val backend: SettingsBackend,
) {
    var config: BackupAutoConfig
        get() = load()
        set(value) = save(value)

    fun load(): BackupAutoConfig =
        synchronized(LOCK) {
            decode(backend.getString(KEY_CONFIG))
        }

    fun save(config: BackupAutoConfig) =
        synchronized(LOCK) {
            backend.putString(KEY_CONFIG, encode(config))
        }

    fun update(transform: (BackupAutoConfig) -> BackupAutoConfig): BackupAutoConfig =
        synchronized(LOCK) {
            val next = transform(decode(backend.getString(KEY_CONFIG)))
            backend.putString(KEY_CONFIG, encode(next))
            next
        }

    private fun encode(config: BackupAutoConfig): String =
        JSONObject()
            .put("enabled", config.enabled)
            .put("folderUri", config.folderUri ?: JSONObject.NULL)
            .put("folderName", config.folderName ?: JSONObject.NULL)
            .put("keepCount", config.keepCount)
            .put("lastAttemptDay", config.lastAttemptDay ?: JSONObject.NULL)
            .put("lastExportDay", config.lastExportDay ?: JSONObject.NULL)
            .put("lastHash", config.lastHash ?: JSONObject.NULL)
            .put("lastFailure", config.lastFailure?.name ?: JSONObject.NULL)
            .put("lastFailureAt", config.lastFailureAt)
            .toString()

    private fun decode(text: String?): BackupAutoConfig {
        if (text.isNullOrBlank()) return BackupAutoConfig()
        val json = runCatching { JSONObject(text) }.getOrNull() ?: return BackupAutoConfig()
        fun string(key: String): String? = if (json.isNull(key)) null else json.optString(key).takeIf { it.isNotEmpty() }
        return BackupAutoConfig(
            enabled = json.optBoolean("enabled", false),
            folderUri = string("folderUri"),
            folderName = string("folderName"),
            keepCount = json.optInt("keepCount", BACKUP_KEEP_DEFAULT).let { if (it in BACKUP_KEEP_OPTIONS) it else BACKUP_KEEP_DEFAULT },
            lastAttemptDay = string("lastAttemptDay"),
            lastExportDay = string("lastExportDay"),
            lastHash = string("lastHash"),
            lastFailure = string("lastFailure")?.let { name -> BackupAutoFailure.entries.firstOrNull { it.name == name } },
            lastFailureAt = json.optLong("lastFailureAt", 0L),
        )
    }

    private companion object {
        const val KEY_CONFIG = "config"
        val LOCK = Any()
    }
}

/**
 * Automatic folder backup (ticket 07): writes the manual backup JSON to a user-chosen SAF folder
 * at most once a day when data changed, keeps the newest N dated files, and records failures for
 * the settings screen. Never runs on the main thread.
 */
object BackupAuto {
    private const val PREFS = "sideraven_backup_auto"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var observing = false

    fun configStore(context: Context): BackupAutoConfigStore {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return BackupAutoConfigStore(PreferencesSettingsBackend(prefs))
    }

    fun config(context: Context): BackupAutoConfig = configStore(context).config

    fun updateConfig(
        context: Context,
        transform: (BackupAutoConfig) -> BackupAutoConfig,
    ): BackupAutoConfig = configStore(context).update(transform)

    /** Settings: the user chose [uri] in Android's folder picker (SAF). */
    fun chooseFolder(
        context: Context,
        uri: Uri,
        onFinished: (() -> Unit)? = null,
    ) {
        val app = context.applicationContext
        val flags = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching { app.contentResolver.takePersistableUriPermission(uri, flags) }
        val name = runCatching { DocumentFile.fromTreeUri(app, uri)?.name }.getOrNull() ?: uri.lastPathSegment
        updateConfig(app) { it.copy(folderUri = uri.toString(), folderName = name) }
        runDueAsync(app, onFinished)
    }

    /** Registers the one app-background observer; called from FenixApplication's startup hook. */
    fun observeBackground(context: Context) {
        if (observing) return
        observing = true
        val app = context.applicationContext
        ProcessLifecycleOwner.get().lifecycle.addObserver(
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_STOP) runDueAsync(app)
            },
        )
    }

    /** Called on the preload background dispatcher once the stores are loaded. */
    internal fun onAppStart(context: Context) {
        val app = context.applicationContext
        val config = config(app)
        if (!config.enabled || config.folderUri.isNullOrBlank()) return
        scope.launch { runDueLocked(app, LocalDate.now()) }
    }

    fun runDueAsync(
        context: Context,
        onFinished: (() -> Unit)? = null,
    ) {
        val app = context.applicationContext
        scope.launch {
            runDueLocked(app, LocalDate.now())
            if (onFinished != null) kotlinx.coroutines.withContext(Dispatchers.Main) { onFinished() }
        }
    }

    private val runLock = Any()

    private fun runDueLocked(
        context: Context,
        today: LocalDate,
    ) {
        synchronized(runLock) {
            val store = configStore(context)
            val config = store.load()
            if (!config.enabled || config.folderUri.isNullOrBlank()) return
            // Once today's backup succeeded there is nothing due; skip serialising altogether.
            if (config.lastExportDay == today.toString()) return
            val text =
                runCatching {
                    SideravenBackup.export(
                        Spaces.get(context).data,
                        PreferencesEssentialsRepository.get(context).essentials.value,
                        PreferencesSidebarModeStore.get(context),
                        SideravenMenuOrderStore.get(context),
                    )
                }.getOrNull()
            if (text == null) {
                recordFailure(store, BackupAutoFailure.ExportFailed)
                return
            }
            val hash = backupContentHash(text)
            if (!backupDue(config, today, hash)) return
            val failure = runCatching { writeBackup(context, config, today, text) }.getOrElse { BackupAutoFailure.WriteFailed }
            if (failure == null) {
                store.update {
                    it.copy(
                        lastAttemptDay = today.toString(),
                        lastExportDay = today.toString(),
                        lastHash = hash,
                        lastFailure = null,
                        lastFailureAt = 0L,
                    )
                }
            } else {
                recordFailure(store, failure)
            }
        }
    }

    private fun recordFailure(
        store: BackupAutoConfigStore,
        failure: BackupAutoFailure,
    ) {
        store.update {
            it.copy(
                lastFailure = failure,
                lastFailureAt = System.currentTimeMillis(),
            )
        }
    }

    /** Writes [text] into the chosen folder and prunes old automatic files; null on success. */
    private fun writeBackup(
        context: Context,
        config: BackupAutoConfig,
        today: LocalDate,
        text: String,
    ): BackupAutoFailure? {
        val treeUri = config.folderUri?.let { runCatching { Uri.parse(it) }.getOrNull() } ?: return BackupAutoFailure.FolderGone
        val permission = context.contentResolver.persistedUriPermissions.any { it.uri == treeUri && it.isWritePermission }
        if (!permission) return BackupAutoFailure.PermissionLost
        val dir = DocumentFile.fromTreeUri(context, treeUri) ?: return BackupAutoFailure.FolderGone
        if (!dir.exists() || !dir.isDirectory) return BackupAutoFailure.FolderGone
        val name = autoBackupFileName(today)
        val existing = dir.findFile(name)
        val target =
            if (existing != null) {
                // Never overwrite/delete a same-named directory or an unwritable file.
                if (!existing.isFile || !existing.canWrite()) return BackupAutoFailure.WriteFailed
                existing
            } else {
                val created = dir.createFile("application/json", name) ?: return BackupAutoFailure.WriteFailed
                if (created.name != name) {
                    // Some providers rename on create; do not leave an arbitrary/duplicate file behind.
                    if (created.isFile) runCatching { created.delete() }
                    return BackupAutoFailure.WriteFailed
                }
                created
            }
        val output = context.contentResolver.openOutputStream(target.uri, "wt") ?: return BackupAutoFailure.WriteFailed
        try {
            output.use { it.write(text.toByteArray(Charsets.UTF_8)) }
        } catch (_: Exception) {
            return BackupAutoFailure.WriteFailed
        }
        val children = dir.listFiles()
        val entries = children.map { child -> child.name?.let { BackupFileEntry(it, isFile = child.isFile, canWrite = child.canWrite()) } }
        val deleteNames = pruneAutoBackupFiles(entries.filterNotNull(), config.keepCount).map { it.name }.toSet()
        if (deleteNames.isNotEmpty()) {
            children.filter { child -> child.isFile && child.name in deleteNames }.forEach { child -> runCatching { child.delete() } }
        }
        return null
    }
}
