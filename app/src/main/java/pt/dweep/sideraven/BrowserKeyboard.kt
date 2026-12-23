/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.view.KeyEvent
import mozilla.components.browser.state.state.BrowserState
import mozilla.components.concept.engine.utils.ABOUT_HOME_URL
import org.mozilla.fenix.HomeActivity
import org.mozilla.fenix.R
import org.mozilla.fenix.ext.components
import org.mozilla.fenix.ext.openToBrowser

enum class BrowserShortcut { NextTab, PreviousTab, CloseTab, Back, Forward }

/** Browser operations kept separate from key decoding and tab eligibility. */
data class BrowserKeyboardActions(
    val selectTab: (String) -> Unit = {},
    val closeTab: (String) -> Unit = {},
    val goBack: (String) -> Unit = {},
    val goForward: (String) -> Unit = {},
    val showBrowser: () -> Unit = {},
)

/** Browser-level shortcuts work on phones as well as with the Sidebar shown. */
object BrowserKeyboard {
    fun commandFor(
        keyCode: Int,
        ctrl: Boolean,
        shift: Boolean,
        alt: Boolean,
        meta: Boolean,
    ): BrowserShortcut? =
        when {
            meta -> null
            ctrl && !alt && keyCode == KeyEvent.KEYCODE_TAB -> if (shift) BrowserShortcut.PreviousTab else BrowserShortcut.NextTab
            ctrl && !alt && !shift && keyCode == KeyEvent.KEYCODE_W -> BrowserShortcut.CloseTab
            alt && !ctrl && !shift && keyCode == KeyEvent.KEYCODE_DPAD_LEFT -> BrowserShortcut.Back
            alt && !ctrl && !shift && keyCode == KeyEvent.KEYCODE_DPAD_RIGHT -> BrowserShortcut.Forward
            else -> null
        }

    /**
     * Stable Tab List order, including open Essentials and pins, without crossing Spaces or
     * privacy modes. The homepage tab is not a Tab List entry (ticket 44), so it is skipped too.
     */
    fun tabIdsFor(
        state: BrowserState,
        isPrivate: Boolean,
        spaces: SpacesData? = null,
        essentialTabIds: Set<String> = emptySet(),
        pinnedLinks: Map<String, String> = emptyMap(),
    ): List<String> {
        val pinSpaces = spaces?.pinned.orEmpty().associate { it.id to it.spaceId }
        val pinnedTabSpaces = pinnedLinks.mapNotNull { (pin, tab) -> pinSpaces[pin]?.let { tab to it } }.toMap()
        return state.tabs
            .asReversed()
            .filter { tab ->
                tab.content.private == isPrivate &&
                    !tab.content.url.equals(ABOUT_HOME_URL, ignoreCase = true) &&
                    (
                        isPrivate || spaces == null || tab.id in essentialTabIds ||
                            (pinnedTabSpaces[tab.id] ?: spaces.spaceOf(tab.id)) == spaces.current.id
                    )
            }.map { it.id }
    }

    fun perform(
        command: BrowserShortcut,
        state: BrowserState,
        isPrivate: Boolean,
        tabIds: List<String>,
        actions: BrowserKeyboardActions,
    ) {
        when (command) {
            BrowserShortcut.NextTab, BrowserShortcut.PreviousTab -> {
                if (tabIds.isEmpty()) return
                val current = tabIds.indexOf(state.selectedTabId)
                val next =
                    if (current == -1) {
                        if (command == BrowserShortcut.NextTab) 0 else tabIds.lastIndex
                    } else {
                        Math.floorMod(current + if (command == BrowserShortcut.NextTab) 1 else -1, tabIds.size)
                    }
                val target = tabIds[next]
                if (target != state.selectedTabId) actions.selectTab(target)
                actions.showBrowser()
            }
            BrowserShortcut.CloseTab -> {
                val tab = state.tabs.firstOrNull { it.id == state.selectedTabId && it.content.private == isPrivate } ?: return
                // The homepage tab is not a Tab List entry, so there is nothing to close.
                if (!tab.content.url.equals(ABOUT_HOME_URL, ignoreCase = true)) actions.closeTab(tab.id)
            }
            BrowserShortcut.Back, BrowserShortcut.Forward -> {
                val tab = state.tabs.firstOrNull { it.id == state.selectedTabId && it.content.private == isPrivate } ?: return
                if (command == BrowserShortcut.Back && tab.content.canGoBack) actions.goBack(tab.id)
                if (command == BrowserShortcut.Forward && tab.content.canGoForward) actions.goForward(tab.id)
            }
        }
    }

    /** Run before web content sees the event; leave Settings, dialogs and Custom Tabs alone. */
    fun handle(
        activity: HomeActivity,
        event: KeyEvent,
    ): Boolean {
        val command =
            commandFor(event.keyCode, event.isCtrlPressed, event.isShiftPressed, event.isAltPressed, event.isMetaPressed)
                ?: return false
        if (!SidebarGate.hostsSidebar(activity)) return false
        val nav = sidebarNavController(activity) ?: return false
        val destination = nav.currentDestination?.id
        if (destination != R.id.browserFragment && destination != R.id.homeFragment) return false
        // Consume releases and held-key repeats, so they cannot also move focus or switch twice.
        if (event.action != KeyEvent.ACTION_DOWN || event.repeatCount > 0) return true
        // The selected tab is out of sight behind the home screen: only switching tabs applies there.
        if (destination == R.id.homeFragment && command != BrowserShortcut.NextTab && command != BrowserShortcut.PreviousTab) return true
        val components = activity.components
        val state = components.core.store.state
        // The current Space still applies when a narrow window hides the Sidebar.
        val spaces = Spaces.get(activity)
        val isPrivate = activity.browsingModeManager.mode.isPrivate
        val essentialTabIds = Essentials.processLinks.value.values.toSet()
        val pinnedTabIds = spaces.pinnedLinks.value.values.toSet()
        val ids =
            tabIdsFor(
                state = state,
                isPrivate = isPrivate,
                spaces = spaces.data,
                essentialTabIds = essentialTabIds,
                pinnedLinks = spaces.pinnedLinks.value,
            )
        perform(
            command = command,
            state = state,
            isPrivate = isPrivate,
            tabIds = ids,
            actions =
                BrowserKeyboardActions(
                    selectTab = { components.useCases.tabsUseCases.selectTab(it) },
                    closeTab = { tabId ->
                        closeTabWithUndo(
                            activity = activity,
                            tabId = tabId,
                            source =
                                when (tabId) {
                                    in essentialTabIds -> TabCloseSource.EssentialTab
                                    in pinnedTabIds -> TabCloseSource.PinnedTab
                                    else -> TabCloseSource.Tab
                                },
                            isPrivate = isPrivate,
                            tabListEmptied = ids.none { it != tabId && it !in essentialTabIds && it !in pinnedTabIds },
                        )
                    },
                    goBack = { components.useCases.sessionUseCases.goBack(it) },
                    goForward = { components.useCases.sessionUseCases.goForward(it) },
                    showBrowser = { nav.openToBrowser() },
                ),
        )
        return true
    }
}
