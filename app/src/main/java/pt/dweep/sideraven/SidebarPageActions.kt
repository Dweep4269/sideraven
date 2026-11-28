/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.app.Activity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mozilla.components.browser.state.selector.selectedTab
import mozilla.components.browser.state.state.TabSessionState
import mozilla.components.concept.engine.prompt.ShareData
import mozilla.components.concept.engine.utils.ABOUT_HOME_URL
import mozilla.components.support.ktx.kotlin.getOrigin
import mozilla.components.support.ktx.kotlin.isContentUrl
import org.mozilla.fenix.HomeActivity
import org.mozilla.fenix.NavGraphDirections
import org.mozilla.fenix.components.menu.MenuAccessPoint
import org.mozilla.fenix.components.share.ShareSource
import org.mozilla.fenix.tabstray.redux.state.Page
import org.mozilla.fenix.ext.components

/**
 * In the Sidebar layout, what Fenix's hidden toolbar offered: its ⋮ menu and its site panel,
 * opened exactly as the toolbar opens them.
 */
object SidebarPageActions {
    /** Fenix's main menu, from the browser or the home screen. */
    fun openMenu(
        activity: HomeActivity,
        onHome: Boolean,
    ) {
        sidebarNavController(activity)?.navigate(
            NavGraphDirections.actionGlobalMenuDialogFragment(accesspoint = if (onHome) MenuAccessPoint.Home else MenuAccessPoint.Browser),
        )
    }

    /** Fenix's synced-tabs page: the Tab Tray on the tabs open on the user's other devices. */
    fun openSyncedTabs(activity: Activity) {
        val home = activity as? HomeActivity ?: return
        sidebarNavController(home)?.navigate(NavGraphDirections.actionGlobalTabManagementFragment(page = Page.SyncedTabs))
    }

    /**
     * Shares the selected tab's page through Fenix's share sheet, the same path as the 3-dot menu
     * (ticket 50): the system sheet with Save as PDF, Print, Send to devices and QR where Android
     * supports it, the in-app sheet with Save to device below that. The homepage and a blank tab
     * have nothing to share.
     */
    fun sharePage(activity: Activity) {
        val home = activity as? HomeActivity ?: return
        val tab = home.components.core.store.state.selectedTab ?: return
        val request = shareRequest(tab) ?: return
        home.components.useCases.shareUseCases.shareUrl(
            id = request.tabId,
            url = request.url,
            title = request.title,
            // The same source the menu records: nothing new in telemetry (ticket 50).
            source = ShareSource.BROWSER_MENU,
            isPrivate = request.private,
            isCustomTab = false,
            navigateToShareFragment = {
                val data = arrayOf(ShareData(title = request.title, url = request.url, private = request.private))
                sidebarNavController(home)?.navigate(
                    NavGraphDirections.actionGlobalShareFragment(
                        sessionId = request.tabId,
                        data = data,
                        showPage = true,
                    ),
                )
            },
        )
    }

    /** Fenix's site panel (permissions, trackers blocked, certificate) for the selected tab. */
    fun openSitePanel(activity: HomeActivity) {
        val components = activity.components
        val tab = components.core.store.state.selectedTab ?: return
        activity.lifecycleScope.launch {
            val permissions =
                withContext(Dispatchers.IO) {
                    tab.content.url.getOrigin()?.let { origin ->
                        components.core.geckoSitePermissionsStorage.findSitePermissionsBy(origin, private = tab.content.private)
                    }
                }
            components.useCases.trackingProtectionUseCases.containsException(tab.id) { hasException ->
                activity.lifecycleScope.launch {
                    sidebarNavController(activity)?.navigate(
                        NavGraphDirections.actionGlobalTrustPanelFragment(
                            sessionId = tab.id,
                            url = tab.content.url,
                            title = tab.content.title,
                            isLocalPdf = tab.content.url.isContentUrl(),
                            isSecured = tab.content.securityInfo.isSecure,
                            sitePermissions = permissions,
                            certificate = tab.content.securityInfo.certificate,
                            permissionHighlights = tab.content.permissionHighlights,
                            isTrackingProtectionEnabled = tab.trackingProtection.enabled && !hasException,
                        ),
                    )
                }
            }
        }
    }
}

/** The selected page handed to Fenix's share sheet, or null when there is nothing to share (ticket 50). */
internal data class ShareRequest(
    val tabId: String,
    val url: String,
    val title: String?,
    val private: Boolean,
)

/** What [tab] gives the share sheet: its URL and title, and its privacy. Nothing else travels. */
internal fun shareRequest(tab: TabSessionState): ShareRequest? {
    val url = tab.content.url
    if (!url.isShareable()) return null
    return ShareRequest(tabId = tab.id, url = url, title = tab.content.title, private = tab.content.private)
}

/** Whether this is a page worth sharing: not empty, the homepage or a blank tab. */
private fun String.isShareable(): Boolean =
    isNotBlank() && !equals(ABOUT_HOME_URL, ignoreCase = true) && !equals("about:blank", ignoreCase = true)
