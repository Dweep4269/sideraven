/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.content.Context
import android.graphics.RectF
import android.os.SystemClock
import android.view.MotionEvent
import androidx.preference.Preference
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import pt.dweep.sideraven.settings.SettingsSearch
import pt.dweep.sideraven.settings.SidebarPreferences

/** Ticket 35: first-use anchored coach-mark gating, cooldown, context skips, anchors and reset. */
@RunWith(AndroidJUnit4::class)
class SideravenTipsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val anchor = TipAnchor(400, 300, 448, 348)
    private val splitContext = TipContext(splitActive = true, canvasActive = true, tabScrubAvailable = true, menuCustomiseAvailable = true)

    @Before
    fun clearTips() {
        context.getSharedPreferences(PrefsTipSeenStore.PREFS, Context.MODE_PRIVATE).edit().clear().commit()
        SideravenTips.detach(SideravenTips.controller)
    }

    @Test
    fun `GIVEN an unseen tip WHEN requested THEN it shows once and is gated by seen state`() {
        var now = 0L
        val scheduler = TipScheduler(now = { now })

        assertTrue(scheduler.request(TipRequest(SideravenTip.SplitDivider, anchor), splitContext))
        assertEquals(SideravenTip.SplitDivider, scheduler.active?.tip)
        assertFalse(scheduler.request(TipRequest(SideravenTip.SplitDivider, anchor), splitContext))

        scheduler.dismiss()
        now += TIP_COOLDOWN_MS + 1
        assertFalse("seen tips never show again", scheduler.request(TipRequest(SideravenTip.SplitDivider, anchor), splitContext))
        assertNull(scheduler.active)
    }

    @Test
    fun `WHEN a tip is active THEN another never stacks and a cooldown follows dismissal`() {
        var now = 0L
        val scheduler = TipScheduler(now = { now })

        assertTrue(scheduler.request(TipRequest(SideravenTip.SplitDivider, anchor), splitContext))
        assertFalse(scheduler.request(TipRequest(SideravenTip.DividerMenu, anchor), splitContext))
        assertEquals(SideravenTip.SplitDivider, scheduler.active?.tip)

        scheduler.dismiss()
        now += 1000L
        assertFalse("cooldown blocks a second tip", scheduler.request(TipRequest(SideravenTip.DividerMenu, anchor), splitContext))
        now += TIP_COOLDOWN_MS
        assertTrue(scheduler.request(TipRequest(SideravenTip.DividerMenu, anchor), splitContext))
        assertEquals(SideravenTip.DividerMenu, scheduler.active?.tip)
    }

    @Test
    fun `WHEN onboarding or the What's New sheet is showing or tips are off THEN tips are skipped`() {
        val scheduler = TipScheduler(now = { 0L })

        assertFalse(scheduler.request(TipRequest(SideravenTip.SplitDivider, anchor), splitContext.copy(tourShowing = true)))
        assertFalse(scheduler.request(TipRequest(SideravenTip.SplitDivider, anchor), splitContext.copy(whatsNewShowing = true)))
        assertFalse(scheduler.request(TipRequest(SideravenTip.SplitDivider, anchor), splitContext.copy(tipsEnabled = false)))
        assertNull(scheduler.active)
        assertTrue(scheduler.seenTips().isEmpty())
    }

    @Test
    fun `WHEN a tip does not apply to the current context THEN it is skipped`() {
        val scheduler = TipScheduler(now = { 0L })

        assertFalse("divider tip needs a split", scheduler.request(TipRequest(SideravenTip.SplitDivider, anchor), TipContext()))
        assertFalse("divider menu tip needs a split", scheduler.request(TipRequest(SideravenTip.DividerMenu, anchor), TipContext()))
        assertFalse(
            "canvas tip waits for the canvas to be active",
            scheduler.request(TipRequest(SideravenTip.CanvasSliver, anchor), TipContext(splitActive = true, canvasActive = false)),
        )
        assertFalse(
            "scrub tip needs a scrollable tab list with scrubbing on",
            scheduler.request(TipRequest(SideravenTip.TabScrub, anchor), TipContext(tabScrubAvailable = false)),
        )
        assertFalse(
            "menu customise tip needs the menu pencil",
            scheduler.request(TipRequest(SideravenTip.MenuCustomise, anchor), TipContext(menuCustomiseAvailable = false)),
        )
        assertTrue(scheduler.seenTips().isEmpty())
    }

    @Test
    fun `WHEN tips are replayed THEN seen state and cooldown clear so tips can show again`() {
        var now = 0L
        val scheduler = TipScheduler(now = { now })
        assertTrue(scheduler.request(TipRequest(SideravenTip.TabScrub, anchor), splitContext))
        scheduler.dismiss()
        now += 10L
        assertFalse(scheduler.request(TipRequest(SideravenTip.TabScrub, anchor), splitContext))

        scheduler.resetSeen()

        assertTrue(scheduler.request(TipRequest(SideravenTip.TabScrub, anchor), splitContext))
    }

    @Test
    fun `WHEN the bubble is anchored above below left or right THEN it stays on screen and points at the target`() {
        // Target low on the screen: the bubble prefers above it.
        val low = TipAnchor(500, 600, 540, 640)
        val above = coachMarkPlacement(low, bubbleWidth = 240, bubbleHeight = 100, screenWidth = 1280, screenHeight = 800, marginPx = 12, gapPx = 14, pointerSizePx = 8)
        assertEquals(CoachMarkSide.Above, above.side)
        assertEquals(400, above.x) // centered on the target
        assertTrue(above.y + 100 <= low.top)
        assertEquals(120, above.pointerOffset)
        assertTrue(above.pointerOffset in 16..(240 - 16))

        // Target high on the screen: the bubble prefers below it.
        val high = TipAnchor(500, 80, 540, 120)
        val below = coachMarkPlacement(high, 240, 100, 1280, 800, 12, 14, 8)
        assertEquals(CoachMarkSide.Below, below.side)
        assertTrue(below.y >= high.bottom)

        // A full-height sliver on the left edge opens the bubble to its right.
        val sliver = TipAnchor(0, 0, 56, 800)
        val right = coachMarkPlacement(sliver, 240, 100, 1280, 800, 12, 14, 8)
        assertEquals(CoachMarkSide.Right, right.side)
        assertTrue(right.x >= sliver.right)
        assertEquals(350, right.y)

        // A sliver on the right edge opens the bubble to its left, clamped inside.
        val rightSliver = TipAnchor(1224, 0, 1280, 800)
        val left = coachMarkPlacement(rightSliver, 240, 100, 1280, 800, 12, 14, 8)
        assertEquals(CoachMarkSide.Left, left.side)
        assertTrue(left.x + 240 <= rightSliver.left)

        // Phone width: near the edge the bubble clamps to the margin and the pointer stays on the bubble.
        val phonePill = TipAnchor(336, 500, 352, 532)
        val phone = coachMarkPlacement(phonePill, 240, 100, 360, 800, 10, 14, 8)
        assertEquals(110, phone.x)
        assertTrue(phone.pointerOffset in 16..(240 - 16))
        assertTrue(phone.x >= 10 && phone.x + 240 <= 360 - 10)
    }

    @Test
    fun `THE touch gate only dispatches events inside the bubble`() {
        val gate = TipTouchGate()
        gate.bubble = RectF(100f, 100f, 200f, 180f)
        val t = SystemClock.uptimeMillis()

        fun event(action: Int, x: Float, y: Float) = MotionEvent.obtain(t, t, action, x, y, 0)

        assertFalse(gate.shouldDispatch(event(MotionEvent.ACTION_DOWN, 20f, 20f)))
        assertTrue(gate.shouldDispatch(event(MotionEvent.ACTION_DOWN, 150f, 140f)))
        assertTrue(gate.shouldDispatch(event(MotionEvent.ACTION_MOVE, 160f, 150f)))
        assertTrue(gate.shouldDispatch(event(MotionEvent.ACTION_UP, 160f, 150f)))
        assertFalse("after lifting, touches outside pass through again", gate.shouldDispatch(event(MotionEvent.ACTION_DOWN, 20f, 20f)))
    }

    @Test
    fun `WHEN the controller loads seen state and replays tips THEN prefs are updated off-main and tips show again`() {
        val store = InMemoryTipSeenStore(setOf(SideravenTip.SplitDivider))
        val controller =
            SideravenTipsController(
                store = store,
                scope = CoroutineScope(Dispatchers.Unconfined),
                ioDispatcher = Dispatchers.Unconfined,
                clock = { 0L },
            )

        controller.request(SideravenTip.SplitDivider, anchor, context = splitContext)
        assertNull(controller.active.value)

        controller.request(SideravenTip.DividerMenu, anchor, context = splitContext)
        assertNotNull(controller.active.value)
        assertTrue(SideravenTip.DividerMenu in store.seen())
        controller.dismiss()

        controller.resetSeen()
        assertTrue(store.seen().isEmpty())
        controller.request(SideravenTip.SplitDivider, anchor, context = splitContext)
        assertEquals(SideravenTip.SplitDivider, controller.active.value?.tip)
    }

    @Test
    fun `WHEN onboarding blocks tips THEN the controller skips them without marking them seen`() {
        val store = InMemoryTipSeenStore()
        val controller =
            SideravenTipsController(
                store = store,
                scope = CoroutineScope(Dispatchers.Unconfined),
                ioDispatcher = Dispatchers.Unconfined,
                onboardingBlocked = { true },
            )

        controller.request(SideravenTip.SplitDivider, anchor, context = splitContext)

        assertNull(controller.active.value)
        assertTrue(store.seen().isEmpty())
    }

    @Test
    fun `THEN the preferences store persists and clears seen tips`() {
        val store = PrefsTipSeenStore(context)
        store.markSeen(SideravenTip.TabScrub)
        store.markSeen(SideravenTip.DividerMenu)
        assertEquals(setOf(SideravenTip.TabScrub, SideravenTip.DividerMenu), store.load())

        store.reset()

        assertTrue(store.load().isEmpty())
    }

    @Test
    fun `THEN Replay tips is searchable in Settings and resets the seen tips`() {
        var replayed = 0
        val screen = PreferenceManager(context).createPreferenceScreen(context)
        SidebarPreferences.install(context, screen, pt.dweep.sideraven.settings.SettingsCategory.LookAndFeel, SidebarTier.Tablet, InMemorySidebarModeStore()) {
            SidebarTier.Tablet
        }
        val row = screen.findPreference<Preference>(SidebarPreferences.TIPS_KEY)
        assertNotNull(row)

        val entries = SettingsSearch.entries(context, SidebarTier.Tablet, InMemorySidebarModeStore())
        val entry = entries.firstOrNull { it.key == SidebarPreferences.TIPS_KEY }
        assertNotNull(entry)
        assertEquals(pt.dweep.sideraven.settings.SettingsCategory.LookAndFeel, entry?.category)
        assertTrue(entry?.keywords?.contains("coach") == true)
        assertTrue(entry?.keywords?.contains("replay") == true)

        // Clicking the row asks the shared tips store to forget its seen state.
        val seen = context.getSharedPreferences(PrefsTipSeenStore.PREFS, Context.MODE_PRIVATE)
        seen.edit().putStringSet(PrefsTipSeenStore.SEEN, setOf(SideravenTip.TabScrub.key)).commit()
        row!!.performClick()
        val deadline = System.currentTimeMillis() + 2000
        while (System.currentTimeMillis() < deadline &&
            seen.getStringSet(PrefsTipSeenStore.SEEN, emptySet())?.isNotEmpty() == true
        ) {
            Thread.sleep(10)
        }
        assertTrue(seen.getStringSet(PrefsTipSeenStore.SEEN, emptySet()).isNullOrEmpty())
        replayed++
        assertEquals(1, replayed)
    }
}
