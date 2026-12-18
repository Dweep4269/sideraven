/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat
import kotlin.math.abs
import kotlin.math.min
import org.mozilla.fenix.R

/**
 * The translucent split-adjust overlay: a scrim over the split area with the four edge zones and
 * the centre swap zone. Opened from the divider menu's Adjust action for the focused pane, a tap
 * on a zone applies that snap target and dismisses; a tap outside, a cancelled gesture or Back
 * dismisses without changing the split. It consumes all touches while visible so pages and the
 * toolbar driver never see them, and exposes TalkBack actions for each zone.
 */
class SplitSnapOverlayView(context: Context) : View(context) {
    var onZoneTapped: ((SplitSnapZone) -> Unit)? = null
    var onDismissed: (() -> Unit)? = null

    private val density = resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val zoneFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val zoneBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val glyphPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
    private val rect = RectF()
    private var colors: SideravenChromeColors? = null
    private var cornerRadiusPx = 0f
    private var activeZone: SplitSnapZone? = null
    private var area: SplitPaneBounds? = null
    private var downX = 0f
    private var downY = 0f
    private var phoneMode = false
    private var cornerZones = false

    private val accessibilityDelegate =
        object : AccessibilityDelegateCompat() {
            override fun onInitializeAccessibilityNodeInfo(
                host: View,
                info: AccessibilityNodeInfoCompat,
            ) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.addAction(AccessibilityActionCompat(R.id.sideraven_split_snap_left, context.getString(R.string.sideraven_split_snap_left)))
                info.addAction(AccessibilityActionCompat(R.id.sideraven_split_snap_right, context.getString(R.string.sideraven_split_snap_right)))
                info.addAction(AccessibilityActionCompat(R.id.sideraven_split_snap_top, context.getString(R.string.sideraven_split_snap_top)))
                info.addAction(AccessibilityActionCompat(R.id.sideraven_split_snap_bottom, context.getString(R.string.sideraven_split_snap_bottom)))
                if (cornerZones) {
                    info.addAction(AccessibilityActionCompat(R.id.sideraven_split_snap_top_left, context.getString(R.string.sideraven_split_snap_top_left)))
                    info.addAction(AccessibilityActionCompat(R.id.sideraven_split_snap_top_right, context.getString(R.string.sideraven_split_snap_top_right)))
                    info.addAction(AccessibilityActionCompat(R.id.sideraven_split_snap_bottom_left, context.getString(R.string.sideraven_split_snap_bottom_left)))
                    info.addAction(AccessibilityActionCompat(R.id.sideraven_split_snap_bottom_right, context.getString(R.string.sideraven_split_snap_bottom_right)))
                }
                info.addAction(AccessibilityActionCompat(R.id.sideraven_split_snap_center, context.getString(R.string.sideraven_split_snap_center)))
            }

            override fun performAccessibilityAction(
                host: View,
                action: Int,
                args: Bundle?,
            ): Boolean =
                when (action) {
                    R.id.sideraven_split_snap_left -> reportZone(SplitSnapZone.Left)
                    R.id.sideraven_split_snap_right -> reportZone(SplitSnapZone.Right)
                    R.id.sideraven_split_snap_top -> reportZone(SplitSnapZone.Top)
                    R.id.sideraven_split_snap_bottom -> reportZone(SplitSnapZone.Bottom)
                    R.id.sideraven_split_snap_center -> reportZone(SplitSnapZone.Center)
                    R.id.sideraven_split_snap_top_left -> if (cornerZones) reportZone(SplitSnapZone.TopLeft) else false
                    R.id.sideraven_split_snap_top_right -> if (cornerZones) reportZone(SplitSnapZone.TopRight) else false
                    R.id.sideraven_split_snap_bottom_left -> if (cornerZones) reportZone(SplitSnapZone.BottomLeft) else false
                    R.id.sideraven_split_snap_bottom_right -> if (cornerZones) reportZone(SplitSnapZone.BottomRight) else false
                    else -> super.performAccessibilityAction(host, action, args)
                }
        }

    init {
        isClickable = true
        isFocusable = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        contentDescription = context.getString(R.string.sideraven_split_adjust_overlay)
        setWillNotDraw(false)
        ViewCompat.setAccessibilityDelegate(this, accessibilityDelegate)
    }

    private fun reportZone(zone: SplitSnapZone): Boolean {
        if (!isShowing()) return false
        onZoneTapped?.invoke(zone)
        return true
    }

    fun style(
        colors: SideravenChromeColors,
        radiusPx: Float,
    ) {
        this.colors = colors
        cornerRadiusPx = radiusPx
        invalidate()
    }

    /** Phone presentation keeps all five edges and centre zones and, with three panes, corners. */
    fun setPhoneMode(enabled: Boolean) {
        if (phoneMode == enabled) return
        phoneMode = enabled
        invalidate()
    }

    /** Three panes (phone or tablet) show the four corner targets around the edges and centre. */
    fun setCornerZones(enabled: Boolean) {
        if (cornerZones == enabled) return
        cornerZones = enabled
        invalidate()
    }

    fun show(area: SplitPaneBounds) {
        this.area = area
        activeZone = null
        visibility = VISIBLE
        invalidate()
    }

    fun setArea(area: SplitPaneBounds) {
        if (this.area == area) return
        this.area = area
        invalidate()
    }

    fun hide() {
        activeZone = null
        area = null
        visibility = GONE
        invalidate()
    }

    fun isShowing(): Boolean = visibility == VISIBLE

    fun setActiveZone(zone: SplitSnapZone?) {
        if (activeZone == zone) return
        activeZone = zone
        invalidate()
    }

    /** The zone currently highlighted, or null while no zone is under the finger. */
    fun currentZone(): SplitSnapZone? = activeZone

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val currentArea = area ?: return true
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                setActiveZone(splitSnapZoneAt(event.x, event.y, currentArea, phoneMode, cornerZones))
            }
            MotionEvent.ACTION_MOVE -> {
                if (abs(event.x - downX) > touchSlop || abs(event.y - downY) > touchSlop) {
                    setActiveZone(null)
                } else {
                    setActiveZone(splitSnapZoneAt(event.x, event.y, currentArea, phoneMode, cornerZones))
                }
            }
            MotionEvent.ACTION_UP -> {
                val moved = abs(event.x - downX) > touchSlop || abs(event.y - downY) > touchSlop
                val zone = if (moved) null else splitSnapZoneAt(event.x, event.y, currentArea, phoneMode, cornerZones)
                setActiveZone(null)
                if (zone != null) onZoneTapped?.invoke(zone) else onDismissed?.invoke()
            }
            MotionEvent.ACTION_CANCEL -> {
                setActiveZone(null)
                onDismissed?.invoke()
            }
        }
        return true
    }

    override fun onDraw(canvas: Canvas) {
        val colors = colors ?: return
        val area = area ?: return
        if (area.width <= 0 || area.height <= 0) return
        scrimPaint.color = withAlphaFraction(0xFF000000.toInt(), 0.42f)
        canvas.drawRect(area.left.toFloat(), area.top.toFloat(), (area.left + area.width).toFloat(), (area.top + area.height).toFloat(), scrimPaint)
        val zones = splitSnapZones(area, phoneMode, cornerZones) ?: return
        val radius = maxOf(cornerRadiusPx, 14f * density)
        val inset = if (cornerZones) 6f * density else 12f * density
        for (zone in splitSnapZoneOrder(phoneMode, cornerZones)) {
            val bounds = zones.boundsOf(zone)
            val left = bounds.left + inset
            val top = bounds.top + inset
            val right = bounds.left + bounds.width - inset
            val bottom = bounds.top + bounds.height - inset
            if (right <= left || bottom <= top) continue
            rect.set(left, top, right, bottom)
            val active = zone == activeZone
            zoneFillPaint.color =
                if (active) {
                    withAlphaFraction(colors.accent, 0.52f)
                } else {
                    withAlphaFraction(colors.headerBackground, 0.66f)
                }
            zoneBorderPaint.strokeWidth = (if (active) 2.5f else 1.2f) * density
            zoneBorderPaint.color =
                if (active) {
                    colors.accent
                } else {
                    withAlphaFraction(colors.headerText, 0.28f)
                }
            canvas.drawRoundRect(rect, radius, radius, zoneFillPaint)
            canvas.drawRoundRect(rect, radius, radius, zoneBorderPaint)
            if (zone == SplitSnapZone.Center) {
                val glyphColor =
                    if (active) {
                        colors.headerText
                    } else {
                        withAlphaFraction(colors.headerText, 0.58f)
                    }
                drawSwapGlyph(canvas, rect.centerX(), rect.centerY(), rect.width(), rect.height(), glyphColor)
            }
        }
    }

    private fun drawSwapGlyph(
        canvas: Canvas,
        centerX: Float,
        centerY: Float,
        zoneWidth: Float,
        zoneHeight: Float,
        color: Int,
    ) {
        val size = min(min(zoneWidth, zoneHeight) * 0.24f, 44f * density).coerceAtLeast(18f * density)
        val half = size / 2f
        val offset = size * 0.24f
        val head = size * 0.22f
        glyphPaint.strokeWidth = 2.8f * density
        glyphPaint.color = color
        val topY = centerY - offset
        val bottomY = centerY + offset
        canvas.drawLine(centerX - half, topY, centerX + half, topY, glyphPaint)
        canvas.drawLine(centerX + half, topY, centerX + half - head, topY - head, glyphPaint)
        canvas.drawLine(centerX + half, topY, centerX + half - head, topY + head, glyphPaint)
        canvas.drawLine(centerX + half, bottomY, centerX - half, bottomY, glyphPaint)
        canvas.drawLine(centerX - half, bottomY, centerX - half + head, bottomY - head, glyphPaint)
        canvas.drawLine(centerX - half, bottomY, centerX - half + head, bottomY + head, glyphPaint)
    }
}
