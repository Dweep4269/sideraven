/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui

import android.content.Context
import android.graphics.RectF
import android.view.MotionEvent
import android.widget.FrameLayout
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import pt.dweep.sideraven.CoachMarkSide
import pt.dweep.sideraven.SideravenTip
import pt.dweep.sideraven.TIP_AUTO_DISMISS_MS
import pt.dweep.sideraven.TipAnchor
import pt.dweep.sideraven.TipRequest
import pt.dweep.sideraven.TipTouchGate
import pt.dweep.sideraven.coachMarkPlacement
import pt.dweep.sideraven.ui.menu.SideravenMenuTokens
import pt.dweep.sideraven.ui.menu.sideravenMenuColors
import org.mozilla.fenix.R

/** Mutable pointer state read at draw time after the bubble is measured and placed. */
class CoachMarkPointer {
    var side: CoachMarkSide = CoachMarkSide.Below
    var offsetPx: Int = 0
}

/** The shared lightweight coach-mark bubble (ticket 35): menu/undo tokens, no dim, one Got it action. */
@Composable
fun SideravenCoachMarkBubble(
    message: String,
    pointer: CoachMarkPointer,
    pointerSizePx: Int,
    pointerHalfPx: Int,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = sideravenMenuColors()
    val shape = RoundedCornerShape(SideravenMenuTokens.RowCorner)
    Box(
        modifier =
            modifier
                .widthIn(max = 280.dp)
                .testTag(SidebarTestTag.TIP_BUBBLE)
                .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Surface(
            shape = shape,
            color = colors.panel,
            border = BorderStroke(SideravenMenuTokens.PanelStroke, colors.border),
            tonalElevation = 0.dp,
            shadowElevation = SideravenMenuTokens.PanelElevation,
        ) {
            Column(
                modifier =
                    Modifier.padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 2.dp),
            ) {
                Text(
                    text = message,
                    color = colors.text,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    modifier = Modifier.padding(end = 8.dp),
                )
                Row(modifier = Modifier.align(Alignment.End)) {
                    TextButton(
                        onClick = onDismiss,
                        modifier =
                            Modifier
                                .testTag(SidebarTestTag.TIP_DISMISS)
                                .heightIn(min = 48.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.sideraven_tip_got_it),
                            color = colors.active,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
        Canvas(Modifier.matchParentSize()) {
            if (size.width <= 0f || size.height <= 0f) return@Canvas
            val half = pointerHalfPx.toFloat()
            val along =
                pointer.offsetPx.toFloat().coerceIn(
                    if (size.width > half * 2f) half else size.width / 2f,
                    if (size.width > half * 2f) size.width - half else size.width / 2f,
                )
            val alongY =
                pointer.offsetPx.toFloat().coerceIn(
                    if (size.height > half * 2f) half else size.height / 2f,
                    if (size.height > half * 2f) size.height - half else size.height / 2f,
                )
            val p = pointerSizePx.toFloat()
            val path =
                Path().apply {
                    when (pointer.side) {
                        CoachMarkSide.Above -> {
                            moveTo(along, size.height + p)
                            lineTo(along - half, size.height)
                            lineTo(along + half, size.height)
                        }
                        CoachMarkSide.Below -> {
                            moveTo(along, -p)
                            lineTo(along - half, 0f)
                            lineTo(along + half, 0f)
                        }
                        CoachMarkSide.Left -> {
                            moveTo(size.width + p, alongY)
                            lineTo(size.width, alongY - half)
                            lineTo(size.width, alongY + half)
                        }
                        CoachMarkSide.Right -> {
                            moveTo(-p, alongY)
                            lineTo(0f, alongY - half)
                            lineTo(0f, alongY + half)
                        }
                    }
                    close()
                }
            drawPath(path, colors.panel)
            drawPath(path, colors.border, style = Stroke(width = 1.dp.toPx()))
        }
    }
}

/**
 * Full-host overlay for one active tip: positions the shared bubble near its anchor and reports the
 * bubble's bounds so a custom view overlay can let touches outside it pass through.
 */
@Composable
fun SideravenCoachMarkOverlay(
    request: TipRequest?,
    message: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onBubbleBounds: (Rect?) -> Unit = {},
) {
    val density = LocalDensity.current
    val pointerSizePx = with(density) { 8.dp.roundToPx() }
    val pointerHalfPx = with(density) { 6.dp.roundToPx() }
    val marginPx = with(density) { 12.dp.roundToPx() }
    val gapPx = with(density) { 14.dp.roundToPx() }
    val maxBubbleWidthPx = with(density) { 280.dp.roundToPx() }
    val pointer = remember { CoachMarkPointer() }
    var originInWindow by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(request, message) {
        if (request != null) {
            delay(TIP_AUTO_DISMISS_MS)
            onDismiss()
        }
    }
    if (request != null) {
        DisposableEffect(request) {
            onDispose { onBubbleBounds(null) }
        }
    }

    BoxWithConstraints(
        modifier =
            modifier
                .fillMaxSize()
                .onGloballyPositioned { originInWindow = it.positionInWindow() },
    ) {
        val widthPx = constraints.maxWidth
        val heightPx = constraints.maxHeight
        val localAnchor =
            request?.anchor?.let { anchor ->
                TipAnchor(
                    left = (anchor.left - originInWindow.x).roundToInt(),
                    top = (anchor.top - originInWindow.y).roundToInt(),
                    right = (anchor.right - originInWindow.x).roundToInt(),
                    bottom = (anchor.bottom - originInWindow.y).roundToInt(),
                )
            }
        if (request != null && localAnchor != null && localAnchor.isValid) {
            SubcomposeLayout(Modifier.matchParentSize()) { _ ->
                val maxWidth = maxBubbleWidthPx.coerceAtMost((widthPx - 2 * marginPx).coerceAtLeast(1))
                val placeables =
                    subcompose("bubble") {
                        SideravenCoachMarkBubble(
                            message = message,
                            pointer = pointer,
                            pointerSizePx = pointerSizePx,
                            pointerHalfPx = pointerHalfPx,
                            onDismiss = onDismiss,
                            modifier =
                                Modifier.onGloballyPositioned { coordinates ->
                                    onBubbleBounds(coordinates.boundsInRoot())
                                },
                        )
                    }.map { it.measure(Constraints(maxWidth = maxWidth)) }
                val bubble = placeables.firstOrNull()
                if (bubble == null) {
                    layout(widthPx, heightPx) {}
                } else {
                    val placement =
                        coachMarkPlacement(
                            anchor = localAnchor,
                            bubbleWidth = bubble.width,
                            bubbleHeight = bubble.height,
                            screenWidth = widthPx,
                            screenHeight = heightPx,
                            marginPx = marginPx,
                            gapPx = gapPx,
                            pointerSizePx = pointerSizePx,
                        )
                    pointer.side = placement.side
                    pointer.offsetPx = placement.pointerOffset
                    layout(widthPx, heightPx) {
                        bubble.place(placement.x, placement.y)
                    }
                }
            }
        }
    }
}

/**
 * Full-window host that only receives touches inside the visible tip bubble; touches elsewhere
 * return false so the frame falls through to the Sidebar or page underneath.
 */
class TipOverlayView(context: Context) : FrameLayout(context) {
    private val gate = TipTouchGate()
    private val compose =
        ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        }

    init {
        addView(compose)
    }

    fun setContent(content: @Composable () -> Unit) {
        compose.setContent(content)
    }

    fun setBubbleBounds(bounds: RectF?) {
        gate.bubble = bounds
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (!gate.shouldDispatch(event)) return false
        return super.dispatchTouchEvent(event)
    }
}

/** Resolves the visible tip's message for the shared bubble. */
@Composable
fun tipMessage(tip: SideravenTip): String = stringResource(tip.messageRes)
