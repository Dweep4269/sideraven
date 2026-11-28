/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ticket 43: Send to desktop is offered only when the desktop advertises normal-tabs sync. */
class SendCapabilityTest {
    private fun settings(
        enabled: Boolean = true,
        firstSyncDone: Boolean = true,
        syncSpaces: Boolean = true,
    ) = ZenSyncSettings(enabled = enabled, firstSyncDone = firstSyncDone, syncSpaces = syncSpaces)

    @Test
    fun `GIVEN the desktop advertises normal tabs THEN sending is on with Zen Sync on and set up`() {
        assertTrue(desktopSendingEnabled(settings(), DesktopView(normalTabs = true)))
    }

    @Test
    fun `GIVEN the desktop does not advertise normal tabs THEN sending is off`() {
        assertFalse(desktopSendingEnabled(settings(), DesktopView(normalTabs = false)))
    }

    @Test
    fun `GIVEN Zen Sync is off THEN sending is off whatever the desktop says`() {
        assertFalse(desktopSendingEnabled(settings(enabled = false), DesktopView(normalTabs = true)))
    }

    @Test
    fun `GIVEN First Sync is not done THEN sending is off`() {
        assertFalse(desktopSendingEnabled(settings(firstSyncDone = false), DesktopView(normalTabs = true)))
    }

    @Test
    fun `GIVEN Spaces sync is off THEN sending is off`() {
        assertFalse(desktopSendingEnabled(settings(syncSpaces = false), DesktopView(normalTabs = true)))
    }

    @Test
    fun `RemoveDesktopSend hands its id to the remover`() {
        val removed = mutableListOf<String>()
        val handler =
            pt.dweep.sideraven.SidebarIntentHandler(
                selectTab = {},
                openNewTab = {},
                removeDesktopSend = { removed += it },
            )

        handler.handle(pt.dweep.sideraven.SidebarIntent.RemoveDesktopSend("send-1"), pt.dweep.sideraven.SidebarUiState.Hidden)

        assertEquals(listOf("send-1"), removed)
    }
}
