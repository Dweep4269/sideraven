/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.annotation.SuppressLint
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.core.view.ViewCompat

/**
 * Sideraven's haptic vocabulary. The names describe what the touch is doing, and
 * [sideravenHapticConstant] picks the API-appropriate Android constant with a fallback for older
 * releases. Compose surfaces use the matching [HapticFeedbackType] through
 * [SideravenHapticFeedback]; Android views use [SideravenHaptics.perform].
 */
enum class SideravenHaptic {
    /** Picking something up or opening a long-press menu: a confirm tick. */
    Pickup,

    /** A light detent or slot boundary: a segment tick. */
    Tick,

    /** "Letting go now will act" (swipe-to-close arm, address bar swipe). */
    ThresholdActivate,

    /** Leaving a threshold or dissolve edge (swipe-to-close disarm, divider edge). */
    ThresholdDeactivate,

    /** A committed drop or snap apply. */
    Confirm,

    /** A refused drop. */
    Reject,

    /** Putting a dragged thing down or settling it. */
    Release,
}

/** The Android haptic constant for [haptic] on [sdkInt], with API 30+/34+ variants and fallbacks. */
@SuppressLint("NewApi")
fun sideravenHapticConstant(
    haptic: SideravenHaptic,
    sdkInt: Int = Build.VERSION.SDK_INT,
): Int =
    when (haptic) {
        SideravenHaptic.Pickup,
        SideravenHaptic.Confirm,
        ->
            if (sdkInt >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.CONFIRM
            } else {
                HapticFeedbackConstants.LONG_PRESS
            }
        SideravenHaptic.Reject ->
            if (sdkInt >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.REJECT
            } else {
                HapticFeedbackConstants.LONG_PRESS
            }
        SideravenHaptic.Tick ->
            if (sdkInt >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                HapticFeedbackConstants.SEGMENT_TICK
            } else {
                HapticFeedbackConstants.CLOCK_TICK
            }
        SideravenHaptic.ThresholdActivate ->
            when {
                sdkInt >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE
                sdkInt >= Build.VERSION_CODES.R -> HapticFeedbackConstants.CONFIRM
                else -> HapticFeedbackConstants.LONG_PRESS
            }
        SideravenHaptic.ThresholdDeactivate ->
            when {
                sdkInt >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> HapticFeedbackConstants.GESTURE_THRESHOLD_DEACTIVATE
                sdkInt >= Build.VERSION_CODES.R -> HapticFeedbackConstants.CONFIRM
                else -> HapticFeedbackConstants.LONG_PRESS
            }
        SideravenHaptic.Release ->
            if (sdkInt >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                HapticFeedbackConstants.GESTURE_END
            } else {
                HapticFeedbackConstants.CLOCK_TICK
            }
    }

/** The Android haptic constant for a Compose [HapticFeedbackType], using the shared vocabulary. */
@SuppressLint("NewApi")
fun sideravenHapticConstant(
    type: HapticFeedbackType,
    sdkInt: Int = Build.VERSION.SDK_INT,
): Int =
    when {
        type == HapticFeedbackType.LongPress -> sideravenHapticConstant(SideravenHaptic.Pickup, sdkInt)
        type == HapticFeedbackType.Confirm -> sideravenHapticConstant(SideravenHaptic.Confirm, sdkInt)
        type == HapticFeedbackType.Reject -> sideravenHapticConstant(SideravenHaptic.Reject, sdkInt)
        type == HapticFeedbackType.SegmentTick -> sideravenHapticConstant(SideravenHaptic.Tick, sdkInt)
        type == HapticFeedbackType.SegmentFrequentTick ->
            if (sdkInt >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
            } else {
                HapticFeedbackConstants.CLOCK_TICK
            }
        type == HapticFeedbackType.GestureThresholdActivate ->
            sideravenHapticConstant(SideravenHaptic.ThresholdActivate, sdkInt)
        type == HapticFeedbackType.GestureEnd -> sideravenHapticConstant(SideravenHaptic.Release, sdkInt)
        type == HapticFeedbackType.ContextClick -> HapticFeedbackConstants.CONTEXT_CLICK
        type == HapticFeedbackType.KeyboardTap -> HapticFeedbackConstants.KEYBOARD_TAP
        type == HapticFeedbackType.VirtualKey -> HapticFeedbackConstants.VIRTUAL_KEY
        type == HapticFeedbackType.TextHandleMove -> HapticFeedbackConstants.TEXT_HANDLE_MOVE
        type == HapticFeedbackType.ToggleOn ->
            if (sdkInt >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                HapticFeedbackConstants.TOGGLE_ON
            } else {
                HapticFeedbackConstants.CONFIRM
            }
        type == HapticFeedbackType.ToggleOff ->
            if (sdkInt >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                HapticFeedbackConstants.TOGGLE_OFF
            } else {
                HapticFeedbackConstants.CLOCK_TICK
            }
        else -> HapticFeedbackConstants.NO_HAPTICS
    }

/** Maps the divider handle's vocabulary onto the shared Sideraven vocabulary. */
fun SplitDividerHaptic.toSideravenHaptic(): SideravenHaptic =
    when (this) {
        SplitDividerHaptic.DragTick -> SideravenHaptic.Tick
        SplitDividerHaptic.EdgeThreshold -> SideravenHaptic.ThresholdDeactivate
        SplitDividerHaptic.LongPress -> SideravenHaptic.Pickup
    }

/** Android-view haptic dispatch through the shared vocabulary and the Haptic feedback setting. */
object SideravenHaptics {
    @SuppressLint("NewApi")
    fun perform(
        view: View,
        haptic: SideravenHaptic,
        enabled: Boolean = PreferencesSidebarModeStore.get(view.context).haptics.value,
        sdkInt: Int = Build.VERSION.SDK_INT,
    ) {
        if (!enabled) return
        val constant = sideravenHapticConstant(haptic, sdkInt)
        if (constant != HapticFeedbackConstants.NO_HAPTICS) {
            ViewCompat.performHapticFeedback(view, constant)
        }
    }
}

/**
 * Compose [HapticFeedback] adapter: maps the app's [HapticFeedbackType] calls to the shared Android
 * constants, and stays silent when [enabled] is false.
 */
class SideravenHapticFeedback(
    private val view: View,
    private val enabled: Boolean = true,
    private val sdkInt: Int = Build.VERSION.SDK_INT,
) : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
        if (!enabled) return
        val constant = sideravenHapticConstant(hapticFeedbackType, sdkInt)
        if (constant != HapticFeedbackConstants.NO_HAPTICS) {
            ViewCompat.performHapticFeedback(view, constant)
        }
    }
}

/** Maps a Compose haptic type to the shared vocabulary. */
fun HapticFeedbackType.toSideravenHaptic(): SideravenHaptic =
    when {
        this == HapticFeedbackType.LongPress -> SideravenHaptic.Pickup
        this == HapticFeedbackType.Confirm -> SideravenHaptic.Confirm
        this == HapticFeedbackType.Reject -> SideravenHaptic.Reject
        this == HapticFeedbackType.SegmentTick -> SideravenHaptic.Tick
        this == HapticFeedbackType.SegmentFrequentTick -> SideravenHaptic.Tick
        this == HapticFeedbackType.GestureThresholdActivate -> SideravenHaptic.ThresholdActivate
        this == HapticFeedbackType.GestureEnd -> SideravenHaptic.Release
        else -> SideravenHaptic.Tick
    }

/** Haptic feedback that does nothing (Haptic feedback off). */
internal object NoHaptics : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) = Unit
}

/** The root provider for Sideraven Compose surfaces: shared constants and the Haptic feedback setting. */
@Composable
fun SideravenHapticsHost(content: @Composable () -> Unit) {
    val haptics = rememberSideravenHapticFeedback()
    CompositionLocalProvider(LocalHapticFeedback provides haptics, content = content)
}

/** Remembers the Sideraven [HapticFeedback] for this window, live with the Haptic feedback setting. */
@Composable
fun rememberSideravenHapticFeedback(): HapticFeedback {
    val view = LocalView.current
    val context = LocalContext.current
    val store = remember(context) { PreferencesSidebarModeStore.get(context) }
    val enabled by store.haptics.collectAsState()
    return remember(view, enabled) {
        if (enabled) SideravenHapticFeedback(view) else NoHaptics
    }
}
