/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat
import kotlin.math.roundToInt
import org.mozilla.fenix.R
import mozilla.components.ui.icons.R as iconsR

/**
 * The header of one split pane card (Stage C), as Android views: on tablet the centred group
 * `[Back][Forward][Copy] <domain> [Close]` with the pane tab's domain; on compact (phone) a copy
 * button and the tab's truncated name, with no close or back/forward. Tapping the empty header area
 * focuses the pane on tablet and copies the link on compact. The controller binds the current tab,
 * history flags and colours; this view only draws them.
 */
class SplitPaneHeaderView(
    context: Context,
    initialMode: SplitPaneHeaderMode = SplitPaneHeaderMode.Tablet,
) : ViewGroup(context) {
    var mode: SplitPaneHeaderMode = initialMode
        private set

    var onFocus: (() -> Unit)? = null
    var onClose: (() -> Unit)? = null
    var onBack: (() -> Unit)? = null
    var onForward: (() -> Unit)? = null
    var onCopy: ((String) -> Unit)? = null
    var onSnapTarget: ((SplitSnapZone) -> Unit)? = null

    private var model: SplitPaneHeaderModel? = null
    private var lastTitle: String? = null
    private var lastUrl: String? = null
    private var lastCanGoBack = false
    private var lastCanGoForward = false
    private var labelNaturalWidth = 0
    private val handler = Handler(Looper.getMainLooper())
    private var resetCopied: Runnable? = null

    private val closeButton: ImageButton =
        headerButton(iconsR.drawable.mozac_ic_cross_24) { onClose?.invoke() }

    private val backButton: ImageButton =
        headerButton(iconsR.drawable.mozac_ic_back_24) { onBack?.invoke() }

    private val forwardButton: ImageButton =
        headerButton(iconsR.drawable.mozac_ic_forward_24) { onForward?.invoke() }

    private val copyButton: ImageButton =
        headerButton(iconsR.drawable.mozac_ic_copy_24) { copyCurrent() }

    private val buttons: List<ImageButton> = listOf(closeButton, backButton, forwardButton, copyButton)

    private val label: TextView =
        TextView(context).apply {
            maxLines = 1
            setSingleLine(true)
            ellipsize = android.text.TextUtils.TruncateAt.END
            includeFontPadding = false
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER_VERTICAL
            isClickable = false
            isFocusable = false
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        }

    private val snapAccessibilityDelegate =
        object : AccessibilityDelegateCompat() {
            override fun onInitializeAccessibilityNodeInfo(
                host: View,
                info: AccessibilityNodeInfoCompat,
            ) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.addAction(
                    AccessibilityActionCompat(
                        R.id.sideraven_split_snap_left,
                        context.getString(R.string.sideraven_split_snap_left),
                    ),
                )
                info.addAction(
                    AccessibilityActionCompat(
                        R.id.sideraven_split_snap_right,
                        context.getString(R.string.sideraven_split_snap_right),
                    ),
                )
                info.addAction(
                    AccessibilityActionCompat(
                        R.id.sideraven_split_snap_top,
                        context.getString(R.string.sideraven_split_snap_top),
                    ),
                )
                info.addAction(
                    AccessibilityActionCompat(
                        R.id.sideraven_split_snap_bottom,
                        context.getString(R.string.sideraven_split_snap_bottom),
                    ),
                )
                info.addAction(
                    AccessibilityActionCompat(
                        R.id.sideraven_split_snap_center,
                        context.getString(R.string.sideraven_split_snap_center),
                    ),
                )
                if (mode == SplitPaneHeaderMode.Tablet) {
                    info.addAction(
                        AccessibilityActionCompat(
                            R.id.sideraven_split_header_focus,
                            context.getString(R.string.sideraven_split_focus_pane),
                        ),
                    )
                } else {
                    info.addAction(
                        AccessibilityActionCompat(
                            R.id.sideraven_split_header_copy,
                            context.getString(R.string.sideraven_copy_link),
                        ),
                    )
                }
            }

            override fun performAccessibilityAction(
                host: View,
                action: Int,
                args: Bundle?,
            ): Boolean =
                when (action) {
                    R.id.sideraven_split_snap_left -> {
                        onSnapTarget?.invoke(SplitSnapZone.Left)
                        true
                    }
                    R.id.sideraven_split_snap_right -> {
                        onSnapTarget?.invoke(SplitSnapZone.Right)
                        true
                    }
                    R.id.sideraven_split_snap_top -> {
                        onSnapTarget?.invoke(SplitSnapZone.Top)
                        true
                    }
                    R.id.sideraven_split_snap_bottom -> {
                        onSnapTarget?.invoke(SplitSnapZone.Bottom)
                        true
                    }
                    R.id.sideraven_split_snap_center -> {
                        onSnapTarget?.invoke(SplitSnapZone.Center)
                        true
                    }
                    R.id.sideraven_split_header_focus -> {
                        onFocus?.invoke()
                        true
                    }
                    R.id.sideraven_split_header_copy -> {
                        copyCurrent()
                        true
                    }
                    else -> super.performAccessibilityAction(host, action, args)
                }
        }

    init {
        // The header itself takes the focus/copy tap but is not a TalkBack node; its buttons and
        // URL text stay separate, labelled nodes.
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        isClickable = true
        setOnClickListener { handleHeaderTap() }
        addView(closeButton)
        addView(backButton)
        addView(forwardButton)
        addView(copyButton)
        addView(label)
        ViewCompat.setAccessibilityDelegate(label, snapAccessibilityDelegate)
        applyModeTextStyle()
        applyButtonPadding()
    }

    /** Binds the pane tab's [title], [url] and history flags, updating the text and TalkBack labels. */
    fun update(
        title: String?,
        url: String?,
        canGoBack: Boolean = false,
        canGoForward: Boolean = false,
    ) {
        lastTitle = title
        lastUrl = url
        lastCanGoBack = canGoBack
        lastCanGoForward = canGoForward
        val header =
            splitPaneHeaderModel(
                title = title,
                url = url,
                mode = mode,
                closeLabel = context.getString(R.string.sideraven_close_tab),
                copyLabel = context.getString(R.string.sideraven_copy_link),
                backLabel = context.getString(R.string.sideraven_address_back),
                forwardLabel = context.getString(R.string.sideraven_address_forward),
                closeWithContext = { context.getString(R.string.sideraven_close_tab_of, it) },
                backWithContext = { context.getString(R.string.sideraven_address_back_of, it) },
                forwardWithContext = { context.getString(R.string.sideraven_address_forward_of, it) },
                canGoBack = canGoBack,
                canGoForward = canGoForward,
            )
        resetCopied?.let(handler::removeCallbacks)
        resetCopied = null
        model = header
        label.text = header.displayText
        label.contentDescription = header.textDescription.takeIf { it.isNotEmpty() }
        closeButton.visibility = if (header.showClose) VISIBLE else GONE
        closeButton.contentDescription = header.closeDescription
        backButton.visibility = if (header.showBack) VISIBLE else GONE
        backButton.contentDescription = header.backDescription
        backButton.isEnabled = header.canGoBack
        forwardButton.visibility = if (header.showForward) VISIBLE else GONE
        forwardButton.contentDescription = header.forwardDescription
        forwardButton.isEnabled = header.canGoForward
        copyButton.visibility = if (header.showCopy) VISIBLE else GONE
        copyButton.contentDescription = header.copyDescription
        copyButton.isEnabled = header.copyUrl != null
        requestLayout()
    }

    /** Switches between the tablet and compact header presentations. */
    fun setMode(newMode: SplitPaneHeaderMode) {
        if (mode == newMode) return
        mode = newMode
        applyModeTextStyle()
        applyButtonPadding()
        update(lastTitle, lastUrl, lastCanGoBack, lastCanGoForward)
    }

    /** Applies the app's chrome colours and the pane card's corner radius. */
    fun style(
        colors: SideravenChromeColors,
        radiusPx: Float,
    ) {
        background =
            GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(colors.headerBackground)
                cornerRadii = floatArrayOf(radiusPx, radiusPx, radiusPx, radiusPx, 0f, 0f, 0f, 0f)
            }
        label.setTextColor(splitPaneHeaderTextColor(colors.headerText))
        val tint = headerButtonTint(colors.headerText)
        buttons.forEach { it.imageTintList = tint }
    }

    private fun headerButton(
        iconRes: Int,
        onClick: () -> Unit,
    ): ImageButton =
        ImageButton(context).apply {
            setImageResource(iconRes)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(0, 0, 0, 0)
            background = themedSelectableBackground(context)
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }

    private fun applyModeTextStyle() {
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, if (mode == SplitPaneHeaderMode.Tablet) 14f else 12f)
    }

    private fun applyButtonPadding() {
        val density = resources.displayMetrics.density
        val heightPx = (splitPaneHeaderHeightDp(mode) * density).roundToInt()
        val iconPx = ((if (mode == SplitPaneHeaderMode.Tablet) 18f else 16f) * density).roundToInt()
        val padding = ((heightPx - iconPx) / 2).coerceAtLeast(0)
        buttons.forEach { it.setPadding(padding, padding, padding, padding) }
    }

    private fun handleHeaderTap() {
        when (mode) {
            SplitPaneHeaderMode.Tablet -> onFocus?.invoke()
            SplitPaneHeaderMode.Compact -> copyCurrent()
        }
    }

    private fun copyCurrent() {
        model?.copyUrl?.let { url ->
            onCopy?.invoke(url)
            showCopiedFeedback()
        }
    }

    /** Briefly confirms the copy on the pane it came from, then restores its title/domain. */
    private fun showCopiedFeedback() {
        resetCopied?.let(handler::removeCallbacks)
        val text = context.getString(R.string.sideraven_link_copied)
        label.text = text
        label.contentDescription = text
        val restore =
            Runnable {
                resetCopied = null
                label.text = model?.displayText.orEmpty()
                label.contentDescription = model?.textDescription?.takeIf { it.isNotEmpty() }
            }
        resetCopied = restore
        handler.postDelayed(restore, COPY_FEEDBACK_MS)
    }

    override fun onDetachedFromWindow() {
        resetCopied?.let(handler::removeCallbacks)
        resetCopied = null
        super.onDetachedFromWindow()
    }

    override fun generateDefaultLayoutParams(): LayoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)

    override fun onMeasure(
        widthMeasureSpec: Int,
        heightMeasureSpec: Int,
    ) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val density = resources.displayMetrics.density
        val wantedHeight = (splitPaneHeaderHeightDp(mode) * density).roundToInt()
        val height = resolveSize(wantedHeight, heightMeasureSpec)
        val edgePad = (8 * density).roundToInt()
        val gap = (4 * density).roundToInt()
        val buttonWidth = splitPaneHeaderButtonWidthPx(height, density)
        buttons.forEach { button ->
            if (button.visibility == VISIBLE) {
                button.measure(
                    MeasureSpec.makeMeasureSpec(buttonWidth, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY),
                )
            }
        }
        label.measure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY))
        val naturalWidth = label.measuredWidth
        labelNaturalWidth = naturalWidth
        val placement = splitPaneHeaderPlacement(width, height, mode, naturalWidth, edgePad, gap, buttonWidth)
        if (placement.label.width < naturalWidth) {
            label.measure(MeasureSpec.makeMeasureSpec(placement.label.width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY))
        }
        setMeasuredDimension(resolveSize(width, widthMeasureSpec), height)
    }

    override fun onLayout(
        changed: Boolean,
        l: Int,
        t: Int,
        r: Int,
        b: Int,
    ) {
        val width = r - l
        val height = b - t
        val density = resources.displayMetrics.density
        val edgePad = (8 * density).roundToInt()
        val gap = (4 * density).roundToInt()
        val buttonWidth = splitPaneHeaderButtonWidthPx(height, density)
        val placement = splitPaneHeaderPlacement(width, height, mode, labelNaturalWidth, edgePad, gap, buttonWidth)
        placeButton(backButton, placement.back, height)
        placeButton(forwardButton, placement.forward, height)
        placeButton(copyButton, placement.copy, height)
        placeButton(closeButton, placement.close, height)
        label.layout(placement.label.left, placement.label.top, placement.label.left + label.measuredWidth, height)
    }

    private fun placeButton(
        button: ImageButton,
        bounds: SplitPaneBounds?,
        height: Int,
    ) {
        if (button.visibility != VISIBLE || bounds == null) return
        button.layout(bounds.left, bounds.top, bounds.left + bounds.width, height)
    }

    private companion object {
        const val DISABLED_ICON_ALPHA = 0.38f
        const val COPY_FEEDBACK_MS = 1_500L

        fun headerButtonTint(color: Int): ColorStateList {
            val disabled =
                Color.argb(
                    (Color.alpha(color) * DISABLED_ICON_ALPHA).roundToInt(),
                    Color.red(color),
                    Color.green(color),
                    Color.blue(color),
                )
            return ColorStateList(
                arrayOf(
                    intArrayOf(-android.R.attr.state_enabled),
                    intArrayOf(),
                ),
                intArrayOf(disabled, color),
            )
        }

        fun themedSelectableBackground(context: Context): Drawable? {
            val value = TypedValue()
            if (!context.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, value, true)) {
                return null
            }
            return if (value.resourceId != 0) {
                androidx.core.content.ContextCompat.getDrawable(context, value.resourceId)
            } else {
                null
            }
        }
    }
}

/** A pane chrome outline rectangle in the chrome view's local pixels. */
data class SplitPaneChromeOutline(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

/**
 * The stroke-inset focus outline rectangle for a chrome view of [width] x [height], spanning the
 * full card behind any floating toolbar, or null when no outline fits.
 */
fun splitPaneChromeOutline(
    width: Float,
    height: Float,
    stroke: Float,
): SplitPaneChromeOutline? {
    if (width <= 0f || height <= 0f) return null
    if (height <= stroke) return null
    val inset = stroke / 2f
    return SplitPaneChromeOutline(
        left = inset,
        top = inset,
        right = width - inset,
        bottom = height - inset,
    )
}

/**
 * Draws the two effects that sit above a pane card's page surface: the frame-coloured corner
 * slivers that make the card look rounded (GeckoView surfaces can't be clipped cheaply), and the
 * focused-pane outline (accent when focused, a neutral hairline otherwise). Never takes touches.
 */
class SplitPaneChromeView(context: Context) : View(context) {
    private val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val path = Path()
    private val rect = RectF()

    private var cornerRadiusPx = 0f
    private var frameTop = 0
    private var frameBottom = 0
    private var accent = 0
    private var outlineColor = 0
    private var focused = false

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        setWillNotDraw(false)
    }

    fun style(
        radiusPx: Float,
        colors: SideravenChromeColors,
    ) {
        cornerRadiusPx = radiusPx
        frameTop = colors.frameTop
        frameBottom = colors.frameBottom
        accent = colors.accent
        outlineColor = colors.outline
        updateMaskShader()
        invalidate()
    }

    fun setFocused(value: Boolean) {
        if (focused == value) return
        focused = value
        invalidate()
    }

    private fun updateMaskShader() {
        maskPaint.color = frameTop
        maskPaint.shader =
            if (frameTop == frameBottom || height == 0) {
                null
            } else {
                LinearGradient(0f, 0f, 0f, height.toFloat(), frameTop, frameBottom, Shader.TileMode.CLAMP)
            }
    }

    override fun onSizeChanged(
        w: Int,
        h: Int,
        oldw: Int,
        oldh: Int,
    ) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateMaskShader()
    }

    override fun onDraw(canvas: Canvas) {
        if (width == 0 || height == 0) return
        val radius = cornerRadiusPx
        if (radius > 0f) {
            rect.set(0f, 0f, width.toFloat(), height.toFloat())
            path.reset()
            path.fillType = Path.FillType.EVEN_ODD
            path.addRect(rect, Path.Direction.CW)
            path.addRoundRect(rect, radius, radius, Path.Direction.CW)
            canvas.drawPath(path, maskPaint)
        }
        val density = resources.displayMetrics.density
        val stroke = if (focused) FOCUS_STROKE_DP * density else HAIRLINE_DP * density
        if (stroke <= 0f) return
        outlinePaint.strokeWidth = stroke
        outlinePaint.color = if (focused) accent else outlineColor
        val outline =
            splitPaneChromeOutline(
                width = width.toFloat(),
                height = height.toFloat(),
                stroke = stroke,
            ) ?: return
        rect.set(outline.left, outline.top, outline.right, outline.bottom)
        val outlineRadius = (radius - stroke / 2f).coerceAtLeast(0f)
        canvas.drawRoundRect(rect, outlineRadius, outlineRadius, outlinePaint)
    }

    private companion object {
        const val FOCUS_STROKE_DP = 2f
        const val HAIRLINE_DP = 1f
    }
}
