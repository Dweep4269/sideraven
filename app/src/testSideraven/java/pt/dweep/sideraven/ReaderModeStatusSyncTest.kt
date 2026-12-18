/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import mozilla.components.browser.state.state.ReaderState
import mozilla.components.browser.state.store.BrowserStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mozilla.fenix.browser.ReaderModeStatus
import org.mozilla.fenix.browser.store.BrowserScreenAction.ReaderModeStatusUpdated
import org.mozilla.fenix.browser.store.BrowserScreenStore

/**
 * Ticket 13: reader-mode availability follows the focused pane. The pure helper maps a tab's
 * reader state to the toolbar status, and the sync only dispatches when the (available, active)
 * pair changes and never doubles work the existing reader feature callback already did.
 */
class ReaderModeStatusSyncTest {
    @Test
    fun `WHEN a tab is readerable THEN the toolbar status offers reader mode and follows active`() {
        assertEquals(ReaderModeStatus(isAvailable = true, isActive = false), readerModeStatusOf(ReaderState(readerable = true)))
        assertEquals(ReaderModeStatus(isAvailable = true, isActive = true), readerModeStatusOf(ReaderState(readerable = true, active = true)))
    }

    @Test
    fun `WHEN a tab is not readerable THEN the status is unavailable and only follows active`() {
        assertEquals(ReaderModeStatus.UNKNOWN, readerModeStatusOf(ReaderState()))
        assertEquals(
            ReaderModeStatus(isAvailable = false, isActive = true),
            readerModeStatusOf(ReaderState(readerable = false, active = true)),
        )
    }

    @Test
    fun `WHEN the reader state only changes bookkeeping fields THEN the status pair is unchanged`() {
        val base = ReaderState(readerable = true, active = false, scrollY = 0, checkRequired = false, connectRequired = false)
        val samePair = base.copy(scrollY = 420, checkRequired = true, connectRequired = true)

        assertEquals(readerModeStatusOf(base), readerModeStatusOf(samePair))
    }

    @Test
    fun `WHEN sync sees a new selection THEN it dispatches that pane status once and skips unchanged pairs`() {
        val screen = BrowserScreenStore()
        val sync = ReaderModeStatusSync(BrowserStore(), screen)

        assertTrue(sync.sync(ReaderState(readerable = true, active = false)))
        assertEquals(ReaderModeStatus(true, false), screen.state.readerModeStatus)
        assertFalse(sync.sync(ReaderState(readerable = true, active = false, checkRequired = true)))

        assertTrue(sync.sync(ReaderState(readerable = false, active = false)))
        assertEquals(ReaderModeStatus.UNKNOWN, screen.state.readerModeStatus)
        assertFalse(sync.sync(ReaderState(readerable = false, active = false)))
    }

    @Test
    fun `WHEN the existing reader callback already dispatched the status THEN sync does not dispatch it again`() {
        val screen = BrowserScreenStore()
        val sync = ReaderModeStatusSync(BrowserStore(), screen)

        screen.dispatch(ReaderModeStatusUpdated(ReaderModeStatus(isAvailable = true, isActive = true)))

        assertFalse(sync.sync(ReaderState(readerable = true, active = true)))
        assertFalse(sync.sync(ReaderState(readerable = true, active = true)))
    }

    @Test
    fun `WHEN the feature callback changes the screen status THEN syncing the earlier status restores it`() {
        val screen = BrowserScreenStore()
        val sync = ReaderModeStatusSync(BrowserStore(), screen)
        val earlier = ReaderState(readerable = true, active = false)

        assertTrue(sync.sync(earlier))
        // Fenix's ReaderViewFeature callback dispatches directly, bypassing the sync's state.
        screen.dispatch(ReaderModeStatusUpdated(ReaderModeStatus(isAvailable = false, isActive = true)))
        assertEquals(ReaderModeStatus(false, true), screen.state.readerModeStatus)

        assertTrue(sync.sync(earlier))
        assertEquals(ReaderModeStatus(true, false), screen.state.readerModeStatus)
    }
}
