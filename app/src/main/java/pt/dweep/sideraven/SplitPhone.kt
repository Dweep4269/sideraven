/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.content.Context

/** The default left-pane ratio of a new phone split: the narrow left pane at 38%, main page right. */
const val SPLIT_PHONE_DEFAULT_LEFT_RATIO = 0.38f

/** The default top-pane ratio of a new phone vertical split: the main page on top at 62%, narrow pane below. */
const val SPLIT_PHONE_DEFAULT_TOP_RATIO = 0.62f

/** Phones get the full split suite up to three panes, like tablets (ticket 46 scope decision). */
const val SPLIT_PHONE_MAX_PANES = 3

/** The minimum main-axis size of a phone pane in dp (fits two side by side on a 360dp phone). */
const val SPLIT_PHONE_MIN_PANE_MAIN_DP = 120f

/** Which split presentation a window width uses. */
enum class SplitPresentation {
    Phone,
    Tablet,
}

/**
 * Phone presentation follows the device/window's smallest width, not its current width: a large
 * phone in landscape (e.g. 900x412dp) is still a phone and keeps phone presentation; only
 * width/[smallestScreenWidthDp] geometry changes with rotation.
 */
fun splitPresentation(smallestScreenWidthDp: Int): SplitPresentation =
    if (smallestScreenWidthDp < QUALIFYING_WIDTH_DP) SplitPresentation.Phone else SplitPresentation.Tablet

/** Whether a window with [smallestScreenWidthDp] uses the Tweed-shaped phone presentation. */
fun isSplitPhone(smallestScreenWidthDp: Int): Boolean = splitPresentation(smallestScreenWidthDp) == SplitPresentation.Phone

/** Whether [context]'s window currently uses the phone split presentation. */
fun isSplitPhoneWindow(context: Context): Boolean = isSplitPhone(context.resources.configuration.smallestScreenWidthDp)

/** The maximum pane count for the presentation. */
fun splitMaxPanes(phone: Boolean): Int = if (phone) SPLIT_PHONE_MAX_PANES else SPLIT_MAX_PANES

/** The minimum pane main-axis size in dp for the presentation. */
fun splitMinPaneMainDp(phone: Boolean): Float = if (phone) SPLIT_PHONE_MIN_PANE_MAIN_DP else SPLIT_MIN_PANE_MAIN_DP

/**
 * The group a new split starts with. Tablet keeps the active tab first (left/top) with equal
 * shares. A phone horizontal split puts the narrow secondary pane on the left and the active main
 * tab on the wider right at the default left ratio; a phone vertical split keeps the active main
 * tab on top (62%) and puts the secondary pane below (38%).
 */
fun splitStartGroup(
    firstTabId: String,
    secondTabId: String,
    phone: Boolean = false,
    orientation: SplitOrientation = SplitOrientation.Horizontal,
): SplitGroup? {
    if (firstTabId == secondTabId) return null
    return if (phone) {
        when (orientation) {
            SplitOrientation.Horizontal ->
                SplitGroup(
                    paneIds = listOf(secondTabId, firstTabId),
                    orientation = SplitOrientation.Horizontal,
                    ratios = listOf(SPLIT_PHONE_DEFAULT_LEFT_RATIO),
                )
            SplitOrientation.Vertical ->
                SplitGroup(
                    paneIds = listOf(firstTabId, secondTabId),
                    orientation = SplitOrientation.Vertical,
                    ratios = listOf(SPLIT_PHONE_DEFAULT_TOP_RATIO),
                )
        }
    } else {
        SplitGroup(
            paneIds = listOf(firstTabId, secondTabId),
            orientation = orientation,
            ratios = equalSplitRatios(2),
        )
    }
}

/**
 * The [splitStartGroup] arguments for a phone single-page content drop: dropping left keeps the
 * dragged tab as the narrow left pane, dropping right makes it the main right pane, dropping top
 * makes it the main top pane and dropping bottom puts it below the main top pane.
 */
fun phoneContentDropStart(
    selectedTabId: String,
    draggedTabId: String,
    zone: SplitSnapZone?,
): Pair<String, String>? {
    if (selectedTabId == draggedTabId) return null
    return when (zone) {
        SplitSnapZone.Right, SplitSnapZone.Top -> draggedTabId to selectedTabId
        else -> selectedTabId to draggedTabId
    }
}

/**
 * Keeps a valid phone split group as-is: phones support the full split suite (two or three panes,
 * horizontal or vertical, mixed trees, ratios and pane order). Left/right branches stay Canvas on
 * phones via [splitCanvasEnabled]; top-down branches are normal unless Dynamic canvas split is on.
 */
@Suppress("UNUSED_PARAMETER")
fun phoneSplitGroup(
    group: SplitGroup,
    selectedTabId: String? = null,
): SplitGroup = group

/**
 * The focus pane for a phone group: the selected pane when it is in the group, otherwise the
 * first pane in reading order.
 */
fun splitPhoneFocus(
    normalized: SplitGroup,
    selectedTabId: String?,
): String? = selectedTabId?.takeIf { it in normalized.paneIds } ?: normalized.paneIds.firstOrNull()

/**
 * The group to pin and show on a phone: the valid two- or three-pane group preserved as-is; null
 * when one of its pane tabs is missing.
 */
@Suppress("UNUSED_PARAMETER")
fun phonePinGroup(
    group: SplitGroup,
    selectedTabId: String?,
    availableTabIds: Set<String>,
): SplitGroup? {
    val normalized = phoneSplitGroup(group, selectedTabId)
    if (normalized.paneIds.size !in 2..splitMaxPanes(phone = true)) return null
    if (normalized.paneIds.any { it !in availableTabIds }) return null
    return normalized
}

/** The chrome plan for a split in the current presentation (ticket 52). */
data class SplitPhoneChromePlan(
    val compactHeaders: Boolean,
    val dynamicToolbar: Boolean,
)

/**
 * Phone chrome plan: compact pane headers always show; Fenix's toolbar and Sideraven's dynamic
 * toolbar driver stay active unless the Sidebar Address Bar layout hides Fenix's toolbar
 * ([toolbarHidden]), in which case the panes use the header-only layout.
 */
fun splitPhoneChromePlan(
    phone: Boolean,
    toolbarHidden: Boolean,
): SplitPhoneChromePlan =
    SplitPhoneChromePlan(
        compactHeaders = phone,
        dynamicToolbar = !toolbarHidden,
    )
