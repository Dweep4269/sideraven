/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ticket 41: a scroll can never close a tab, and a close needs a clear horizontal intent. */
class SwipeToCloseGestureTest {
    @Test
    fun `WHEN a scroll drifts sideways at touch slop THEN it is a scroll, never a swipe`() {
        assertEquals(CloseGestureKind.Scroll, closeGestureKind(dx = 6f, dy = 28f, slopPx = 8f))
    }

    @Test
    fun `WHEN the movement is diagonal THEN it is not clearly horizontal`() {
        assertEquals(CloseGestureKind.Scroll, closeGestureKind(dx = 10f, dy = 10f, slopPx = 8f))
    }

    @Test
    fun `WHEN the movement is clearly horizontal THEN it is a swipe`() {
        assertEquals(CloseGestureKind.Swipe, closeGestureKind(dx = 30f, dy = 4f, slopPx = 8f))
    }

    @Test
    fun `WHEN the finger is still inside touch slop THEN nothing is decided`() {
        assertEquals(CloseGestureKind.None, closeGestureKind(dx = 3f, dy = 3f, slopPx = 8f))
    }

    @Test
    fun `WHEN the finger armed the distance THEN letting go closes`() {
        assertTrue(closeSwipeCommits(armed = true, towardCloseSpeed = 100f, crossSpeed = 0f))
    }

    @Test
    fun `WHEN the drag is short and slow THEN it springs back`() {
        assertFalse(closeSwipeCommits(armed = false, towardCloseSpeed = 900f, crossSpeed = 0f))
    }

    @Test
    fun `WHEN the release is a fast horizontal fling THEN it closes`() {
        assertTrue(closeSwipeCommits(armed = false, towardCloseSpeed = 2600f, crossSpeed = 100f))
    }

    @Test
    fun `WHEN the release is a sideways drift of a scroll THEN the old 1000 px-s no longer closes`() {
        assertFalse(closeSwipeCommits(armed = false, towardCloseSpeed = 1200f, crossSpeed = 200f))
    }

    @Test
    fun `WHEN the fling is mostly vertical THEN it never closes`() {
        assertFalse(closeSwipeCommits(armed = false, towardCloseSpeed = 1200f, crossSpeed = 3000f))
    }

    @Test
    fun `WHEN the fling is fast but diagonal THEN it springs back`() {
        assertFalse(closeSwipeCommits(armed = false, towardCloseSpeed = 2600f, crossSpeed = 2000f))
    }

    @Test
    fun `THEN a swipe arms and disarms once only when crossing the close threshold`() {
        assertEquals(SwipeCloseHaptic.None, swipeCloseArmHaptic(wasArmed = false, raw = -39.9f, widthPx = 100f))
        assertEquals(SwipeCloseHaptic.Arm, swipeCloseArmHaptic(wasArmed = false, raw = -40f, widthPx = 100f))
        assertEquals(SwipeCloseHaptic.None, swipeCloseArmHaptic(wasArmed = true, raw = -45f, widthPx = 100f))
        assertEquals(SwipeCloseHaptic.Disarm, swipeCloseArmHaptic(wasArmed = true, raw = -39.9f, widthPx = 100f))
        assertEquals(SwipeCloseHaptic.None, swipeCloseArmHaptic(wasArmed = false, raw = -10f, widthPx = 100f))
        assertEquals(SwipeCloseHaptic.Disarm, swipeCloseArmHaptic(wasArmed = true, raw = 0f, widthPx = 100f))
        assertEquals(SwipeCloseHaptic.None, swipeCloseArmHaptic(wasArmed = false, raw = 0f, widthPx = 100f))
    }
}
