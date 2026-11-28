/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.content.Context
import androidx.preference.Preference
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import pt.dweep.sideraven.settings.SettingsCategory
import pt.dweep.sideraven.settings.SideravenSettings
import pt.dweep.sideraven.ui.tourModes

/** Tickets 34, 54 and 55: when the tour shows, how it is replayed, and which modes it draws. */
@RunWith(AndroidJUnit4::class)
class SideravenTourTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Before
    fun clear() {
        context.getSharedPreferences(SideravenTour.PREFS, Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun `GIVEN the tour was seen THEN it does not show`() {
        assertFalse(SideravenTour.shouldShow(seen = true, freshInstall = true))
    }

    @Test
    fun `GIVEN an upgrade THEN it does not show`() {
        assertFalse(SideravenTour.shouldShow(seen = false, freshInstall = false))
    }

    @Test
    fun `GIVEN a fresh install and no seen flag THEN it shows`() {
        assertTrue(SideravenTour.shouldShow(seen = false, freshInstall = true))
    }

    @Test
    fun `WHEN the tour is marked seen THEN the flag persists`() {
        SideravenTour.markSeen(context)

        assertTrue(SideravenTour.hasSeen(context))
    }

    @Test
    fun `THEN a phone draws Collapsed and Compact, a tablet all three`() {
        assertEquals(listOf(SidebarMode.Collapsed, SidebarMode.AutoHide), tourModes(phone = true))
        assertEquals(
            listOf(SidebarMode.Persistent, SidebarMode.Collapsed, SidebarMode.AutoHide),
            tourModes(phone = false),
        )
    }

    @Test
    fun `THEN Replay the tour comes first in Sideraven Settings and opens the tour`() {
        var replayed = 0
        val screen = PreferenceManager(context).createPreferenceScreen(context)

        SideravenSettings.installMenu(context, screen, SidebarTier.Tablet, onReplay = { replayed++ }) {}

        val replay = screen.findPreference<Preference>(SideravenSettings.REPLAY_KEY)!!
        val firstCategory = screen.findPreference<Preference>(SideravenSettings.CATEGORY_PREFIX + SettingsCategory.Sidebar.name)!!
        assertTrue(replay.order < firstCategory.order)
        replay.performClick()
        assertEquals(1, replayed)
    }
}
