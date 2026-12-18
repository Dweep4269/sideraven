/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.graphics.Bitmap
import mozilla.components.browser.state.state.TabSessionState
import mozilla.components.concept.engine.utils.ABOUT_HOME_URL

/**
 * The tabs the Divider menu's Add pane picker may offer for a split group: another ordinary
 * Tab List tab in the same Space as the group, in the same normal/private mode, excluding group
 * tabs, tabs linked to Essentials or Pinned Tabs ([excludedTabIds]) and a Space's empty home
 * placeholder. Empty once the group already has [SPLIT_MAX_PANES] panes.
 */
fun splitAddPaneCandidates(
    tabs: List<TabSessionState>,
    paneIds: List<String>,
    excludedTabIds: Set<String> = emptySet(),
    phone: Boolean = false,
    spaceOf: (String) -> String?,
): List<TabSessionState> {
    if (paneIds.size !in 2 until splitMaxPanes(phone)) return emptyList()
    val group = paneIds.toSet()
    val primary = paneIds.firstNotNullOfOrNull { id -> tabs.firstOrNull { it.id == id } } ?: return emptyList()
    val isPrivate = primary.content.private
    val primarySpace = if (isPrivate) null else spaceOf(primary.id)
    return tabs.filter { tab ->
        tab.id !in group &&
            tab.id !in excludedTabIds &&
            tab.content.private == isPrivate &&
            !tab.content.url.equals(ABOUT_HOME_URL, ignoreCase = true) &&
            (isPrivate || primarySpace == null || spaceOf(tab.id) == primarySpace)
    }
}

/** One row in the Add pane picker, styled like a Sidebar tab row. */
data class SplitAddPaneRow(
    val tabId: String,
    val title: String,
    val description: String,
    val icon: Bitmap?,
    val url: String = "",
)

/**
 * Builds the Add pane picker's rows from the candidate tabs immediately: Sidebar-style title (the
 * tab title, falling back to its URL when blank), TalkBack description, and only the tab's own
 * icon. Stored favicons load later off the main thread through [loadSplitAddPaneIcons].
 */
fun splitAddPaneRows(candidates: List<TabSessionState>): List<SplitAddPaneRow> =
    candidates.map { tab ->
        val title = tab.content.title.ifBlank { tab.content.url }
        SplitAddPaneRow(
            tabId = tab.id,
            title = title,
            description = title,
            icon = tab.content.icon,
            url = tab.content.url,
        )
    }

/**
 * Resolves the stored favicon of each row that has no tab icon yet, one at a time, binding it on
 * the main thread only while the picker is still active and the row's tab still exists.
 */
internal suspend fun loadSplitAddPaneIcons(
    rows: List<SplitAddPaneRow>,
    isActive: () -> Boolean,
    tabExists: (String) -> Boolean,
    loadIcon: suspend (String) -> Bitmap?,
    bindIcon: (String, Bitmap) -> Unit,
) {
    for (row in rows) {
        if (row.icon != null || row.url.isBlank()) continue
        if (!isActive()) return
        if (!tabExists(row.tabId)) continue
        val icon = loadIcon(row.url) ?: continue
        if (!isActive()) return
        if (!tabExists(row.tabId)) continue
        bindIcon(row.tabId, icon)
    }
}

/** The store move that puts the newly added third pane right beneath the second pane. */
data class SplitTabMove(
    val tabIds: List<String>,
    val targetTabId: String,
    val placeAfter: Boolean,
)

/**
 * The Tab List displays the store in reverse order, so placing the new pane **before**
 * [afterPaneId] in the store makes it appear **after** (below) [afterPaneId] in the Tab List,
 * keeping the three gathered rows together when the split is later un-split.
 */
fun splitAddedPaneMove(
    tabId: String,
    afterPaneId: String,
): SplitTabMove = SplitTabMove(listOf(tabId), afterPaneId, placeAfter = false)
