/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import kotlin.math.roundToInt
import mozilla.components.ui.icons.R as iconsR
import org.mozilla.fenix.R

/** Sideraven menu tokens for the Add pane picker, matching the planned menu redesign values. */
object SplitAddPanePickerTokens {
    const val PanelCornerDp = 20f
    const val PanelStrokeDp = 1f
    const val PanelPaddingDp = 6f
    const val PanelElevationDp = 7f
    const val PanelMaxWidthDp = 280f
    const val ListMaxHeightDp = 300f
    const val TitleSp = 13f
    const val RowHeightDp = 48f
    const val RowCornerDp = 14f
    const val RowHorizontalPaddingDp = 12f
    const val LeadingIconDp = 20f
    const val LeadingGapDp = 12f
    const val TextSp = 15f
    const val PressedAlpha = 0.12f
}

/**
 * The Add pane picker panel: a Sideraven-style surface with a small plain "Add pane" header and a
 * scrollable list of Sidebar-like tab rows (favicon, single-line ellipsized title, pressed fill,
 * selectable TalkBack node). When there are no candidates the plain no-candidate message sits in
 * the panel instead of a stock dialog.
 */
class SplitAddPanePickerView(
    context: Context,
    colors: SideravenChromeColors,
    rows: List<SplitAddPaneRow>,
    onSelect: (SplitAddPaneRow) -> Unit,
) : LinearLayout(context) {
    private val density = resources.displayMetrics.density
    private val rowViews = mutableListOf<View>()
    private val rowViewByTabId = mutableMapOf<String, View>()

    internal val titleView: TextView
    internal val scrollView: ScrollView?
    internal val emptyView: TextView?

    init {
        orientation = VERTICAL
        val padding = (SplitAddPanePickerTokens.PanelPaddingDp * density).roundToInt()
        setPadding(padding, padding, padding, padding)
        background =
            GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = SplitAddPanePickerTokens.PanelCornerDp * density
                setColor(colors.headerBackground)
                setStroke(
                    (SplitAddPanePickerTokens.PanelStrokeDp * density).roundToInt().coerceAtLeast(1),
                    colors.outline,
                )
            }
        elevation = SplitAddPanePickerTokens.PanelElevationDp * density
        clipToOutline = true
        titleView =
            TextView(context).apply {
                text = context.getString(R.string.sideraven_split_add_pane)
                includeFontPadding = false
                setTextSize(TypedValue.COMPLEX_UNIT_SP, SplitAddPanePickerTokens.TitleSp)
                setTextColor(splitPaneHeaderTextColor(colors.headerText))
                gravity = Gravity.CENTER_VERTICAL
                val hPad = (SplitAddPanePickerTokens.RowHorizontalPaddingDp * density).roundToInt()
                val vPad = (6f * density).roundToInt()
                setPadding(hPad, vPad, hPad, vPad)
                importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
            }
        addView(titleView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        if (rows.isEmpty()) {
            scrollView = null
            val message =
                TextView(context).apply {
                    text = context.getString(R.string.sideraven_split_no_other_tabs)
                    includeFontPadding = false
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, SplitAddPanePickerTokens.TextSp)
                    setTextColor(splitPaneHeaderTextColor(colors.headerText))
                    val hPad = (SplitAddPanePickerTokens.RowHorizontalPaddingDp * density).roundToInt()
                    val vPad = (8f * density).roundToInt()
                    setPadding(hPad, vPad, hPad, vPad)
                }
            emptyView = message
            addView(message, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        } else {
            emptyView = null
            val maxListHeight = (SplitAddPanePickerTokens.ListMaxHeightDp * density).roundToInt()
            val scroll = BoundedScrollView(context, maxListHeight).apply { isVerticalScrollBarEnabled = false }
            val list = LinearLayout(context).apply { orientation = VERTICAL }
            rows.forEach { row ->
                val rowView = buildRow(context, colors, row, onSelect)
                rowViews += rowView
                list.addView(
                    rowView,
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        (SplitAddPanePickerTokens.RowHeightDp * density).roundToInt(),
                    ),
                )
            }
            scroll.addView(
                list,
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
            )
            scrollView = scroll
            addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
    }

    internal fun rowCount(): Int = rowViews.size

    internal fun rowAt(index: Int): View = rowViews[index]

    /** Binds a stored favicon that resolved after the row was built; false when the row is gone. */
    internal fun bindRowIcon(
        tabId: String,
        icon: Bitmap,
    ): Boolean {
        val row = rowViewByTabId[tabId] as? ViewGroup ?: return false
        val iconView = row.getChildAt(0) as? ImageView ?: return false
        iconView.setRowIcon(icon)
        return true
    }

    private fun ImageView.setRowIcon(icon: Bitmap) {
        setImageBitmap(icon)
        imageTintList = null
        setPadding(0, 0, 0, 0)
        clipToOutline = true
        outlineProvider =
            object : ViewOutlineProvider() {
                override fun getOutline(
                    view: View,
                    outline: Outline,
                ) {
                    val radius = 4f * density
                    outline.setRoundRect(0, 0, view.width, view.height, radius)
                }
            }
    }

    private fun buildRow(
        context: Context,
        colors: SideravenChromeColors,
        row: SplitAddPaneRow,
        onSelect: (SplitAddPaneRow) -> Unit,
    ): View {
        val hPad = (SplitAddPanePickerTokens.RowHorizontalPaddingDp * density).roundToInt()
        val iconSize = (SplitAddPanePickerTokens.LeadingIconDp * density).roundToInt()
        val iconGap = (SplitAddPanePickerTokens.LeadingGapDp * density).roundToInt()
        val icon =
            ImageView(context).apply {
                importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
                scaleType = ImageView.ScaleType.CENTER_CROP
                if (row.icon != null) {
                    setRowIcon(row.icon)
                } else {
                    setImageResource(iconsR.drawable.mozac_ic_globe_24)
                    imageTintList = ColorStateList.valueOf(withAlphaFraction(colors.headerText, 0.65f))
                    setPadding((2f * density).roundToInt(), (2f * density).roundToInt(), (2f * density).roundToInt(), (2f * density).roundToInt())
                }
            }
        val title =
            TextView(context).apply {
                text = row.title
                maxLines = 1
                setSingleLine(true)
                ellipsize = android.text.TextUtils.TruncateAt.END
                includeFontPadding = false
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, SplitAddPanePickerTokens.TextSp)
                setTextColor(colors.headerText)
                importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
                isFocusable = false
            }
        val rowView =
            LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(hPad, 0, hPad, 0)
                isClickable = true
                isFocusable = true
                importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
                contentDescription = row.description
                tag = row.tabId
                background = rowBackground(colors)
                ViewCompat.setAccessibilityDelegate(this, rowAccessibilityDelegate(context))
                setOnClickListener { onSelect(row) }
                addView(
                    icon,
                    LinearLayout.LayoutParams(iconSize, iconSize).apply { marginEnd = iconGap },
                )
                addView(
                    title,
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
                )
            }
        rowViewByTabId[row.tabId] = rowView
        return rowView
    }

    private fun rowBackground(colors: SideravenChromeColors): StateListDrawable {
        val pressed =
            GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = SplitAddPanePickerTokens.RowCornerDp * density
                setColor(withAlphaFraction(colors.headerText, SplitAddPanePickerTokens.PressedAlpha))
            }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), pressed)
            addState(intArrayOf(), ColorDrawable(Color.TRANSPARENT))
        }
    }

    private fun rowAccessibilityDelegate(context: Context): AccessibilityDelegateCompat =
        object : AccessibilityDelegateCompat() {
            override fun onInitializeAccessibilityNodeInfo(
                host: View,
                info: AccessibilityNodeInfoCompat,
            ) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.extras.putCharSequence(
                    "AccessibilityNodeInfo.roleDescription",
                    context.getString(R.string.sideraven_split_pane_target_role),
                )
            }
        }
}

/** A vertical ScrollView that wraps its content up to [maxHeightPx], then scrolls. */
private class BoundedScrollView(
    context: Context,
    private val maxHeightPx: Int,
) : ScrollView(context) {
    override fun onMeasure(
        widthMeasureSpec: Int,
        heightMeasureSpec: Int,
    ) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        if (measuredHeight > maxHeightPx) {
            setMeasuredDimension(measuredWidth, maxHeightPx)
        }
    }
}

/** The picker panel width for a visible window [frameWidth], keeping [marginPx] on each side. */
internal fun splitAddPanePanelWidth(
    frameWidth: Int,
    maxWidthPx: Int,
    marginPx: Int,
): Int = minOf(maxWidthPx, (frameWidth - 2 * marginPx).coerceAtLeast(1))

/** Where the picker panel sits in screen pixels. */
internal data class SplitAddPanePlacement(
    val x: Int,
    val y: Int,
)

/**
 * Positions the picker beside [anchorLeft]/[anchorTop], clamped inside the window visible frame
 * [frameLeft]..[frameRight] / [frameTop]..[frameBottom] so multi-window keeps it on screen.
 */
internal fun splitAddPanePlacement(
    anchorLeft: Int,
    anchorTop: Int,
    anchorWidth: Int,
    anchorHeight: Int,
    panelWidth: Int,
    panelHeight: Int,
    frameLeft: Int,
    frameTop: Int,
    frameRight: Int,
    frameBottom: Int,
    marginPx: Int,
    gapPx: Int,
): SplitAddPanePlacement {
    val minX = frameLeft + marginPx
    val maxX = (frameRight - panelWidth - marginPx).coerceAtLeast(minX)
    val x = (anchorLeft + anchorWidth / 2 - panelWidth / 2).coerceIn(minX, maxX)
    val minY = frameTop + marginPx
    val maxY = (frameBottom - panelHeight - marginPx).coerceAtLeast(minY)
    val below = anchorTop + anchorHeight + gapPx
    val above = anchorTop - gapPx - panelHeight
    val y =
        when {
            below + panelHeight <= frameBottom - marginPx -> below
            above >= minY -> above
            else -> maxY
        }.coerceIn(minY, maxY)
    return SplitAddPanePlacement(x = x, y = y)
}

/**
 * A compact Sideraven-style popup panel anchored to the divider handle. Selecting a row reports it
 * and dismisses; outside taps, Back and explicit [dismiss] close it.
 */
class SplitAddPanePickerPopup(
    private val context: Context,
    colors: SideravenChromeColors,
    rows: List<SplitAddPaneRow>,
    onSelect: (SplitAddPaneRow) -> Unit,
) {
    private val density = context.resources.displayMetrics.density
    private val panelMarginPx = (12f * density).roundToInt()
    private val positionMarginPx = (8f * density).roundToInt()
    private val gapPx = (8f * density).roundToInt()
    private val maxWidthPx = (SplitAddPanePickerTokens.PanelMaxWidthDp * density).roundToInt()
    private val popup = PopupWindow(context)
    internal val pickerView: SplitAddPanePickerView
    var onDismiss: (() -> Unit)? = null

    init {
        val screenWidth = context.resources.displayMetrics.widthPixels
        val panelWidth = splitAddPanePanelWidth(screenWidth, maxWidthPx, panelMarginPx)
        pickerView =
            SplitAddPanePickerView(context, colors, rows) { row ->
                onSelect(row)
                dismiss()
            }.apply {
                layoutParams = ViewGroup.LayoutParams(panelWidth, ViewGroup.LayoutParams.WRAP_CONTENT)
                minimumWidth = panelWidth
                isFocusableInTouchMode = true
                setOnKeyListener { _, keyCode, event ->
                    if (keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                        dismiss()
                        true
                    } else {
                        false
                    }
                }
            }
        popup.contentView = pickerView
        popup.width = panelWidth
        popup.height = ViewGroup.LayoutParams.WRAP_CONTENT
        popup.isFocusable = true
        popup.isTouchable = true
        popup.isOutsideTouchable = true
        popup.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        popup.elevation = SplitAddPanePickerTokens.PanelElevationDp * density
        popup.setOnDismissListener { onDismiss?.invoke() }
    }

    fun show(anchor: View) {
        val metrics = context.resources.displayMetrics
        val frame = Rect()
        anchor.getWindowVisibleDisplayFrame(frame)
        val frameLeft: Int
        val frameTop: Int
        val frameRight: Int
        val frameBottom: Int
        if (frame.width() > 0 && frame.height() > 0) {
            frameLeft = frame.left
            frameTop = frame.top
            frameRight = frame.right
            frameBottom = frame.bottom
        } else {
            frameLeft = 0
            frameTop = 0
            frameRight = metrics.widthPixels
            frameBottom = metrics.heightPixels
        }
        val panelWidth = splitAddPanePanelWidth(frameRight - frameLeft, maxWidthPx, panelMarginPx)
        val content = pickerView
        val params = content.layoutParams
        if (params.width != panelWidth) {
            params.width = panelWidth
            content.layoutParams = params
        }
        content.minimumWidth = panelWidth
        popup.width = panelWidth
        content.measure(
            View.MeasureSpec.makeMeasureSpec(panelWidth, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        val panelHeight = content.measuredHeight
        val location = IntArray(2)
        anchor.getLocationOnScreen(location)
        val placement =
            splitAddPanePlacement(
                anchorLeft = location[0],
                anchorTop = location[1],
                anchorWidth = anchor.width,
                anchorHeight = anchor.height,
                panelWidth = panelWidth,
                panelHeight = panelHeight,
                frameLeft = frameLeft,
                frameTop = frameTop,
                frameRight = frameRight,
                frameBottom = frameBottom,
                marginPx = positionMarginPx,
                gapPx = gapPx,
            )
        popup.showAtLocation(anchor, Gravity.NO_GRAVITY, placement.x, placement.y)
    }

    /** Binds a stored favicon that resolved asynchronously to its row's image view. */
    internal fun bindRowIcon(
        tabId: String,
        icon: Bitmap,
    ): Boolean = pickerView.bindRowIcon(tabId, icon)

    fun isShowing(): Boolean = popup.isShowing

    fun dismiss() {
        if (popup.isShowing) popup.dismiss() else onDismiss?.invoke()
    }
}
