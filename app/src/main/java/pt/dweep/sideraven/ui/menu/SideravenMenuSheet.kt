/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui.menu

import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import pt.dweep.sideraven.SidebarWidth
import pt.dweep.sideraven.SideravenTip
import pt.dweep.sideraven.SideravenTips
import pt.dweep.sideraven.TipRequest
import pt.dweep.sideraven.TipSurface
import pt.dweep.sideraven.ui.LocalSidebarMotion
import pt.dweep.sideraven.ui.SideravenCoachMarkOverlay
import kotlin.math.roundToInt

private const val ENTER_MS = 180
private const val EXIT_MS = 120
private const val DISMISS_THRESHOLD_DP = 72

/**
 * The host body of the 3-dot menu panel. The dialog window itself is transparent and handle-less
 * (configured by MenuFragment); this composable draws either the phone card near the bottom with
 * margins or the tablet floating panel positioned by the anchor button, with outside taps
 * dismissing and a full-window touch-blocking layer behind the panel.
 *
 * The panel's placement is fixed from the anchor and the window before anything is shown; its
 * opening is a layer scale/fade around the corner nearest the button, so layout never moves after
 * the first frame. Only the phone card accepts a drag-down dismiss, and only from scroll left
 * over by its inner list.
 */
@Composable
fun SideravenMenuSheet(
    form: SideravenMenuForm,
    sidebarWidth: SidebarWidth,
    anchor: SideravenMenuAnchor?,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState? = null,
    windowOrigin: IntOffset? = null,
    closer: SideravenMenuCloser? = null,
    listAtEnd: (() -> Boolean)? = null,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val spec = sideravenMenuFormSpec(form)
    val motion = LocalSidebarMotion.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val shown = remember { Animatable(0f) }
    val closing = remember { mutableStateOf(false) }
    val currentMotion by rememberUpdatedState(motion)
    val requestClose: (() -> Unit) -> Unit =
        remember(scope, shown) {
            { after ->
                if (!closing.value) {
                    closing.value = true
                    scope.launch {
                        shown.animateTo(0f, currentMotion.fade(EXIT_MS))
                        after()
                    }
                }
            }
        }
    SideEffect { closer?.attach(requestClose) }
    DisposableEffect(closer) {
        onDispose { closer?.detach() }
    }
    // The window origin is measured once the host is attached, before the panel is placed, so
    // the first placed frame is already anchored and there is no post-open reposition.
    var measuredOrigin by remember(view) { mutableStateOf<IntOffset?>(null) }
    DisposableEffect(view) {
        fun updateOrigin() {
            if (measuredOrigin == null && view.isAttachedToWindow) {
                val location = IntArray(2)
                view.getLocationOnScreen(location)
                measuredOrigin = IntOffset(location[0], location[1])
            }
        }
        updateOrigin()
        val listener =
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) = updateOrigin()

                override fun onViewDetachedFromWindow(v: View) = Unit
            }
        view.addOnAttachStateChangeListener(listener)
        onDispose { view.removeOnAttachStateChangeListener(listener) }
    }
    val origin = windowOrigin ?: measuredOrigin
    val needsOrigin = anchor?.isValid == true
    val anchorReady = origin != null || !needsOrigin
    val localAnchor =
        remember(anchor, origin) {
            origin?.let { sideravenMenuAnchorInWindow(anchor, it.x, it.y) }
        }
    LaunchedEffect(anchorReady) {
        if (anchorReady) shown.animateTo(1f, motion.fade(ENTER_MS))
    }
    val marginPx = with(density) { spec.marginDp.dp.roundToPx() }
    val gapPx = with(density) { 8.dp.roundToPx() }
    val thresholdPx = with(density) { DISMISS_THRESHOLD_DP.dp.toPx() }
    val dismissDrag = remember(form, thresholdPx) { SideravenMenuDismissDrag(form, thresholdPx) }
    val latestOnDismiss by rememberUpdatedState(onDismissRequest)
    val dismissSheet: () -> Unit = { latestOnDismiss() }
    val scrollConnection =
        remember(dismissDrag, requestClose) {
            object : NestedScrollConnection {
                override fun onPostScroll(
                    consumed: androidx.compose.ui.geometry.Offset,
                    available: androidx.compose.ui.geometry.Offset,
                    source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
                ): androidx.compose.ui.geometry.Offset {
                    if (dismissDrag.onAvailableScroll(available.y, source)) requestClose(dismissSheet)
                    return androidx.compose.ui.geometry.Offset.Zero
                }
            }
        }

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier =
                Modifier
                    .matchParentSize()
                    .background(Color.Transparent)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { requestClose(dismissSheet) },
                    ),
        )
        BoxWithConstraints(Modifier.matchParentSize()) {
            val windowWidthPx = constraints.maxWidth
            val windowHeightPx = constraints.maxHeight
            val panelWidth = sideravenMenuWidthPx(form, sidebarWidth, windowWidthPx, density.density, marginPx)
            val maxHeight =
                (windowHeightPx * spec.maxHeightFraction).roundToInt()
                    .coerceAtMost(windowHeightPx - 2 * marginPx)
                    .coerceAtLeast(0)

            fun placementFor(panelHeightPx: Int): SideravenMenuPlacement =
                when (form) {
                    SideravenMenuForm.Phone ->
                        SideravenMenuPlacement(
                            x = marginPx,
                            y = (windowHeightPx - marginPx - panelHeightPx).coerceAtLeast(marginPx),
                        )
                    SideravenMenuForm.Tablet ->
                        sideravenMenuPlacement(
                            panelWidthPx = panelWidth,
                            panelHeightPx = panelHeightPx,
                            screenWidthPx = windowWidthPx,
                            screenHeightPx = windowHeightPx,
                            anchor = localAnchor,
                            gapPx = gapPx,
                            marginPx = marginPx,
                        )
                }

            SubcomposeLayout(Modifier.matchParentSize()) { constraints ->
                if (!anchorReady) {
                    return@SubcomposeLayout layout(windowWidthPx, windowHeightPx) {}
                }
                val placeables =
                    subcompose("panel") {
                        Box(
                            modifier =
                                Modifier
                                    .graphicsLayer {
                                        alpha = shown.value
                                        val scale = sideravenMenuPanelScale(shown.value, motion.moves)
                                        scaleX = scale
                                        scaleY = scale
                                        val placement =
                                            placementFor(size.height.roundToInt())
                                        val originFraction =
                                            sideravenMenuOrigin(
                                                panelX = placement.x,
                                                panelY = placement.y,
                                                panelWidthPx = size.width.roundToInt(),
                                                panelHeightPx = size.height.roundToInt(),
                                                anchor = localAnchor,
                                            )
                                        transformOrigin = TransformOrigin(originFraction.x, originFraction.y)
                                    }
                                    .nestedScroll(scrollConnection)
                                    .pointerInput(dismissDrag, form, listAtEnd) {
                                        if (form != SideravenMenuForm.Phone) return@pointerInput
                                        awaitEachGesture {
                                            val down =
                                                awaitFirstDown(
                                                    requireUnconsumed = false,
                                                    pass = PointerEventPass.Initial,
                                                )
                                            dismissDrag.onGestureStart()
                                            var triggered = false
                                            while (true) {
                                                val event = awaitPointerEvent(PointerEventPass.Main)
                                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                                if (!change.pressed) break
                                                // A scrollable child owns its drags; only unscrolled panel drags are handled here.
                                                if (change.isConsumed || triggered) continue
                                                val dy = change.positionChange().y
                                                if (dy == 0f) continue
                                                if (listAtEnd?.invoke() == false) {
                                                    dismissDrag.reset()
                                                    continue
                                                }
                                                if (dismissDrag.onAvailableScroll(dy, androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput)) {
                                                    triggered = true
                                                    requestClose(dismissSheet)
                                                }
                                            }
                                        }
                                    }
                                    .pointerInput(Unit) { detectTapGestures(onTap = {}) },
                        ) {
                            content()
                        }
                    }.map {
                        it.measure(
                            Constraints(
                                minWidth = panelWidth,
                                maxWidth = panelWidth,
                                minHeight = 0,
                                maxHeight = maxHeight,
                            ),
                        )
                    }
                val panelHeight = placeables.maxOfOrNull { it.height } ?: 0
                val placement = placementFor(panelHeight)
                layout(windowWidthPx, windowHeightPx) {
                    placeables.forEach { it.place(placement.x, placement.y) }
                }
            }
        }
        if (snackbarHostState != null) {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(
                            bottom = (spec.marginDp + 16f).dp,
                        ),
            )
        }
        // Ticket 35: the menu's own coach-mark bubble (the main overlay sits under this dialog).
        val tipsController = remember { SideravenTips.controller }
        val activeTipFlow = remember(tipsController) { tipsController?.active ?: MutableStateFlow<TipRequest?>(null) }
        val activeTip by activeTipFlow.collectAsState()
        val menuTip = activeTip?.takeIf { it.surface == TipSurface.Menu }
        DisposableEffect(tipsController) {
            onDispose { SideravenTips.dismissIfActive(SideravenTip.MenuCustomise) }
        }
        if (menuTip != null) {
            SideravenCoachMarkOverlay(
                request = menuTip,
                message = stringResource(menuTip.tip.messageRes),
                onDismiss = { tipsController?.dismiss() },
            )
        }
    }
}
