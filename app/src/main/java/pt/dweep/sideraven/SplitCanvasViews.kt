/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.abs

/**
 * The exposed edge of a parked pane in a sliding canvas. It sits above the parked pane and below
 * the divider handles and toolbar, dims the parked page, casts a shadow from the focused pane's
 * edge, and consumes every touch: a tap focuses the parked pane, a drag pans the canvas toward it
 * (reported to the controller), and nothing ever reaches the parked page.
 */
class SplitCanvasSliverView(context: Context) : View(context) {
    var onTap: (() -> Unit)? = null
    var onDragStart: (() -> Unit)? = null
    var onDrag: ((Float) -> Unit)? = null
    var onDragEnd: (() -> Unit)? = null
    var onDragCancel: (() -> Unit)? = null

    private val slop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val dimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private var sliver: SplitCanvasSliver? = null
    private var downX = 0f
    private var downY = 0f
    private var gestureActive = false
    private var dragging = false

    val currentSliver: SplitCanvasSliver? get() = sliver

    init {
        isClickable = true
        isFocusable = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        setWillNotDraw(false)
        setOnClickListener { onTap?.invoke() }
    }

    /** Binds this view to [sliver] and gives it a plain spoken name ([label]) for TalkBack. */
    fun bind(
        sliver: SplitCanvasSliver,
        label: String,
    ) {
        this.sliver = sliver
        contentDescription = label
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val sliver = sliver ?: return
        if (width <= 0 || height <= 0) return
        dimPaint.color = withAlphaFraction(Color.BLACK, SPLIT_CANVAS_SLIVER_DIM_ALPHA)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), dimPaint)
        val dark = withAlphaFraction(Color.BLACK, SPLIT_CANVAS_SLIVER_SHADOW_ALPHA)
        val w = width.toFloat()
        val h = height.toFloat()
        shadowPaint.shader =
            when (sliver.edge) {
                SplitCanvasSliverEdge.Left -> LinearGradient(w, 0f, 0f, 0f, dark, Color.TRANSPARENT, Shader.TileMode.CLAMP)
                SplitCanvasSliverEdge.Right -> LinearGradient(0f, 0f, w, 0f, dark, Color.TRANSPARENT, Shader.TileMode.CLAMP)
                SplitCanvasSliverEdge.Top -> LinearGradient(0f, h, 0f, 0f, dark, Color.TRANSPARENT, Shader.TileMode.CLAMP)
                SplitCanvasSliverEdge.Bottom -> LinearGradient(0f, 0f, 0f, h, dark, Color.TRANSPARENT, Shader.TileMode.CLAMP)
            }
        canvas.drawRect(0f, 0f, w, h, shadowPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                gestureActive = true
                dragging = false
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_MOVE -> {
                if (!gestureActive) return true
                val dx = event.x - downX
                val dy = event.y - downY
                if (!dragging && (abs(dx) > slop || abs(dy) > slop)) {
                    dragging = true
                    onDragStart?.invoke()
                }
                if (dragging) {
                    val horizontal = sliver?.let { it.edge == SplitCanvasSliverEdge.Left || it.edge == SplitCanvasSliverEdge.Right } ?: true
                    onDrag?.invoke(if (horizontal) dx else dy)
                }
            }
            MotionEvent.ACTION_UP -> {
                if (gestureActive && dragging) {
                    onDragEnd?.invoke()
                } else if (gestureActive) {
                    performClick()
                }
                finish()
            }
            MotionEvent.ACTION_CANCEL -> {
                if (gestureActive && dragging) onDragCancel?.invoke()
                finish()
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (dragging) {
                    dragging = false
                    onDragCancel?.invoke()
                    gestureActive = false
                }
            }
        }
        return true
    }

    override fun onDetachedFromWindow() {
        if (gestureActive && dragging) onDragCancel?.invoke()
        finish()
        super.onDetachedFromWindow()
    }

    private fun finish() {
        gestureActive = false
        dragging = false
        parent?.requestDisallowInterceptTouchEvent(false)
    }
}
