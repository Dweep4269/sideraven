/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/** Ticket 07: automatic backup naming, pruning, due scheduling, config storage and nudges. */
@RunWith(AndroidJUnit4::class)
class BackupAutoTest {
    private val today = LocalDate.of(2026, 10, 10)

    @Test
    fun `automatic backups are dated and only the newest N matching files are pruned`() {
        assertEquals("sideraven-backup-2026-10-10.json", autoBackupFileName(today))
        assertEquals(today, autoBackupFileDate("sideraven-backup-2026-10-10.json"))
        assertNull(autoBackupFileDate("sideraven-backup-2026-13-99.json"))
        assertNull(autoBackupFileDate("holiday.json"))
        assertNull(autoBackupFileDate("sideraven-backup-2026-10-10.json.bak"))
        assertTrue(isAutoBackupFile("sideraven-backup-2026-10-10.json"))
        assertFalse(isAutoBackupFile("notes.txt"))

        val names =
            listOf(
                "sideraven-backup-2026-10-01.json",
                "sideraven-backup-2026-10-05.json",
                "sideraven-backup-2026-10-03.json",
                "sideraven-backup-2026-10-10.json",
                "sideraven-backup-2026-10-07.json",
                "other.json",
                "sideraven-backup-2026-09-01.json.bak",
            )

        assertEquals(
            listOf("sideraven-backup-2026-10-01.json", "sideraven-backup-2026-10-03.json"),
            pruneAutoBackupNames(names, keep = 3).sorted(),
        )
        assertEquals(emptyList<String>(), pruneAutoBackupNames(names, keep = 10))

        // A directory named like a backup is never selected or counted for pruning.
        val entries =
            listOf(
                BackupFileEntry("sideraven-backup-2026-10-01.json", isFile = false),
                BackupFileEntry("sideraven-backup-2026-10-02.json", isFile = true, canWrite = false),
                BackupFileEntry("sideraven-backup-2026-10-03.json", isFile = true),
                BackupFileEntry("sideraven-backup-2026-10-04.json", isFile = true),
                BackupFileEntry("sideraven-backup-2026-10-05.json", isFile = true),
                BackupFileEntry("keep-me.txt", isFile = true),
            )
        assertEquals(
            listOf("sideraven-backup-2026-10-03.json"),
            pruneAutoBackupFiles(entries, keep = 2).map { it.name },
        )
        assertEquals(
            listOf(
                "sideraven-backup-2026-10-01.json",
                "sideraven-backup-2026-10-03.json",
                "sideraven-backup-2026-10-05.json",
                "sideraven-backup-2026-10-07.json",
            ),
            pruneAutoBackupNames(names, keep = 1).sorted(),
        )
    }

    @Test
    fun `content hash notices changes and automatic backup is due at most once a day when data changed`() {
        assertEquals(backupContentHash("same"), backupContentHash("same"))
        assertTrue(backupContentHash("one") != backupContentHash("two"))

        val ready = BackupAutoConfig(enabled = true, folderUri = "content://tree/backups")
        assertTrue(backupDue(ready, today, "hash-a"))

        // An attempt already ran today: no second run today, even for new data.
        val attempted = ready.copy(lastAttemptDay = today.toString(), lastExportDay = today.toString(), lastHash = "hash-a")
        assertFalse(backupDue(attempted, today, "hash-b"))
        // Tomorrow with the same data: nothing changed, so no export.
        assertFalse(backupDue(attempted, today.plusDays(1), "hash-a"))
        // Tomorrow with changed data: due.
        assertTrue(backupDue(attempted, today.plusDays(1), "hash-b"))
        // A failed attempt does not consume the day: it can retry the same day.
        val failed = ready.copy(lastAttemptDay = today.toString(), lastFailure = BackupAutoFailure.WriteFailed)
        assertTrue(backupDue(failed, today, "hash-a"))
        // Only a successful export today consumes the day.
        assertFalse(backupDue(failed.copy(lastExportDay = today.toString()), today, "hash-a"))
        // Off or no folder: never due.
        assertFalse(backupDue(ready.copy(enabled = false), today, "hash-a"))
        assertFalse(backupDue(ready.copy(folderUri = null), today, "hash-a"))
    }

    @Test
    fun `nudge appears when automatic backup is off or stale, and status reports last export or failure`() {
        assertEquals(BackupNudge.Off, backupNudge(BackupAutoConfig(enabled = false), today))
        assertEquals(BackupNudge.NoFolder, backupNudge(BackupAutoConfig(enabled = true), today))
        val chosen = BackupAutoConfig(enabled = true, folderUri = "content://tree/backups")
        assertEquals(BackupNudge.Stale, backupNudge(chosen, today))
        assertNull(backupNudge(chosen.copy(lastExportDay = today.minusDays(5).toString()), today))
        assertEquals(
            BackupNudge.Stale,
            backupNudge(chosen.copy(lastExportDay = today.minusDays(BACKUP_NUDGE_DAYS).toString()), today),
        )

        assertEquals(BackupAutoStatus.NoBackup, backupAutoStatus(chosen))
        assertEquals(BackupAutoStatus.Exported(today.toString()), backupAutoStatus(chosen.copy(lastExportDay = today.toString())))
        assertEquals(
            BackupAutoStatus.Failed(BackupAutoFailure.PermissionLost),
            backupAutoStatus(chosen.copy(lastExportDay = today.toString(), lastFailure = BackupAutoFailure.PermissionLost)),
        )
        assertEquals(BackupAutoStatus.Failed(BackupAutoFailure.FolderGone), backupAutoStatus(chosen.copy(lastFailure = BackupAutoFailure.FolderGone)))
        assertEquals(BackupAutoStatus.Failed(BackupAutoFailure.ExportFailed), backupAutoStatus(chosen.copy(lastFailure = BackupAutoFailure.ExportFailed)))
        assertEquals(BackupAutoStatus.Failed(BackupAutoFailure.WriteFailed), backupAutoStatus(chosen.copy(lastFailure = BackupAutoFailure.WriteFailed)))
    }

    @Test
    fun `config round-trips in its own store and never enters the backup payload`() {
        val backend = InMemorySettingsBackend()
        val store = BackupAutoConfigStore(backend)
        val config =
            BackupAutoConfig(
                enabled = true,
                folderUri = "content://com.android.externalstorage.documents/tree/primary%3ABackups",
                folderName = "Backups",
                keepCount = 10,
                lastAttemptDay = "2026-10-10",
                lastExportDay = "2026-10-09",
                lastHash = "abc123",
                lastFailure = BackupAutoFailure.FolderGone,
                lastFailureAt = 1234L,
            )

        store.config = config

        assertEquals(config, BackupAutoConfigStore(backend).load())
        val updated = store.update { it.copy(enabled = false, keepCount = 3, lastFailure = null) }
        assertEquals(false, updated.enabled)
        assertEquals(3, store.load().keepCount)
        assertNull(store.load().lastFailure)

        val payload = SideravenBackup.export(SpacesData(spaces = emptyList(), currentSpaceId = ""), emptyList(), InMemorySidebarModeStore())
        assertFalse(payload.contains("content://com.android.externalstorage.documents"))
        assertFalse(payload.contains("Backups"))
        assertFalse(payload.contains("abc123"))
        assertFalse(payload.contains("folderUri"))
    }
}
