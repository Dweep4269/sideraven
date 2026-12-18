/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.content.Context
import android.view.View
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.lang.reflect.Proxy
import mozilla.components.concept.toolbar.ScrollableToolbar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Ticket 52: SplitToolbarMotion drives phone splits and restores Fenix's toolbar/swipe behaviors. */
@RunWith(AndroidJUnit4::class)
class SplitToolbarMotionViewTest {
    private fun toolbarView(context: Context): View =
        View(context).apply {
            layoutParams =
                CoordinatorLayout.LayoutParams(200, 64).apply {
                    behavior = object : CoordinatorLayout.Behavior<View>() {}
                }
        }

    private fun fakeToolbar(): ScrollableToolbar =
        Proxy.newProxyInstance(
            ScrollableToolbar::class.java.classLoader,
            arrayOf(ScrollableToolbar::class.java),
        ) { _, _, _ -> null } as ScrollableToolbar

    @Test
    fun `GIVEN a phone split THEN the dynamic toolbar takes over and restores Fenix behaviors on exit`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val savedToolbarBehavior = object : CoordinatorLayout.Behavior<View>() {}
        val savedSwipeBehavior = object : CoordinatorLayout.Behavior<View>() {}
        val toolbar =
            View(context).apply {
                layoutParams =
                    CoordinatorLayout.LayoutParams(200, 64).apply {
                        behavior = savedToolbarBehavior
                    }
            }
        val swipeRefresh =
            View(context).apply {
                layoutParams =
                    CoordinatorLayout.LayoutParams(360, 800).apply {
                        behavior = savedSwipeBehavior
                    }
            }
        var changes = 0
        val motion =
            SplitToolbarMotion(
                swipeRefresh = swipeRefresh,
                animations = { AnimationLevel.Off },
                paneUnderTouch = { _, _ -> 0 },
                canScrollPane = { true },
                onChanged = { changes++ },
            )

        assertTrue(motion.activate(toolbar, fakeToolbar(), SplitToolbarPosition.Top, 64))
        assertTrue(motion.isActive)
        assertNull((swipeRefresh.layoutParams as CoordinatorLayout.LayoutParams).behavior)
        assertEquals(64f, motion.geometry()!!.cardTranslationY, 0.001f)
        assertEquals(64, motion.geometry()!!.maxHeight)
        assertTrue(changes > 0)

        motion.deactivate(restoreSwipeBehavior = splitToolbarRestoreSwipeBehavior(toolbarHidden = false))
        assertFalse(motion.isActive)
        assertSame(savedToolbarBehavior, (toolbar.layoutParams as CoordinatorLayout.LayoutParams).behavior)
        assertSame(savedSwipeBehavior, (swipeRefresh.layoutParams as CoordinatorLayout.LayoutParams).behavior)
    }

    @Test
    fun `GIVEN a phone split with the bottom floating toolbar THEN panes stay full height and swipe behavior restores`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val savedSwipeBehavior = object : CoordinatorLayout.Behavior<View>() {}
        val toolbar = toolbarView(context)
        val swipeRefresh =
            View(context).apply {
                layoutParams =
                    CoordinatorLayout.LayoutParams(360, 800).apply {
                        behavior = savedSwipeBehavior
                    }
            }
        val motion =
            SplitToolbarMotion(
                swipeRefresh = swipeRefresh,
                animations = { AnimationLevel.Off },
                paneUnderTouch = { _, _ -> 0 },
                canScrollPane = { true },
                onChanged = {},
            )

        assertTrue(motion.activate(toolbar, fakeToolbar(), SplitToolbarPosition.Bottom, 64))
        assertEquals(0f, motion.geometry()!!.cardTranslationY, 0.001f)
        assertEquals(0, motion.geometry()!!.verticalClipping)
        assertNull((swipeRefresh.layoutParams as CoordinatorLayout.LayoutParams).behavior)

        motion.deactivate(restoreSwipeBehavior = splitToolbarRestoreSwipeBehavior(toolbarHidden = false))
        assertSame(savedSwipeBehavior, (swipeRefresh.layoutParams as CoordinatorLayout.LayoutParams).behavior)
    }

    @Test
    fun `WHEN the Sidebar address bar hides Fenix toolbar THEN deactivating leaves swipe behavior off`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val savedSwipeBehavior = object : CoordinatorLayout.Behavior<View>() {}
        val toolbar = toolbarView(context)
        val swipeRefresh =
            View(context).apply {
                layoutParams =
                    CoordinatorLayout.LayoutParams(360, 800).apply {
                        behavior = savedSwipeBehavior
                    }
            }
        val motion =
            SplitToolbarMotion(
                swipeRefresh = swipeRefresh,
                animations = { AnimationLevel.Off },
                paneUnderTouch = { _, _ -> 0 },
                canScrollPane = { true },
                onChanged = {},
            )

        assertTrue(motion.activate(toolbar, fakeToolbar(), SplitToolbarPosition.Top, 64))
        motion.deactivate(restoreSwipeBehavior = splitToolbarRestoreSwipeBehavior(toolbarHidden = true))
        assertNull((swipeRefresh.layoutParams as CoordinatorLayout.LayoutParams).behavior)
    }
}
