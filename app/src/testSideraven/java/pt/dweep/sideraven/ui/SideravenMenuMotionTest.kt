/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import pt.dweep.sideraven.AnimationLevel
import pt.dweep.sideraven.SidebarWidth
import pt.dweep.sideraven.theme.SideravenTheme
import pt.dweep.sideraven.ui.menu.SideravenMenuAnchor
import pt.dweep.sideraven.ui.menu.SideravenMenuCloser
import pt.dweep.sideraven.ui.menu.SideravenMenuDismissDrag
import pt.dweep.sideraven.ui.menu.SideravenMenuForm
import pt.dweep.sideraven.ui.menu.SideravenMenuItem
import pt.dweep.sideraven.ui.menu.SideravenMenuMotionHost
import pt.dweep.sideraven.ui.menu.SideravenMenuOrigin
import pt.dweep.sideraven.ui.menu.SideravenMenuPanel
import pt.dweep.sideraven.ui.menu.SideravenMenuSheet
import pt.dweep.sideraven.ui.menu.sideravenMenuOrigin
import pt.dweep.sideraven.ui.menu.sideravenMenuPanelScale

/** Ticket 21a: the 3-dot panel grows from its button, responds at once and only phones swipe down. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w1280dp-h800dp")
class SideravenMenuMotionTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `the pivot sits at the panel corner nearest the button`() {
        val toolbarTopRight =
            sideravenMenuOrigin(
                panelX = 700,
                panelY = 116,
                panelWidthPx = 560,
                panelHeightPx = 800,
                anchor = SideravenMenuAnchor(left = 1180, top = 20, right = 1244, bottom = 68),
            )
        assertTrue(toolbarTopRight.x > 0.85f)
        assertEquals(0f, toolbarTopRight.y, 0.01f)

        val toolbarBottomRight =
            sideravenMenuOrigin(
                panelX = 700,
                panelY = 160,
                panelWidthPx = 560,
                panelHeightPx = 600,
                anchor = SideravenMenuAnchor(left = 1180, top = 1450, right = 1244, bottom = 1500),
            )
        assertTrue(toolbarBottomRight.x > 0.85f)
        assertEquals(1f, toolbarBottomRight.y, 0.01f)

        val sidebarLeft =
            sideravenMenuOrigin(
                panelX = 100,
                panelY = 700,
                panelWidthPx = 560,
                panelHeightPx = 800,
                anchor = SideravenMenuAnchor(left = 100, top = 1500, right = 196, bottom = 1596),
            )
        assertTrue(sidebarLeft.x < 0.15f)
        assertEquals(1f, sidebarLeft.y, 0.01f)

        val sidebarRight =
            sideravenMenuOrigin(
                panelX = 1200,
                panelY = 700,
                panelWidthPx = 560,
                panelHeightPx = 800,
                anchor = SideravenMenuAnchor(left = 2400, top = 1500, right = 2496, bottom = 1596),
            )
        assertEquals(1f, sidebarRight.x, 0.01f)
        assertEquals(1f, sidebarRight.y, 0.01f)

        val noAnchor = sideravenMenuOrigin(10, 100, 400, 500, anchor = null)
        assertEquals(0.5f, noAnchor.x, 0.01f)
        assertEquals(1f, noAnchor.y, 0.01f)
        assertEquals(SideravenMenuOrigin(0.5f, 1f), noAnchor)
    }

    @Test
    fun `the panel scales from the button only while moving`() {
        assertTrue(sideravenMenuPanelScale(progress = 0f, moves = true) < 1f)
        assertEquals(1f, sideravenMenuPanelScale(progress = 1f, moves = true), 0.0001f)
        assertEquals(1f, sideravenMenuPanelScale(progress = 0f, moves = false), 0.0001f)
    }

    @Test
    fun `tablets never dismiss by drag`() {
        val drag = SideravenMenuDismissDrag(SideravenMenuForm.Tablet, thresholdPx = 100f)

        assertFalse(drag.onAvailableScroll(500f, NestedScrollSource.UserInput))
        assertFalse(drag.onAvailableScroll(500f, NestedScrollSource.UserInput))
    }

    @Test
    fun `phones dismiss only once the leftover downward drag passes the threshold`() {
        val drag = SideravenMenuDismissDrag(SideravenMenuForm.Phone, thresholdPx = 100f)

        assertFalse(drag.onAvailableScroll(60f, NestedScrollSource.UserInput))
        assertFalse(drag.onAvailableScroll(39f, NestedScrollSource.UserInput))
        assertTrue(drag.onAvailableScroll(2f, NestedScrollSource.UserInput))

        drag.reset()
        assertFalse(drag.onAvailableScroll(-50f, NestedScrollSource.UserInput))
        assertFalse(drag.onAvailableScroll(80f, NestedScrollSource.UserInput))
        drag.reset()
        assertFalse(drag.onAvailableScroll(99f, NestedScrollSource.UserInput))
    }

    @Test
    fun `a new down gesture resets the dismiss accumulator before its leftover scroll`() {
        val drag = SideravenMenuDismissDrag(SideravenMenuForm.Phone, thresholdPx = 100f)

        drag.onGestureStart()
        assertFalse(drag.onAvailableScroll(60f, NestedScrollSource.UserInput))
        drag.onGestureStart()
        assertFalse(drag.onAvailableScroll(60f, NestedScrollSource.UserInput))
        assertTrue(drag.onAvailableScroll(45f, NestedScrollSource.UserInput))
    }

    @Test
    fun `the motion host provides the animations setting to the menu`() {
        var level: AnimationLevel? = null
        composeRule.setContent {
            SideravenMenuMotionHost(AnimationLevel.Off) {
                SideravenTheme { level = LocalSidebarMotion.current.level }
            }
        }
        composeRule.waitForIdle()
        assertEquals(AnimationLevel.Off, level)
    }

    @Test
    fun `closing through the closer animates before the routed host action runs`() {
        var dismissed = 0
        var delayed = 0
        var closer: SideravenMenuCloser? = null
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            SideravenTheme {
                Box(Modifier.testTag("sheet")) {
                    val remembered = androidx.compose.runtime.remember { SideravenMenuCloser() }
                    closer = remembered
                    SideravenSheetWithMotion(
                        form = SideravenMenuForm.Tablet,
                        closer = remembered,
                        onDismiss = { dismissed++ },
                    )
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(500)
        closer!!.close { delayed++ }
        composeRule.mainClock.advanceTimeBy(32)
        assertEquals(0, delayed)
        assertEquals(0, dismissed)
        composeRule.mainClock.advanceTimeBy(250)
        assertEquals(1, delayed)
        assertEquals(0, dismissed)
    }

    @Test
    fun `phones dismiss by dragging a non-scrollable panel area when the list is at its end`() {
        var dismissed = 0
        showPanelDragSheet(listAtEnd = { true }) { dismissed++ }
        composeRule.waitForIdle()
        val thresholdPx = with(composeRule.density) { 72.dp.toPx() }

        composeRule.onNodeWithTag("menu.header").performTouchInput {
            swipe(
                start = center,
                end = center + Offset(0f, thresholdPx * 1.2f),
                durationMillis = 200,
            )
        }
        composeRule.waitForIdle()

        assertEquals(1, dismissed)
    }

    @Test
    fun `phones ignore non-scrollable panel drags while the inner list can still scroll`() {
        var dismissed = 0
        showPanelDragSheet(listAtEnd = { false }) { dismissed++ }
        composeRule.waitForIdle()
        val thresholdPx = with(composeRule.density) { 72.dp.toPx() }

        composeRule.onNodeWithTag("menu.header").performTouchInput {
            swipe(
                start = center,
                end = center + Offset(0f, thresholdPx * 1.2f),
                durationMillis = 200,
            )
        }
        composeRule.waitForIdle()

        assertEquals(0, dismissed)
    }

    @Test
    fun `a click works immediately while the panel is still growing out of the button`() {
        var clicks = 0
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CompositionLocalProvider(LocalSidebarMotion provides SidebarMotion(AnimationLevel.Full)) {
                SideravenTheme {
                    Box(Modifier.testTag("sheet")) {
                        SideravenMenuSheet(
                            form = SideravenMenuForm.Tablet,
                            sidebarWidth = SidebarWidth.Compact,
                            anchor = SideravenMenuAnchor(left = 1180, top = 20, right = 1244, bottom = 68),
                            onDismissRequest = {},
                        ) {
                            SideravenMenuPanel(
                                form = SideravenMenuForm.Tablet,
                                modifier = Modifier.testTag("menu.panel"),
                            ) {
                                SideravenMenuItem(text = "Settings", onClick = { clicks++ }, testTag = "menu.row")
                                SideravenMenuItem(text = "Quit", onClick = {})
                            }
                        }
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onNodeWithTag("menu.row").performClick()
        composeRule.mainClock.advanceTimeByFrame()
        assertEquals(1, clicks)

        composeRule.mainClock.advanceTimeBy(1_000)
        assertEquals(1, clicks)
    }

    @Test
    fun `with full motion the panel grows out of the anchor and keeps its anchored corner still`() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CompositionLocalProvider(LocalSidebarMotion provides SidebarMotion(AnimationLevel.Full)) {
                SideravenTheme {
                    Box(Modifier.testTag("sheet")) {
                        SideravenMenuSheet(
                            form = SideravenMenuForm.Tablet,
                            sidebarWidth = SidebarWidth.Compact,
                            anchor = SideravenMenuAnchor(left = 1180, top = 20, right = 1244, bottom = 68),
                            onDismissRequest = {},
                        ) {
                            SideravenMenuPanel(
                                form = SideravenMenuForm.Tablet,
                                modifier = Modifier.testTag("menu.panel"),
                            ) {
                                SideravenMenuItem(text = "Settings", onClick = {})
                                SideravenMenuItem(text = "Quit", onClick = {})
                            }
                        }
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(32)
        val early = composeRule.onNodeWithTag("menu.panel").getUnclippedBoundsInRoot()
        composeRule.mainClock.advanceTimeBy(1_000)
        val settled = composeRule.onNodeWithTag("menu.panel").getUnclippedBoundsInRoot()

        // Opens below a top-right button: the layer scales around the top-right corner, so the
        // left edge starts closer to the button (to the right) and settles back out to its place.
        assertEquals(settled.top.value, early.top.value, 1f)
        assertTrue("panel should grow from the right: $early vs $settled", early.left > settled.left + 2.dp)
        assertEquals(76f, settled.top.value, 2f)
    }

    @Test
    fun `with reduced motion the panel fades without scaling and content grows in place`() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CompositionLocalProvider(LocalSidebarMotion provides SidebarMotion(AnimationLevel.Reduced)) {
                SideravenTheme {
                    Box(Modifier.testTag("sheet")) {
                        SideravenMenuSheet(
                            form = SideravenMenuForm.Tablet,
                            sidebarWidth = SidebarWidth.Compact,
                            anchor = SideravenMenuAnchor(left = 1180, top = 20, right = 1244, bottom = 68),
                            onDismissRequest = {},
                        ) {
                            SideravenMenuPanel(
                                form = SideravenMenuForm.Tablet,
                                modifier = Modifier.testTag("menu.panel"),
                            ) {
                                SideravenMenuItem(text = "Settings", onClick = {})
                                SideravenMenuItem(text = "Quit", onClick = {})
                            }
                        }
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(32)
        val early = composeRule.onNodeWithTag("menu.panel").getUnclippedBoundsInRoot()
        composeRule.mainClock.advanceTimeBy(1_000)
        val settled = composeRule.onNodeWithTag("menu.panel").getUnclippedBoundsInRoot()

        assertEquals(settled.left.value, early.left.value, 1f)
        assertEquals(settled.right.value, early.right.value, 1f)
        assertEquals(settled.top.value, early.top.value, 1f)
        assertEquals(settled.bottom.value, early.bottom.value, 1f)
    }

    @Test
    fun `a top-right panel stays anchored when its rows arrive after the first frame`() {
        var loaded by mutableStateOf(false)
        composeRule.setContent {
            SideravenTheme {
                Box(Modifier.testTag("sheet")) {
                    SideravenMenuSheet(
                        form = SideravenMenuForm.Tablet,
                        sidebarWidth = SidebarWidth.Compact,
                        anchor = SideravenMenuAnchor(left = 1180, top = 20, right = 1244, bottom = 68),
                        onDismissRequest = {},
                    ) {
                        SideravenMenuPanel(
                            form = SideravenMenuForm.Tablet,
                            modifier = Modifier.testTag("menu.panel"),
                        ) {
                            if (loaded) {
                                SideravenMenuItem(text = "Settings", onClick = {})
                                SideravenMenuItem(text = "Quit", onClick = {})
                            }
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        val before = composeRule.onNodeWithTag("menu.panel").getUnclippedBoundsInRoot()
        composeRule.runOnIdle { loaded = true }
        composeRule.waitForIdle()
        val after = composeRule.onNodeWithTag("menu.panel").getUnclippedBoundsInRoot()

        assertEquals(before.top.value, after.top.value, 1f)
        assertEquals(before.right.value, after.right.value, 1f)
        assertTrue(after.bottom > before.bottom)
    }

    private fun showDismissSheet(
        form: SideravenMenuForm,
        listAtEnd: (() -> Boolean)? = null,
        onDismiss: () -> Unit,
    ) {
        composeRule.setContent {
            SideravenTheme {
                Box(Modifier.testTag("sheet")) {
                    SideravenMenuSheet(
                        form = form,
                        sidebarWidth = SidebarWidth.Compact,
                        anchor = null,
                        onDismissRequest = onDismiss,
                        listAtEnd = listAtEnd,
                    ) {
                        SideravenMenuPanel(
                            form = form,
                            modifier = Modifier.testTag("menu.panel"),
                        ) {
                            LazyColumn(
                                modifier = Modifier.fillMaxWidth().height(360.dp).testTag("menu.list"),
                            ) {
                                items((0 until 40).toList()) { index ->
                                    SideravenMenuItem(text = "Row $index", onClick = {}, testTag = "menu.row.$index")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun showPanelDragSheet(
        listAtEnd: () -> Boolean,
        onDismiss: () -> Unit,
    ) {
        composeRule.setContent {
            SideravenTheme {
                Box(Modifier.testTag("sheet")) {
                    SideravenMenuSheet(
                        form = SideravenMenuForm.Phone,
                        sidebarWidth = SidebarWidth.Compact,
                        anchor = null,
                        onDismissRequest = onDismiss,
                        listAtEnd = listAtEnd,
                    ) {
                        SideravenMenuPanel(
                            form = SideravenMenuForm.Phone,
                            modifier = Modifier.testTag("menu.panel"),
                        ) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("menu.header"),
                            )
                            LazyColumn(
                                modifier = Modifier.fillMaxWidth().height(200.dp).testTag("menu.list"),
                            ) {
                                items((0 until 3).toList()) { index ->
                                    SideravenMenuItem(text = "Row $index", onClick = {}, testTag = "menu.row.$index")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun SideravenSheetWithMotion(
        form: SideravenMenuForm,
        closer: SideravenMenuCloser,
        onDismiss: () -> Unit,
    ) {
        SideravenMenuSheet(
            form = form,
            sidebarWidth = SidebarWidth.Compact,
            anchor = SideravenMenuAnchor(left = 1180, top = 20, right = 1244, bottom = 68),
            onDismissRequest = onDismiss,
            closer = closer,
        ) {
            SideravenMenuPanel(
                form = form,
                modifier = Modifier.testTag("menu.panel"),
            ) {
                SideravenMenuItem(text = "Settings", onClick = {})
                SideravenMenuItem(text = "Quit", onClick = {})
            }
        }
    }

    @Test
    fun `phones dismiss by swiping down when the inner list has nothing left to scroll`() {
        var dismissed = 0
        showDismissSheet(SideravenMenuForm.Phone) { dismissed++ }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("menu.panel").performTouchInput {
            swipe(
                start = Offset(centerX, top + 120f),
                end = Offset(centerX, top + 420f),
                durationMillis = 200,
            )
        }
        composeRule.waitForIdle()

        assertEquals(1, dismissed)
    }

    @Test
    fun `two separated sub-threshold downward swipes on a phone do not sum into a dismiss`() {
        var dismissed = 0
        showDismissSheet(SideravenMenuForm.Phone) { dismissed++ }
        composeRule.waitForIdle()
        val thresholdPx = with(composeRule.density) { 72.dp.toPx() }

        repeat(2) {
            composeRule.onNodeWithTag("menu.panel").performTouchInput {
                swipe(
                    start = Offset(centerX, top + 120f),
                    end = Offset(centerX, top + 120f + thresholdPx * 0.9f),
                    durationMillis = 250,
                )
            }
            composeRule.waitForIdle()
        }

        assertEquals(0, dismissed)
    }

    @Test
    fun `phones keep inner scrolling first when the list can still scroll`() {
        var dismissed = 0
        showDismissSheet(SideravenMenuForm.Phone) { dismissed++ }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("menu.list").performScrollToIndex(39)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("menu.panel").performTouchInput {
            swipe(
                start = Offset(centerX, centerY - 60f),
                end = Offset(centerX, centerY + 90f),
                durationMillis = 200,
            )
        }
        composeRule.waitForIdle()

        assertEquals(0, dismissed)
    }

    @Test
    fun `tablets never dismiss by swiping down even with a short list`() {
        var dismissed = 0
        composeRule.setContent {
            SideravenTheme {
                Box(Modifier.testTag("sheet")) {
                    SideravenMenuSheet(
                        form = SideravenMenuForm.Tablet,
                        sidebarWidth = SidebarWidth.Compact,
                        anchor = null,
                        onDismissRequest = { dismissed++ },
                    ) {
                        SideravenMenuPanel(
                            form = SideravenMenuForm.Tablet,
                            modifier = Modifier.testTag("menu.panel"),
                        ) {
                            SideravenMenuItem(text = "Settings", onClick = {})
                            SideravenMenuItem(text = "Quit", onClick = {})
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("menu.panel").performTouchInput { swipeDown() }
        composeRule.waitForIdle()

        assertEquals(0, dismissed)
    }
}
