/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import androidx.core.content.ContextCompat
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat
import kotlin.math.roundToInt
import mozilla.components.ui.icons.R as iconsR
import org.mozilla.fenix.R

/**
 * The divider's drag handle (Stage D): an invisible 48 dp square centred on the gutter (a larger
 * 72 x 64 dp active target balanced around canvas seams, ticket 47), drawing a fully opaque slim
 * grabber pill aligned with the gutter. Only this view takes the divider's touches: it consumes
 * ACTION_DOWN inside its active touch bounds and asks its ancestors not to intercept, drags the
 * ratio once movement passes touch slop with light cadence ticks and one stronger tick when
 * entering the dissolve zone, and opens the divider menu on a still long press. TalkBack gets a
 * click action for the menu and left/right resize actions.
 */
class SplitDividerHandleView(
    context: Context,
    private val touchSlop: Int = ViewConfiguration.get(context).scaledTouchSlop,
    private val longPressTimeout: Long = ViewConfiguration.getLongPressTimeout().toLong(),
) : View(context) {
    var geometry: () -> SplitDividerDragGeometry? = { null }

    /** The seam's local offset along the main axis when this view's bounds are shifted off-centre. */
    var seamOffsetPx: Float = Float.NaN

    /** For a canvas seam: which side of the seam its sliver occupies (Left = start/top, Right = end/bottom). */
    var canvasSliverEdge: SplitDividerEdge? = null
        set(value) {
            field = value
            invalidate()
        }

    // The active touch rectangle in this view's coordinates (ticket 47). Defaults to the whole view
    // for tests and before placement; the controller sets the placement's active bounds insets.
    private var activeLeftPx = 0f
    private var activeTopPx = 0f
    private var activeRightPx = Float.POSITIVE_INFINITY
    private var activeBottomPx = Float.POSITIVE_INFINITY

    fun setActiveTouchBounds(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
    ) {
        activeLeftPx = left
        activeTopPx = top
        activeRightPx = right
        activeBottomPx = bottom
    }

    var onDragStart: () -> Unit = {}
    var onDrag: (Float) -> Unit = {}
    var onDragCancel: () -> Unit = {}
    var onReleaseEdge: (SplitDividerEdge?) -> Unit = {}
    var onRelease: (SplitDividerRelease) -> Unit = {}
    var onOpenMenu: (View) -> Unit = {}
    var onResize: (SplitDividerResizeDirection) -> Unit = {}
    var haptic: (SplitDividerHaptic) -> Unit = {}

    private val handler = Handler(Looper.getMainLooper())
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val rect = RectF()
    private val density = resources.displayMetrics.density
    private val tracker = SplitDividerPressTracker(touchSlop.toFloat(), longPressTimeout)
    private var grabberRadiusPx = 0f
    private var grabberColor = 0
    private var drag: SplitDividerDrag? = null
    private var dragStartX = 0f
    private var downRawX = 0f
    private var downRawY = 0f
    private var dragVertical = false
    private var downTime = 0L
    private var gestureActive = false
    private var dragging = false
    private var longPressOpened = false

    private val longPressRunnable = Runnable { maybeLongPress(downTime + longPressTimeout) }

    private val accessibilityDelegate =
        object : AccessibilityDelegateCompat() {
            override fun onInitializeAccessibilityNodeInfo(
                host: View,
                info: AccessibilityNodeInfoCompat,
            ) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                val vertical = geometry()?.vertical == true
                info.addAction(
                    AccessibilityActionCompat(
                        R.id.sideraven_split_divider_left,
                        context.getString(
                            if (vertical) {
                                R.string.sideraven_split_move_divider_up
                            } else {
                                R.string.sideraven_split_move_divider_left
                            },
                        ),
                    ),
                )
                info.addAction(
                    AccessibilityActionCompat(
                        R.id.sideraven_split_divider_right,
                        context.getString(
                            if (vertical) {
                                R.string.sideraven_split_move_divider_down
                            } else {
                                R.string.sideraven_split_move_divider_right
                            },
                        ),
                    ),
                )
            }

            override fun performAccessibilityAction(
                host: View,
                action: Int,
                args: Bundle?,
            ): Boolean =
                when (action) {
                    R.id.sideraven_split_divider_left -> {
                        onResize(SplitDividerResizeDirection.Left)
                        true
                    }
                    R.id.sideraven_split_divider_right -> {
                        onResize(SplitDividerResizeDirection.Right)
                        true
                    }
                    else -> super.performAccessibilityAction(host, action, args)
                }
        }

    init {
        isClickable = true
        isFocusable = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        contentDescription = context.getString(R.string.sideraven_split_divider)
        setWillNotDraw(false)
        setOnClickListener { onOpenMenu(this) }
        ViewCompat.setAccessibilityDelegate(this, accessibilityDelegate)
    }

    fun style(
        radiusPx: Float,
        colors: SideravenChromeColors,
    ) {
        grabberRadiusPx = radiusPx
        grabberColor = colors.headerText
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (width == 0 || height == 0 || grabberColor == 0) return
        val vertical = geometry()?.vertical == true
        val shortSide = SPLIT_DIVIDER_HANDLE_GRABBER_WIDTH_DP * density
        val longSide = SPLIT_DIVIDER_HANDLE_GRABBER_HEIGHT_DP * density
        val grabberWidth = if (vertical) longSide else shortSide
        val grabberHeight = if (vertical) shortSide else longSide
        val seamOffset = seamOffsetPx.takeUnless { it.isNaN() }
        val centreX = if (!vertical && seamOffset != null) seamOffset else width / 2f
        val centreY = if (vertical && seamOffset != null) seamOffset else height / 2f
        val left = centreX - grabberWidth / 2f
        val top = centreY - grabberHeight / 2f
        paint.color = grabberColor
        rect.set(left, top, left + grabberWidth, top + grabberHeight)
        val radius = minOf(grabberRadiusPx, grabberWidth / 2f, grabberHeight / 2f)
        canvas.drawRoundRect(rect, radius, radius, paint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN && !acceptsDown(event.x, event.y)) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> startTouch(event)
            MotionEvent.ACTION_MOVE -> moveTouch(event)
            MotionEvent.ACTION_UP -> endTouch(event, cancelled = false)
            MotionEvent.ACTION_CANCEL -> endTouch(event, cancelled = true)
            MotionEvent.ACTION_POINTER_DOWN -> if (gestureActive && !dragging) handler.removeCallbacks(longPressRunnable)
        }
        return true
    }

    /** Only touches inside the placement's active bounds belong to the handle (ticket 47). */
    private fun acceptsDown(
        x: Float,
        y: Float,
    ): Boolean = x >= activeLeftPx && x < activeRightPx && y >= activeTopPx && y < activeBottomPx

    override fun onDetachedFromWindow() {
        handler.removeCallbacks(longPressRunnable)
        if (gestureActive) {
            val wasDragging = dragging
            gestureActive = false
            dragging = false
            tracker.cancel()
            drag = null
            parent?.requestDisallowInterceptTouchEvent(false)
            if (wasDragging) onDragCancel()
        } else {
            drag = null
            parent?.requestDisallowInterceptTouchEvent(false)
        }
        super.onDetachedFromWindow()
    }

    private fun startTouch(event: MotionEvent) {
        handler.removeCallbacks(longPressRunnable)
        downRawX = event.rawX
        downRawY = event.rawY
        downTime = event.eventTime
        gestureActive = true
        dragging = false
        longPressOpened = false
        tracker.down(event.x, event.y, event.eventTime)
        val currentGeometry = geometry()
        dragVertical = currentGeometry?.vertical == true
        drag =
            currentGeometry?.let {
                SplitDividerDrag(
                    startCentreX = it.centreX,
                    areaWidth = it.areaWidth,
                    gutterWidth = it.gutterWidth,
                    areaStart = it.areaStart,
                    boundaryIndex = it.boundaryIndex,
                    boundaryCount = it.boundaryCount,
                    ratios = it.ratios,
                    minPaneMainSize = it.minPaneMainSize,
                    customLowFraction = it.customLowFraction,
                    customHighFraction = it.customHighFraction,
                    outerStartAllowed = it.outerStartAllowed,
                    outerEndAllowed = it.outerEndAllowed,
                    canvasEdge = it.canvasEdge,
                    canvasEdgeDistancePx = it.canvasEdgeDistancePx,
                    canvasBaseRatio = it.canvasBaseRatio,
                    canvasResizeSpanPx = it.canvasResizeSpanPx,
                )
            }
        dragStartX = currentGeometry?.centreX ?: 0f
        parent?.requestDisallowInterceptTouchEvent(true)
        handler.postDelayed(longPressRunnable, longPressTimeout)
    }

    private fun moveTouch(event: MotionEvent) {
        if (!gestureActive) return
        val before = tracker.state
        val state = tracker.move(event.x, event.y, event.eventTime)
        if (state == SplitDividerPressState.LongPressed) {
            openLongPress()
            return
        }
        if (state == SplitDividerPressState.Dragging) {
            if (before != SplitDividerPressState.Dragging) {
                handler.removeCallbacks(longPressRunnable)
                dragging = true
                onDragStart()
            }
            if (dragging) {
                val current = drag ?: return
                val delta = if (dragVertical) event.rawY - downRawY else event.rawX - downRawX
                val centre = dragStartX + delta
                val update = current.update(centre)
                when {
                    update.enteredEdge != null -> haptic(SplitDividerHaptic.EdgeThreshold)
                    update.tick -> haptic(SplitDividerHaptic.DragTick)
                }
                onDrag(update.ratio)
            }
        }
    }

    private fun endTouch(
        event: MotionEvent,
        cancelled: Boolean,
    ) {
        handler.removeCallbacks(longPressRunnable)
        if (!gestureActive) {
            parent?.requestDisallowInterceptTouchEvent(false)
            return
        }
        gestureActive = false
        val wasDragging = dragging
        dragging = false
        if (cancelled) {
            tracker.cancel()
            if (wasDragging) onDragCancel()
        } else {
            tracker.up()
            if (wasDragging) {
                drag?.let { current ->
                    val delta = if (dragVertical) event.rawY - downRawY else event.rawX - downRawX
                    val centre = dragStartX + delta
                    onReleaseEdge(current.releaseEdge(centre))
                    onRelease(current.release(centre))
                }
            }
        }
        drag = null
        parent?.requestDisallowInterceptTouchEvent(false)
    }

    private fun maybeLongPress(scheduledTime: Long) {
        if (!gestureActive || dragging || longPressOpened) return
        if (tracker.timeout(scheduledTime) == SplitDividerPressState.LongPressed) openLongPress()
    }

    private fun openLongPress() {
        if (longPressOpened) return
        longPressOpened = true
        dragging = false
        drag = null
        handler.removeCallbacks(longPressRunnable)
        haptic(SplitDividerHaptic.LongPress)
        onOpenMenu(this)
    }
}

/**
 * The compact, Zen-like icon-only menu shown by the divider handle: a vertical pill for a
 * left/right split branch ([SplitOrientation.Horizontal]) and a horizontal row for a top/down
 * branch ([SplitOrientation.Vertical]), with the orientation-specific Canvas split toggle for
 * [paneCount] panes.
 */
class SplitDividerMenuView(
    context: Context,
    colors: SideravenChromeColors,
    paneCount: Int = 2,
    phone: Boolean = false,
    branchOrientation: SplitOrientation = SplitOrientation.Horizontal,
    canvasOn: Boolean = false,
    onAction: (SplitDividerMenuAction) -> Unit,
) : LinearLayout(context) {
    init {
        orientation =
            when (splitDividerMenuLayout(branchOrientation)) {
                SplitDividerMenuLayout.Vertical -> VERTICAL
                SplitDividerMenuLayout.Horizontal -> HORIZONTAL
            }
        val density = resources.displayMetrics.density
        val itemWidth = (MENU_ITEM_WIDTH_DP * density).roundToInt()
        val itemHeight = (MENU_ITEM_HEIGHT_DP * density).roundToInt()
        val padding = (MENU_PADDING_DP * density).roundToInt()
        val iconSize = (MENU_ICON_DP * density).roundToInt()
        setPadding(padding, padding, padding, padding)
        background =
            GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = MENU_CORNER_DP * density
                setColor(colors.headerBackground)
                setStroke(density.roundToInt().coerceAtLeast(1), colors.divider)
            }
        elevation = MENU_ELEVATION_DP * density
        val iconPadX = ((itemWidth - iconSize) / 2).coerceAtLeast(0)
        val iconPadY = ((itemHeight - iconSize) / 2).coerceAtLeast(0)
        splitDividerMenuItems(paneCount, phone, branchOrientation).forEach { action ->
            val toggledOn = action == SplitDividerMenuAction.CanvasSplit && canvasOn
            val button =
                ImageButton(context).apply {
                    setImageResource(splitDividerMenuIcon(action))
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    setPadding(iconPadX, iconPadY, iconPadX, iconPadY)
                    background = menuSelectableBackground(context)
                    contentDescription =
                        if (action == SplitDividerMenuAction.CanvasSplit) {
                            context.getString(
                                if (toggledOn) {
                                    R.string.sideraven_split_canvas_on
                                } else {
                                    R.string.sideraven_split_canvas_off
                                },
                            )
                        } else {
                            splitDividerMenuLabel(context, action)
                        }
                    importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
                    isClickable = true
                    isFocusable = true
                    isSelected = toggledOn
                    isActivated = toggledOn
                    imageTintList = ColorStateList.valueOf(if (toggledOn) colors.accent else colors.headerText)
                    setOnClickListener { onAction(action) }
                }
            addView(button, LayoutParams(itemWidth, itemHeight))
        }
    }

    private companion object {
        const val MENU_ITEM_WIDTH_DP = 44f
        const val MENU_ITEM_HEIGHT_DP = 40f
        const val MENU_PADDING_DP = 4f
        const val MENU_CORNER_DP = 20f
        const val MENU_ICON_DP = 22f
        const val MENU_ELEVATION_DP = 6f
    }
}

/** A compact PopupWindow wrapper anchored to the divider handle's menu pill. */
class SplitDividerMenuPopup(
    context: Context,
    colors: SideravenChromeColors,
    paneCount: Int = 2,
    phone: Boolean = false,
    branchOrientation: SplitOrientation = SplitOrientation.Horizontal,
    canvasOn: Boolean = false,
    onAction: (SplitDividerMenuAction) -> Unit,
) {
    private val displayMetrics = context.resources.displayMetrics
    private val density = displayMetrics.density
    private val positionMarginPx = (8f * density).roundToInt()
    private val popup = PopupWindow(context)
    var onDismiss: (() -> Unit)? = null

    init {
        val content =
            SplitDividerMenuView(context, colors, paneCount, phone, branchOrientation, canvasOn) { action ->
                onAction(action)
                dismiss()
            }
        popup.contentView = content
        popup.width = ViewGroup.LayoutParams.WRAP_CONTENT
        popup.height = ViewGroup.LayoutParams.WRAP_CONTENT
        popup.isFocusable = true
        popup.isTouchable = true
        popup.isOutsideTouchable = true
        popup.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        popup.elevation = 8f * density
        popup.setOnDismissListener { onDismiss?.invoke() }
    }

    fun show(
        anchor: View,
        onShown: ((TipAnchor) -> Unit)? = null,
    ) {
        val content = popup.contentView
        content.measure(
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        val metrics = displayMetrics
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
        val location = IntArray(2)
        anchor.getLocationOnScreen(location)
        val placement =
            splitDividerMenuPlacement(
                anchorLeft = location[0],
                anchorTop = location[1],
                anchorWidth = anchor.width,
                anchorHeight = anchor.height,
                menuWidth = content.measuredWidth,
                menuHeight = content.measuredHeight,
                frameLeft = frameLeft,
                frameTop = frameTop,
                frameRight = frameRight,
                frameBottom = frameBottom,
                marginPx = positionMarginPx,
                gapPx = 0,
            )
        popup.showAtLocation(anchor, Gravity.NO_GRAVITY, placement.x, placement.y)
        onShown?.let { callback ->
            content.post {
                if (popup.isShowing && content.width > 0 && content.height > 0) {
                    val shownAt = IntArray(2)
                    content.getLocationOnScreen(shownAt)
                    callback(TipAnchor(shownAt[0], shownAt[1], shownAt[0] + content.width, shownAt[1] + content.height))
                }
            }
        }
    }

    fun dismiss() {
        if (popup.isShowing) popup.dismiss() else onDismiss?.invoke()
    }
}

private fun splitDividerMenuIcon(action: SplitDividerMenuAction): Int =
    when (action) {
        SplitDividerMenuAction.Expand -> iconsR.drawable.mozac_ic_append_up_right_24
        SplitDividerMenuAction.Close -> iconsR.drawable.mozac_ic_cross_24
        SplitDividerMenuAction.Adjust -> R.drawable.sideraven_ic_rearrange_24
        SplitDividerMenuAction.AddPane -> iconsR.drawable.mozac_ic_plus_24
        SplitDividerMenuAction.CanvasSplit -> R.drawable.sideraven_ic_canvas_split_24
    }

private fun splitDividerMenuLabel(
    context: Context,
    action: SplitDividerMenuAction,
): String =
    context.getString(
        when (action) {
            SplitDividerMenuAction.Expand -> R.string.sideraven_split_expand
            SplitDividerMenuAction.Close -> R.string.sideraven_split_close
            SplitDividerMenuAction.Adjust -> R.string.sideraven_split_adjust
            SplitDividerMenuAction.AddPane -> R.string.sideraven_split_add_pane
            SplitDividerMenuAction.CanvasSplit -> R.string.sideraven_split_canvas
        },
    )

private fun menuSelectableBackground(context: Context): Drawable? {
    val value = TypedValue()
    if (!context.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, value, true)) {
        return null
    }
    return if (value.resourceId != 0) ContextCompat.getDrawable(context, value.resourceId) else null
}
