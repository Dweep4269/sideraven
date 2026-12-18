/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import pt.dweep.sideraven.InMemorySidebarModeStore
import pt.dweep.sideraven.SidebarMode
import pt.dweep.sideraven.SidebarUiState
import pt.dweep.sideraven.SidebarWidth
import pt.dweep.sideraven.settings.SidebarPreferences
import pt.dweep.sideraven.theme.SideravenTheme

/** The Sidebar's width, compact, standard or wide. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w1280dp-h800dp")
class SidebarWidthTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `GIVEN a wide Sidebar in Persistent Mode THEN it docks wider, and Collapsed Mode is unchanged`() {
        assertEquals(240.dp, sidebarWidth(SidebarMode.Persistent, SidebarWidth.Compact))
        assertEquals(280.dp, sidebarWidth(SidebarMode.Persistent, SidebarWidth.Standard))
        assertEquals(340.dp, sidebarWidth(SidebarMode.Persistent, SidebarWidth.Wide))
        assertEquals(CollapsedSidebarWidth, sidebarWidth(SidebarMode.Collapsed, SidebarWidth.Wide))

        var docked = 0.dp
        composeRule.setContent {
            SideravenTheme {
                SidebarContent(
                    state = SidebarUiState(isVisible = true, isPrivate = false, tabs = emptyList(), mode = SidebarMode.Persistent, width = SidebarWidth.Wide),
                    onIntent = {},
                    onDockedWidthChanged = { docked = it },
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()

        assertEquals(340f, docked.value, 1f)
    }

    @Test
    fun `WHEN the width setting changes THEN the docked width callback reports the new width after animating`() {
        var state by
            mutableStateOf(
                SidebarUiState(
                    isVisible = true,
                    isPrivate = false,
                    tabs = emptyList(),
                    mode = SidebarMode.Persistent,
                    width = SidebarWidth.Compact,
                ),
            )
        var docked = 0.dp
        composeRule.setContent {
            SideravenTheme {
                SidebarContent(
                    state = state,
                    onIntent = {},
                    onDockedWidthChanged = { docked = it },
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        assertEquals(240f, docked.value, 1f)
        val compactBounds = composeRule.onNodeWithTag(SidebarTestTag.ROOT).getUnclippedBoundsInRoot()
        assertEquals(240f, (compactBounds.right - compactBounds.left).value, 1.5f)

        composeRule.runOnIdle { state = state.copy(width = SidebarWidth.Wide) }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()

        assertEquals(340f, docked.value, 1f)
        val wideBounds = composeRule.onNodeWithTag(SidebarTestTag.ROOT).getUnclippedBoundsInRoot()
        assertEquals(340f, (wideBounds.right - wideBounds.left).value, 1.5f)
    }

    @Test
    fun `THEN labels hide below the title reveal threshold and in Collapsed Mode`() {
        val collapsed = CollapsedSidebarWidth.value
        val expanded = 280f
        val threshold = collapsed + 0.6f * (expanded - collapsed)

        assertEquals(0f, sidebarTitleExpansion(collapsed, expanded), 0.001f)
        assertEquals(1f, sidebarTitleExpansion(expanded, expanded), 0.001f)
        assertEquals(0f, sidebarTitleAlpha(threshold - 0.1f, SidebarMode.Persistent, expanded), 0.001f)
        assertTrue(sidebarTitleAlpha(threshold + 0.1f, SidebarMode.Persistent, expanded) > 0f)
        assertEquals(1f, sidebarTitleAlpha(expanded, SidebarMode.Persistent, expanded), 0.001f)
        assertEquals(0f, sidebarTitleAlpha(expanded, SidebarMode.Collapsed, expanded), 0.001f)
    }

    @Test
    fun `THEN the width is a segmented choice writing the store`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val screen = PreferenceManager(context).createPreferenceScreen(context)
        val store = InMemorySidebarModeStore()

        SidebarPreferences.bindWidth(context, screen, store).choose(SidebarWidth.Wide)

        assertEquals(SidebarWidth.Wide, store.sidebarWidth.value)
    }
}
