/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import kotlin.math.roundToInt

/** How a split pane header presents: the tablet header (close, back, forward, copy, URL) or the compact phone header (copy, name, no close or back/forward). */
enum class SplitPaneHeaderMode {
    Tablet,
    Compact,
}

/**
 * Whether the split pane headers show: on phones the compact headers always show; on tablets only
 * while Fenix's toolbar is hidden (the Sidebar Address Bar layout), because a visible Fenix toolbar
 * is one full-width bar that already follows the Focused Pane.
 */
fun splitPaneHeadersShown(
    toolbarHidden: Boolean,
    phone: Boolean = false,
): Boolean = phone || toolbarHidden

/** The header height for [mode] in dp, or 0 when the headers are hidden because Fenix's toolbar is shown. */
fun splitPaneHeaderHeightDp(
    mode: SplitPaneHeaderMode,
    showHeaders: Boolean = true,
): Float =
    if (!showHeaders) {
        0f
    } else {
        when (mode) {
            SplitPaneHeaderMode.Tablet -> 28f
            SplitPaneHeaderMode.Compact -> 24f
        }
    }

/**
 * The shortest header button width: the shorter 28/24dp headers keep their buttons usable with a
 * 48dp-wide touch area, centred around each icon (the header's height bounds the vertical reach).
 */
const val SPLIT_PANE_HEADER_MIN_TOUCH_DP = 48f

/** The layout width of a header button in px: at least [SPLIT_PANE_HEADER_MIN_TOUCH_DP] wide. */
fun splitPaneHeaderButtonWidthPx(
    heightPx: Int,
    density: Float,
): Int = maxOf(heightPx, (SPLIT_PANE_HEADER_MIN_TOUCH_DP * density).roundToInt())

/** The pane card corner radius in px from the Corner radius setting (dp), clamped to its 0..24 dp range. */
fun splitPaneCornerRadiusPx(
    radiusDp: Float,
    density: Float,
): Float = radiusDp.coerceIn(0f, 24f) * density

/** The index of the focused pane in [paneIds], or null when [selectedTabId] is outside the group. */
fun focusedPaneIndex(
    paneIds: List<String>,
    selectedTabId: String?,
): Int? {
    if (selectedTabId == null) return null
    return paneIds.indexOf(selectedTabId).takeIf { it >= 0 }
}

/** What a split pane's header shows for one tab, apart from the views. */
data class SplitPaneHeaderModel(
    val displayText: String,
    val copyUrl: String?,
    val showClose: Boolean,
    val showBack: Boolean,
    val showForward: Boolean,
    val showCopy: Boolean,
    val canGoBack: Boolean,
    val canGoForward: Boolean,
    val closeDescription: String?,
    val backDescription: String?,
    val forwardDescription: String?,
    val copyDescription: String,
    val textDescription: String,
)

/**
 * The host a pane header shows on tablet: the web page's host without scheme, path or a leading
 * "www.", like the Sidebar Address Bar. Non-web pages fall back to the trimmed URL.
 */
fun splitPaneDisplayHost(url: String?): String {
    val trimmed = url?.trim().orEmpty()
    if (trimmed.isEmpty()) return ""
    val uri = runCatching { java.net.URI(trimmed) }.getOrNull()
    val scheme = uri?.scheme?.lowercase()
    if (scheme != "http" && scheme != "https") return trimmed
    return uri.host?.removePrefix("www.")?.takeIf { it.isNotBlank() } ?: trimmed
}

/** The text a pane header shows: the domain on tablet, the tab's name (or its URL when untitled) on compact. */
fun splitPaneDisplayText(
    title: String?,
    url: String?,
    mode: SplitPaneHeaderMode,
): String =
    when (mode) {
        SplitPaneHeaderMode.Tablet -> splitPaneDisplayHost(url)
        SplitPaneHeaderMode.Compact -> title?.trim()?.takeIf { it.isNotEmpty() } ?: url?.trim().orEmpty()
    }

/** [color] with its alpha channel scaled by [fraction], keeping its hue. */
fun withAlphaFraction(
    color: Int,
    fraction: Float,
): Int {
    val alpha = (((color ushr 24) and 0xFF) * fraction.coerceIn(0f, 1f)).roundToInt().coerceIn(0, 255)
    return (alpha shl 24) or (color and 0x00FFFFFF)
}

/** The softer colour of a split pane header's text: the header text tone at reduced alpha. */
fun splitPaneHeaderTextColor(color: Int): Int = withAlphaFraction(color, 0.78f)

/** The URL a pane's copy control copies: trimmed, or null when the tab has no URL. */
fun splitPaneCopyUrl(url: String?): String? = url?.trim()?.takeIf { it.isNotEmpty() }

/** A copy confirmation for the pane at [paneIndex] when it has a copyable URL. */
data class SplitCopyFeedback(
    val paneIndex: Int,
    val url: String,
)

/** The copy feedback event for [paneIndex], or null when [url] is blank. */
fun splitCopyFeedback(
    paneIndex: Int,
    url: String?,
): SplitCopyFeedback? = splitPaneCopyUrl(url)?.let { SplitCopyFeedback(paneIndex, it) }

/**
 * The header model for a pane tab with [title] and [url]. [closeLabel], [backLabel] and
 * [forwardLabel] are the plain TalkBack names ("Close tab", "Back", "Forward"); the
 * `*WithContext` functions add the pane's title or URL as context. [canGoBack] and [canGoForward]
 * come from the pane tab's history and only enable the buttons where they are shown (tablet).
 */
fun splitPaneHeaderModel(
    title: String?,
    url: String?,
    mode: SplitPaneHeaderMode,
    closeLabel: String,
    copyLabel: String,
    backLabel: String,
    forwardLabel: String,
    closeWithContext: (String) -> String,
    backWithContext: (String) -> String,
    forwardWithContext: (String) -> String,
    canGoBack: Boolean = false,
    canGoForward: Boolean = false,
): SplitPaneHeaderModel {
    val display = splitPaneDisplayText(title, url, mode)
    val copy = splitPaneCopyUrl(url)
    val tablet = mode == SplitPaneHeaderMode.Tablet
    val showClose = tablet
    val showBack = tablet
    val showForward = tablet
    val context = title?.trim()?.takeIf { it.isNotEmpty() } ?: copy
    return SplitPaneHeaderModel(
        displayText = display,
        copyUrl = copy,
        showClose = showClose,
        showBack = showBack,
        showForward = showForward,
        showCopy = true,
        canGoBack = showBack && canGoBack,
        canGoForward = showForward && canGoForward,
        closeDescription = if (showClose) (context?.let(closeWithContext) ?: closeLabel) else null,
        backDescription = if (showBack) (context?.let(backWithContext) ?: backLabel) else null,
        forwardDescription = if (showForward) (context?.let(forwardWithContext) ?: forwardLabel) else null,
        copyDescription = copyLabel,
        textDescription = if (tablet) copy ?: display else display,
    )
}

/** Where each control of a split pane header sits in its strip. */
data class SplitPaneHeaderPlacement(
    val back: SplitPaneBounds?,
    val forward: SplitPaneBounds?,
    val copy: SplitPaneBounds?,
    val label: SplitPaneBounds,
    val close: SplitPaneBounds?,
)

/**
 * Places a pane header's controls. On tablet the whole row `[Back][Forward][Copy] <domain>
 * [Close]` is centred as one group, truncating the domain at [labelNaturalWidth] when the pane
 * is narrow; on compact the copy button leads and the name takes the remaining width.
 */
fun splitPaneHeaderPlacement(
    width: Int,
    height: Int,
    mode: SplitPaneHeaderMode,
    labelNaturalWidth: Int,
    edgePad: Int,
    gap: Int,
    buttonWidth: Int = height,
): SplitPaneHeaderPlacement {
    val safeWidth = width.coerceAtLeast(0)
    val safeHeight = height.coerceAtLeast(0)
    val safeButtonWidth = buttonWidth.coerceAtLeast(0)
    val safeLabel = labelNaturalWidth.coerceAtLeast(0)
    if (safeWidth <= 0 || safeHeight <= 0) {
        return SplitPaneHeaderPlacement(
            back = null,
            forward = null,
            copy = SplitPaneBounds(0, 0, 0, 0),
            label = SplitPaneBounds(0, 0, 0, 0),
            close = null,
        )
    }
    return when (mode) {
        SplitPaneHeaderMode.Compact -> {
            val copy = SplitPaneBounds(0, 0, safeButtonWidth, safeHeight)
            val labelLeft = (safeButtonWidth + gap).coerceAtMost(safeWidth)
            val available = (safeWidth - labelLeft - edgePad).coerceAtLeast(0)
            val labelWidth = minOf(safeLabel, available)
            SplitPaneHeaderPlacement(
                back = null,
                forward = null,
                copy = copy,
                label = SplitPaneBounds(labelLeft, 0, labelWidth, safeHeight),
                close = null,
            )
        }
        SplitPaneHeaderMode.Tablet -> {
            val buttonsWidth = 4 * safeButtonWidth
            val maxLabel = (safeWidth - buttonsWidth - 2 * gap - 2 * edgePad).coerceAtLeast(0)
            val labelWidth = minOf(safeLabel, maxLabel)
            val labelGaps = if (labelWidth > 0) 2 * gap else 0
            val total = buttonsWidth + labelGaps + labelWidth
            var x = maxOf(edgePad, (safeWidth - total) / 2)
            val back = SplitPaneBounds(x, 0, safeButtonWidth, safeHeight)
            x += safeButtonWidth
            val forward = SplitPaneBounds(x, 0, safeButtonWidth, safeHeight)
            x += safeButtonWidth
            val copy = SplitPaneBounds(x, 0, safeButtonWidth, safeHeight)
            x += safeButtonWidth
            if (labelWidth > 0) x += gap
            val label = SplitPaneBounds(x, 0, labelWidth, safeHeight)
            x += labelWidth
            if (labelWidth > 0) x += gap
            val close = SplitPaneBounds(x, 0, safeButtonWidth, safeHeight)
            SplitPaneHeaderPlacement(
                back = back,
                forward = forward,
                copy = copy,
                label = label,
                close = close,
            )
        }
    }
}

/** A rectangle in the browser layout's pixel coordinates. */
data class SplitPaneBounds(
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int,
)

/** The pixel geometry of the two pane cards, their headers and pages, and the gutter between them. */
data class SplitPaneLayout(
    val mainCard: SplitPaneBounds,
    val mainHeader: SplitPaneBounds,
    val mainPage: SplitPaneBounds,
    val gutter: SplitPaneBounds,
    val paneCard: SplitPaneBounds,
    val paneHeader: SplitPaneBounds,
    val panePage: SplitPaneBounds,
)

/**
 * Lays out the main card (left) and pane card (right) inside the area, each with a header strip of
 * [headerHeight] above its page, [gutterWidth] between the cards. Returns null when there's no room.
 */
fun splitPaneLayout(
    areaLeft: Int,
    areaTop: Int,
    areaWidth: Int,
    areaHeight: Int,
    ratio: Float,
    gutterWidth: Int,
    headerHeight: Int,
): SplitPaneLayout? {
    if (areaWidth <= gutterWidth || areaHeight <= headerHeight) return null
    if (areaWidth <= 0 || areaHeight <= 0 || gutterWidth < 0 || headerHeight < 0) return null
    // The Stage C legacy contract rejects degenerate ratios (0, 1, non-finite) rather than
    // equalising them, and rejects a ratio whose rounded pane width collapses to zero.
    if (!ratio.isFinite() || ratio <= 0f || ratio >= 1f) return null
    val usable = areaWidth - gutterWidth
    val mainWidth = (usable * ratio).roundToInt()
    if (mainWidth <= 0 || usable - mainWidth <= 0) return null
    val layout =
        splitLayout(
            orientation = SplitOrientation.Horizontal,
            areaLeft = areaLeft,
            areaTop = areaTop,
            areaWidth = areaWidth,
            areaHeight = areaHeight,
            ratios = listOf(ratio),
            gutterWidth = gutterWidth,
            headerHeight = headerHeight,
        ) ?: return null
    val main = layout.panes[0]
    val pane = layout.panes[1]
    return SplitPaneLayout(
        mainCard = main.card,
        mainHeader = main.header,
        mainPage = main.page,
        gutter = layout.gutters[0],
        paneCard = pane.card,
        paneHeader = pane.header,
        panePage = pane.page,
    )
}
