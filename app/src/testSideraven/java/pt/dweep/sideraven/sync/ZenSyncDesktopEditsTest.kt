/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.sync

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import pt.dweep.sideraven.Essentials
import pt.dweep.sideraven.InMemoryEssentialsRepository
import pt.dweep.sideraven.InMemorySpacesRepository
import pt.dweep.sideraven.Spaces

/**
 * Ticket 23's repro attempts: after the tablet has synced, an edit made on the PC (as desktop
 * Zen writes it) must reach the tablet on the next sync. Realistic tablet clock (epoch ms).
 */
@RunWith(AndroidJUnit4::class)
class ZenSyncDesktopEditsTest {
    private val server = FakeSyncServer()
    private var now = 1_760_000_000_000L
    private val spaces = Spaces(InMemorySpacesRepository(), pinLinks = MutableStateFlow(emptyMap()), clock = { now })
    private val essentialsRepository = InMemoryEssentialsRepository()
    private val essentials = Essentials(essentialsRepository, MutableStateFlow(emptyMap()), clock = { now })
    private val base = InMemorySyncBaseRepository()
    private val settings = InMemoryZenSyncSettingsStore()
    private val zenSync = ZenSync({ server.credentials }, server, spaces, essentials, base, settings)

    private fun setUp() {
        server.put(ZenRecords.space("work", "Work", children = listOf("mail", "spec")))
        server.put(ZenRecords.pinned("mail", "https://mail.example", "work", title = "Mail"))
        server.put(ZenRecords.pinned("spec", "https://docs.example/spec", "work", title = "Spec"))
        server.put(ZenRecords.essential("cal", "https://calendar.example", "Calendar"))
        server.put(ZenRecords.layout(listOf("work"), mapOf("default" to listOf("cal"))))
        runBlocking { zenSync.firstSync(FirstSyncChoice.KeepSeparate) }
        server.requests.clear()
    }

    private fun sync() = runBlocking { zenSync.sync() }

    @Test
    fun `WHEN desktop renames a pin after the tablet synced THEN the tablet shows the new name`() {
        setUp()
        now += 60_000
        server.put(ZenRecords.pinned("mail", "https://mail.example", "work", title = "Mail", staticLabel = "Inbox"))

        sync()

        assertEquals("Inbox", spaces.data.pinned.first { it.id == "mail" }.customName)
    }

    @Test
    fun `WHEN desktop adds a pin after the tablet synced THEN the pin appears`() {
        setUp()
        now += 60_000
        server.put(ZenRecords.pinned("news", "https://news.example", "work", title = "News"))
        server.put(ZenRecords.space("work", "Work", children = listOf("mail", "spec", "news")))

        sync()

        assertTrue(spaces.data.pinned.any { it.id == "news" })
    }

    @Test
    fun `WHEN desktop renames an essential after the tablet synced THEN the tablet shows the new title`() {
        setUp()
        now += 60_000
        server.put(ZenRecords.essential("cal", "https://calendar.example", "My calendar"))

        sync()

        assertEquals("My calendar", essentialsRepository.essentials.value.first { it.id == "cal" || it.url == "https://calendar.example" }.title)
    }

    @Test
    fun `WHEN desktop changes an essential's url after the tablet synced THEN the tablet follows`() {
        setUp()
        now += 60_000
        server.put(ZenRecords.essential("cal", "https://calendar.example/week", "Calendar"))

        sync()

        val cal = essentialsRepository.essentials.value.first { it.title == "Calendar" }
        assertEquals("https://calendar.example/week", cal.url)
    }

    @Test
    fun `WHEN desktop moves a pin into a folder after the tablet synced THEN the tablet shows it in the folder`() {
        setUp()
        now += 60_000
        server.put(ZenRecords.folder("docs-folder", "Docs", "work", children = listOf("spec")))
        server.put(ZenRecords.pinned("spec", "https://docs.example/spec", "work", title = "Spec", folder = "docs-folder"))
        server.put(ZenRecords.space("work", "Work", children = listOf("docs-folder", "mail")))

        sync()

        assertEquals("docs-folder", spaces.data.pinned.first { it.id == "spec" }.folderId)
    }

    @Test
    fun `WHEN desktop deletes a pin after the tablet synced THEN the pin is gone`() {
        setUp()
        now += 60_000
        server.delete("spec")
        server.put(ZenRecords.space("work", "Work", children = listOf("mail")))

        sync()

        assertNull(spaces.data.pinned.firstOrNull { it.id == "spec" })
    }
}
