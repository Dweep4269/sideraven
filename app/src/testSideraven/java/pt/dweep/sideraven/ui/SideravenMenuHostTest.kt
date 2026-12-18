/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui

import androidx.navigation.NavDirections
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.fenix.NavGraphDirections
import org.mozilla.fenix.components.menu.MenuHost
import pt.dweep.sideraven.ui.menu.SideravenMenuCloser
import pt.dweep.sideraven.ui.menu.SideravenMenuHost

/** Ticket 26: menu host dismiss/navigate waits for the animated close. */
@RunWith(AndroidJUnit4::class)
class SideravenMenuHostTest {
    private class RecordingHost(
        private val canGoBack: Boolean = true,
    ) : MenuHost {
        val calls = mutableListOf<String>()

        override fun dismiss() {
            calls += "dismiss"
        }

        override fun navigate(directions: NavDirections) {
            calls += "navigate:${directions.actionId}"
        }

        override fun navigateBackTo(destinationId: Int): Boolean {
            calls += "back:$destinationId"
            return canGoBack
        }
    }

    @Test
    fun `host dismiss and navigate wait for the animated close to run its action`() {
        val delegate = RecordingHost()
        val closer = SideravenMenuCloser()
        val host = SideravenMenuHost(delegate, closer)
        var pending: (() -> Unit)? = null
        closer.attach { after -> pending = after }

        host.dismiss()
        assertTrue(delegate.calls.isEmpty())
        pending?.invoke()
        assertEquals(listOf("dismiss"), delegate.calls)

        val directions = NavGraphDirections.actionGlobalSettingsFragment()
        host.navigate(directions)
        assertEquals(1, delegate.calls.size)
        pending?.invoke()
        assertEquals(listOf("dismiss", "navigate:${directions.actionId}"), delegate.calls)
    }

    @Test
    fun `host navigateBackTo rejects missing destinations at once and delays present ones`() {
        val missing = RecordingHost(canGoBack = false)
        val closer = SideravenMenuCloser()
        var pending: (() -> Unit)? = null
        closer.attach { after -> pending = after }

        assertFalse(SideravenMenuHost(missing, closer, canNavigateBackTo = { false }).navigateBackTo(42))
        assertTrue(missing.calls.isEmpty())
        assertEquals(null, pending)

        val present = RecordingHost(canGoBack = true)
        val host = SideravenMenuHost(present, closer, canNavigateBackTo = { it == 42 })
        assertTrue(host.navigateBackTo(42))
        assertTrue(present.calls.isEmpty())
        pending?.invoke()
        assertEquals(listOf("back:42"), present.calls)
    }
}
