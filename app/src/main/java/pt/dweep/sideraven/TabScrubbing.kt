/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

/** Width of the visible scrub pill inset on the Tab List's inner edge (ticket 37). */
const val SCRUB_HANDLE_WIDTH_DP = 5f

/** Height of the visible scrub pill. */
const val SCRUB_HANDLE_HEIGHT_DP = 32f

/** Distance between the scrub pill and the Tab List's inner edge. */
const val SCRUB_HANDLE_INSET_DP = 4f

/** Width of the pill's invisible touch target, extending inward from the inner edge. */
const val SCRUB_HANDLE_TOUCH_WIDTH_DP = 56f

/** Height of the pill's invisible touch target. */
const val SCRUB_HANDLE_TOUCH_HEIGHT_DP = 96f

/** Extra margin around the touch target where a tab's long-press menu and drag stay off. */
const val SCRUB_HANDLE_BLOCK_PAD_DP = 12f

/** Where along the Tab List the pill sits: lower half, for thumb reach. */
const val SCRUB_HANDLE_CENTER_FRACTION = 0.72f

/** How long the pill must be pressed before scrubbing arms. */
const val SCRUB_HOLD_MS = 250L

/** Gap between the edge and its favicon/title bubble. */
const val SCRUB_BUBBLE_GAP_DP = 8f

/** Widest the scrubbing bubble grows before the tab title ellipsises. */
const val SCRUB_BUBBLE_MAX_WIDTH_DP = 200f

/** One visible LazyColumn item span, for estimating the Tab List's scroll range. */
data class ScrubItemSpan(
    val index: Int,
    val offset: Float,
    val size: Float,
)

/** One visible tab row, in Tab List viewport pixels. */
data class ScrubTabSpan(
    val tabId: String,
    val offset: Float,
    val size: Float,
)

/** The fraction of the viewport under [fingerY], clamped to 0..1. */
fun scrubFraction(
    fingerY: Float,
    viewportHeight: Float,
): Float = if (viewportHeight <= 0f) 0f else (fingerY / viewportHeight).coerceIn(0f, 1f)

/**
 * Finger travel along the strip mapped to the list's scroll range: moving [dy] pixels over a
 * [viewportHeightPx] viewport moves the list by the same fraction of [maxScrollPx]. Positive
 * finger movement scrubs toward the list's end.
 */
fun scrubScrollDelta(
    dy: Float,
    viewportHeightPx: Float,
    maxScrollPx: Float,
): Float =
    if (viewportHeightPx <= 0f || maxScrollPx <= 0f) {
        0f
    } else {
        (dy / viewportHeightPx) * maxScrollPx
    }

/**
 * Estimates how far the LazyColumn can scroll from its visible item spans: average visible
 * item step times the total item count, minus the viewport. Returns 0 when everything fits.
 */
fun scrubMaxScroll(
    viewportHeightPx: Float,
    totalItemsCount: Int,
    visible: List<ScrubItemSpan>,
): Float {
    if (viewportHeightPx <= 0f || totalItemsCount <= 0 || visible.isEmpty()) return 0f
    val sorted = visible.sortedBy { it.index }
    val first = sorted.first()
    val last = sorted.last()
    val spanItems = (last.index - first.index + 1).coerceAtLeast(1)
    val spanHeight = (last.offset + last.size - first.offset).coerceAtLeast(0f)
    val averageStep = spanHeight / spanItems
    if (averageStep <= 0f) return 0f
    val contentHeight = averageStep * totalItemsCount
    return (contentHeight - viewportHeightPx).coerceAtLeast(0f)
}

/**
 * The tab row under [fingerY] in the Tab List viewport. A finger in the thin gap between two rows
 * snaps to the nearest row; beyond [snapPx] of any row (e.g. blank space below a short list) it is
 * null.
 */
fun scrubTabAt(
    tabs: List<ScrubTabSpan>,
    fingerY: Float,
    snapPx: Float = 16f,
): String? {
    val hit = tabs.firstOrNull { fingerY >= it.offset && fingerY < it.offset + it.size }
    if (hit != null) return hit.tabId
    val nearest =
        tabs.minByOrNull { span ->
            val center = span.offset + span.size / 2f
            kotlin.math.abs(center - fingerY)
        } ?: return null
    val distance =
        when {
            fingerY < nearest.offset -> nearest.offset - fingerY
            fingerY >= nearest.offset + nearest.size -> fingerY - (nearest.offset + nearest.size)
            else -> 0f
        }
    return nearest.tabId.takeIf { distance <= snapPx }
}

/** A rectangle in Tab List viewport pixels. */
data class ScrubRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    fun contains(x: Float, y: Float): Boolean = x >= left && x <= right && y >= top && y <= bottom
}

/**
 * The vertical centre of the scrub pill: 72% of the viewport height (lower half, thumb reach),
 * pulled up when the overlaid buttons row would cover its touch target.
 */
fun scrubHandleCenterY(
    viewportHeight: Float,
    bottomInset: Float,
    touchHeight: Float,
): Float {
    if (viewportHeight <= 0f) return 0f
    val half = touchHeight / 2f
    val minCenter = half.coerceAtMost(viewportHeight / 2f)
    val maxCenter = (viewportHeight - bottomInset.coerceAtLeast(0f) - half).coerceAtLeast(minCenter)
    return (viewportHeight * SCRUB_HANDLE_CENTER_FRACTION).coerceIn(minCenter, maxCenter)
}

/** X of the visible pill: inset from the Tab List's inner edge (right docked left, left docked right). */
fun scrubHandlePillX(
    viewportWidth: Float,
    pillWidth: Float,
    inset: Float,
    dir: Float,
): Float = if (dir < 0f) inset.coerceAtLeast(0f) else (viewportWidth - inset - pillWidth).coerceAtLeast(0f)

/** Top of the visible pill. */
fun scrubHandlePillY(
    viewportHeight: Float,
    bottomInset: Float,
    touchHeight: Float,
    pillHeight: Float,
): Float = scrubHandleCenterY(viewportHeight, bottomInset, touchHeight) - pillHeight / 2f

/** The pill's generous invisible touch target, flush with the inner edge and above the buttons row. */
fun scrubHandleTouchRect(
    viewportWidth: Float,
    viewportHeight: Float,
    bottomInset: Float,
    dir: Float,
    touchWidth: Float,
    touchHeight: Float,
): ScrubRect {
    val centerY = scrubHandleCenterY(viewportHeight, bottomInset, touchHeight)
    val top = (centerY - touchHeight / 2f).coerceAtLeast(0f)
    val rowTop = (viewportHeight - bottomInset.coerceAtLeast(0f)).coerceAtLeast(top)
    val bottom = (centerY + touchHeight / 2f).coerceAtMost(rowTop)
    val left: Float
    val right: Float
    if (dir < 0f) {
        left = 0f
        right = touchWidth.coerceAtMost(viewportWidth.coerceAtLeast(0f))
    } else {
        right = viewportWidth
        left = (viewportWidth - touchWidth).coerceAtLeast(0f)
    }
    return ScrubRect(left, top, right, bottom)
}

/** Whether a pointer down at ([x], [y]) lands on the scrub pill's touch target. */
fun scrubHandleHit(
    viewportWidth: Float,
    viewportHeight: Float,
    bottomInset: Float,
    dir: Float,
    touchWidth: Float,
    touchHeight: Float,
    x: Float,
    y: Float,
): Boolean =
    scrubHandleTouchRect(viewportWidth, viewportHeight, bottomInset, dir, touchWidth, touchHeight)
        .contains(x, y)

/**
 * Whether a press at ([x], [y]) sits close enough to the scrub pill that the Tab List must not
 * start a tab's long-press menu or Tab Drag. Taps, swipe to close and list scrolling still pass
 * through; only the row press-and-drag recognizer reads this.
 */
fun scrubHandleBlocksLongPress(
    viewportWidth: Float,
    viewportHeight: Float,
    bottomInset: Float,
    dir: Float,
    touchWidth: Float,
    touchHeight: Float,
    pad: Float,
    x: Float,
    y: Float,
): Boolean =
    scrubHandleHit(
        viewportWidth = viewportWidth,
        viewportHeight = viewportHeight,
        bottomInset = bottomInset,
        dir = dir,
        touchWidth = touchWidth + pad * 2f,
        touchHeight = touchHeight + pad * 2f,
        x = x,
        y = y,
    )

/** Whether a press has been held long enough to arm scrubbing without moving past the touch slop. */
fun scrubHoldArmed(
    heldMs: Long,
    travelPx: Float,
    touchSlopPx: Float,
): Boolean = heldMs >= SCRUB_HOLD_MS && travelPx <= touchSlopPx

/** Whether the scrub pill shows: scrubbing enabled and the Tab List can actually scroll. */
fun scrubHandleVisible(
    enabled: Boolean,
    canScroll: Boolean,
): Boolean = enabled && canScroll

/** Top of the bubble so it stays vertically beside the finger and inside the viewport. */
fun scrubBubbleTop(
    fingerY: Float,
    bubbleHeight: Float,
    viewportHeight: Float,
): Float =
    (fingerY - bubbleHeight / 2f).coerceIn(0f, (viewportHeight - bubbleHeight).coerceAtLeast(0f))

/** X of the bubble beside the edge, inside the viewport. */
fun scrubBubbleX(
    viewportWidth: Float,
    stripWidth: Float,
    bubbleWidth: Float,
    dir: Float,
    gap: Float,
): Float {
    val raw = if (dir < 0f) stripWidth + gap else viewportWidth - stripWidth - gap - bubbleWidth
    return raw.coerceIn(0f, (viewportWidth - bubbleWidth).coerceAtLeast(0f))
}

/** The address shown in the scrubbing bubble: the host without "www.", or the URL for non-web pages. */
fun scrubTabDomain(url: String): String {
    val uri = runCatching { java.net.URI(url) }.getOrNull()
    val scheme = uri?.scheme?.lowercase()
    val web = scheme == "http" || scheme == "https"
    return if (web) uri.host?.removePrefix("www.").orEmpty().ifBlank { url } else url
}

private val scrubTitleWhitespace = Regex("\\s+")

/**
 * The title shown in the scrubbing bubble: the tab title with whitespace trimmed and collapsed to
 * single spaces. Falls back to [scrubTabDomain] when the title is blank or `about:blank`.
 */
fun scrubTabTitle(
    title: String,
    url: String,
): String {
    val cleaned = title.trim().replace(scrubTitleWhitespace, " ")
    return if (cleaned.isBlank() || cleaned.equals("about:blank", ignoreCase = true)) scrubTabDomain(url) else cleaned
}

/** Whether [fingerY] moved between two different tab rows; used to gate the soft tick. */
fun scrubTabChanged(
    previousId: String?,
    currentId: String?,
): Boolean = previousId != null && currentId != null && previousId != currentId

/** Bubble opacity: shown only while scrubbing over a tab. */
fun scrubBubbleVisible(
    scrubbing: Boolean,
    tabId: String?,
): Boolean = scrubbing && tabId != null
