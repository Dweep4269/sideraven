/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui.menu

import androidx.navigation.NavDirections
import org.mozilla.fenix.components.menu.MenuHost

/**
 * Wraps Fenix's menu host so dismissals and navigation requested by menu items first run the
 * Sideraven panel's shrink-to-button close, then perform the real navigation action. Back-navigation
 * availability is checked before animating so a missing destination still falls back immediately.
 */
class SideravenMenuHost(
    private val delegate: MenuHost,
    private val closer: SideravenMenuCloser,
    private val canNavigateBackTo: (Int) -> Boolean = { true },
) : MenuHost {
    override fun dismiss() {
        closer.close { delegate.dismiss() }
    }

    override fun navigate(directions: NavDirections) {
        closer.close { delegate.navigate(directions) }
    }

    override fun navigateBackTo(destinationId: Int): Boolean {
        if (!canNavigateBackTo(destinationId)) return false
        closer.close { delegate.navigateBackTo(destinationId) }
        return true
    }
}
