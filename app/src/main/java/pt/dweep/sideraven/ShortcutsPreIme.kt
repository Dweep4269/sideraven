/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.content.Context
import android.view.KeyEvent
import org.mozilla.fenix.HomeActivity

/**
 * The browser's and the Sidebar's shortcuts, offered before the keyboard app sees the key. While a
 * text field has focus, on a page or in the app, the keyboard app gets each key first and may keep
 * it, or hand it straight to the field; `HomeActivity.dispatchKeyEvent` then never sees it. That
 * hook stays for when nothing has focus. Returns true when the key was a shortcut.
 */
fun handleShortcutPreIme(
    context: Context,
    event: KeyEvent,
): Boolean = (context is HomeActivity && BrowserKeyboard.handle(context, event)) || SidebarKeyboard.handle(event)
