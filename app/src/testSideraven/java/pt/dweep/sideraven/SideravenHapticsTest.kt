/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.content.Context
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** Ticket 31: the shared Sideraven haptic vocabulary, its API fallbacks and its silence switch. */
@RunWith(AndroidJUnit4::class)
class SideravenHapticsTest {
    private class RecordingView(context: Context) : View(context) {
        val performed = mutableListOf<Int>()

        override fun performHapticFeedback(feedbackConstant: Int): Boolean {
            performed += feedbackConstant
            return true
        }

        override fun performHapticFeedback(
            feedbackConstant: Int,
            flags: Int,
        ): Boolean {
            performed += feedbackConstant
            return true
        }
    }

    @Test
    fun `THEN the shared vocabulary picks API-appropriate constants with fallbacks`() {
        assertEquals(HapticFeedbackConstants.LONG_PRESS, sideravenHapticConstant(SideravenHaptic.Pickup, sdkInt = 29))
        assertEquals(HapticFeedbackConstants.CONFIRM, sideravenHapticConstant(SideravenHaptic.Pickup, sdkInt = 30))
        assertEquals(HapticFeedbackConstants.CONFIRM, sideravenHapticConstant(SideravenHaptic.Confirm, sdkInt = 34))
        assertEquals(HapticFeedbackConstants.LONG_PRESS, sideravenHapticConstant(SideravenHaptic.Reject, sdkInt = 29))
        assertEquals(HapticFeedbackConstants.REJECT, sideravenHapticConstant(SideravenHaptic.Reject, sdkInt = 30))
        assertEquals(HapticFeedbackConstants.CLOCK_TICK, sideravenHapticConstant(SideravenHaptic.Tick, sdkInt = 33))
        assertEquals(HapticFeedbackConstants.SEGMENT_TICK, sideravenHapticConstant(SideravenHaptic.Tick, sdkInt = 34))
        assertEquals(HapticFeedbackConstants.LONG_PRESS, sideravenHapticConstant(SideravenHaptic.ThresholdActivate, sdkInt = 29))
        assertEquals(HapticFeedbackConstants.CONFIRM, sideravenHapticConstant(SideravenHaptic.ThresholdActivate, sdkInt = 33))
        assertEquals(HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE, sideravenHapticConstant(SideravenHaptic.ThresholdActivate, sdkInt = 34))
        assertEquals(HapticFeedbackConstants.LONG_PRESS, sideravenHapticConstant(SideravenHaptic.ThresholdDeactivate, sdkInt = 29))
        assertEquals(HapticFeedbackConstants.CONFIRM, sideravenHapticConstant(SideravenHaptic.ThresholdDeactivate, sdkInt = 30))
        assertEquals(
            HapticFeedbackConstants.GESTURE_THRESHOLD_DEACTIVATE,
            sideravenHapticConstant(SideravenHaptic.ThresholdDeactivate, sdkInt = 34),
        )
        assertEquals(HapticFeedbackConstants.CLOCK_TICK, sideravenHapticConstant(SideravenHaptic.Release, sdkInt = 33))
        assertEquals(HapticFeedbackConstants.GESTURE_END, sideravenHapticConstant(SideravenHaptic.Release, sdkInt = 34))
    }

    @Test
    fun `THEN the divider vocabulary maps onto the shared helper`() {
        assertEquals(SideravenHaptic.Tick, SplitDividerHaptic.DragTick.toSideravenHaptic())
        assertEquals(SideravenHaptic.ThresholdDeactivate, SplitDividerHaptic.EdgeThreshold.toSideravenHaptic())
        assertEquals(SideravenHaptic.Pickup, SplitDividerHaptic.LongPress.toSideravenHaptic())
        assertEquals(
            HapticFeedbackConstants.GESTURE_THRESHOLD_DEACTIVATE,
            sideravenHapticConstant(SplitDividerHaptic.EdgeThreshold.toSideravenHaptic(), sdkInt = 34),
        )
        assertEquals(
            HapticFeedbackConstants.SEGMENT_TICK,
            sideravenHapticConstant(SplitDividerHaptic.DragTick.toSideravenHaptic(), sdkInt = 34),
        )
    }

    @Test
    fun `THEN Compose haptic types use the same Android constants`() {
        assertEquals(
            HapticFeedbackConstants.CONFIRM,
            sideravenHapticConstant(HapticFeedbackType.LongPress, sdkInt = 34),
        )
        assertEquals(
            HapticFeedbackConstants.SEGMENT_TICK,
            sideravenHapticConstant(HapticFeedbackType.SegmentTick, sdkInt = 34),
        )
        assertEquals(
            HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE,
            sideravenHapticConstant(HapticFeedbackType.GestureThresholdActivate, sdkInt = 34),
        )
        assertEquals(
            HapticFeedbackConstants.CONFIRM,
            sideravenHapticConstant(HapticFeedbackType.Confirm, sdkInt = 33),
        )
        assertEquals(
            HapticFeedbackConstants.REJECT,
            sideravenHapticConstant(HapticFeedbackType.Reject, sdkInt = 33),
        )
        assertEquals(
            HapticFeedbackConstants.GESTURE_END,
            sideravenHapticConstant(HapticFeedbackType.GestureEnd, sdkInt = 34),
        )
    }

    @Test
    fun `WHEN Haptic feedback is off THEN the helper and the mute object perform nothing`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val view = RecordingView(context)
        val silent = SideravenHapticFeedback(view, enabled = false, sdkInt = 34)

        silent.performHapticFeedback(HapticFeedbackType.LongPress)
        SideravenHaptics.perform(view, SideravenHaptic.Confirm, enabled = false)
        NoHaptics.performHapticFeedback(HapticFeedbackType.LongPress)

        assertEquals(emptyList<Int>(), view.performed)
    }

    @Test
    fun `WHEN the Haptic feedback setting is off THEN the view helper is silent`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = PreferencesSidebarModeStore.get(context)
        val prior = store.haptics.value
        try {
            store.haptics.set(false)
            val view = RecordingView(context)

            SideravenHaptics.perform(view, SideravenHaptic.Confirm)

            assertEquals(emptyList<Int>(), view.performed)
        } finally {
            store.haptics.set(prior)
        }
    }

    @Test
    fun `WHEN Haptic feedback is on THEN the feedback adapter performs the shared constant`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val view = RecordingView(context)
        val feedback = SideravenHapticFeedback(view, enabled = true, sdkInt = 34)

        feedback.performHapticFeedback(HapticFeedbackType.LongPress)
        SideravenHaptics.perform(view, SideravenHaptic.ThresholdDeactivate, enabled = true, sdkInt = 34)

        assertEquals(
            listOf(HapticFeedbackConstants.CONFIRM, HapticFeedbackConstants.GESTURE_THRESHOLD_DEACTIVATE),
            view.performed,
        )
    }
}
