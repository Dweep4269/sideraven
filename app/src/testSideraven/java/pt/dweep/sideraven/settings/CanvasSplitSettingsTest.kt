/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.settings

import android.content.Context
import androidx.preference.Preference
import androidx.preference.PreferenceGroup
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import pt.dweep.sideraven.InMemorySettingsBackend
import pt.dweep.sideraven.InMemorySidebarModeStore
import pt.dweep.sideraven.SidebarModeStore
import pt.dweep.sideraven.SidebarTier
import pt.dweep.sideraven.SplitDividerMenuAction
import pt.dweep.sideraven.SplitDividerMenuCommand
import pt.dweep.sideraven.SplitOrientation
import pt.dweep.sideraven.splitCanvasEnabled
import pt.dweep.sideraven.splitDividerMenuCommand

/** Tickets 30a/33: canvas defaults, stored preferences/backups and removed settings rows/search entries. */
@RunWith(AndroidJUnit4::class)
class CanvasSplitSettingsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun screen() = PreferenceManager(context).createPreferenceScreen(context)

    private fun rows(group: PreferenceGroup): List<Preference> =
        (0 until group.preferenceCount).flatMap { index ->
            val preference = group.getPreference(index)
            if (preference is PreferenceGroup) rows(preference) else listOf(preference)
        }

    @Test
    @Config(qualifiers = "w1280dp-h800dp")
    fun `GIVEN a tablet THEN neither removed canvas settings row is shown`() {
        val store = InMemorySidebarModeStore()
        val page = screen()
        SidebarPreferences.install(context, page, SettingsCategory.Tabs, SidebarTier.Tablet, store)

        val titles = rows(page).mapNotNull { it.title?.toString() }
        assertFalse(titles.any { it.contains("Canvas", ignoreCase = true) })
        assertFalse(titles.contains("Split view"))
    }

    @Test
    @Config(qualifiers = "w360dp-h800dp")
    fun `GIVEN a phone THEN neither removed canvas settings row is shown`() {
        val store = InMemorySidebarModeStore()
        val page = screen()
        SidebarPreferences.install(context, page, SettingsCategory.Tabs, SidebarTier.Phone, store)

        val titles = rows(page).mapNotNull { it.title?.toString() }
        assertFalse(titles.any { it.contains("Canvas", ignoreCase = true) })
        assertFalse(titles.contains("Split view"))
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp")
    fun `THEN settings search has no canvas mode rows even when the stored canvas preferences are on`() {
        val store = InMemorySidebarModeStore()
        store.canvasSplitMode.set(true)
        store.dynamicCanvasSplit.set(true)

        val tabletEntries = SettingsSearch.entries(context, SidebarTier.Tablet, store)
        assertFalse(tabletEntries.any { it.title.contains("Canvas", ignoreCase = true) })
        assertFalse(tabletEntries.any { it.key?.contains("canvas", ignoreCase = true) == true })

        val phoneEntries = SettingsSearch.entries(context, SidebarTier.Phone, store)
        assertFalse(phoneEntries.any { it.title.contains("Canvas", ignoreCase = true) })
        assertFalse(phoneEntries.any { it.key?.contains("canvas", ignoreCase = true) == true })
    }

    @Test
    fun `THEN canvas preferences keep their defaults and phones stay always on horizontally`() {
        val store = SidebarModeStore(InMemorySettingsBackend())
        assertFalse(store.canvasSplitMode.value)
        assertFalse(store.dynamicCanvasSplit.value)
        assertFalse(splitCanvasEnabled(phone = false, setting = store.canvasSplitMode.value))
        assertTrue(splitCanvasEnabled(phone = true, setting = store.canvasSplitMode.value))
    }

    @Test
    fun `WHEN the divider menu toggles canvas THEN horizontal and vertical preferences update independently and persist`() {
        val backend = InMemorySettingsBackend()
        val store = SidebarModeStore(backend)
        val horizontalOn =
            splitDividerMenuCommand(
                SplitDividerMenuAction.CanvasSplit,
                listOf("a", "b"),
                "a",
                phone = false,
                branchOrientation = SplitOrientation.Horizontal,
                canvasOn = store.canvasSplitMode.value,
            ) as SplitDividerMenuCommand.ToggleCanvas
        assertEquals(SplitOrientation.Horizontal, horizontalOn.orientation)
        assertTrue(horizontalOn.enabled)
        store.canvasSplitMode.set(horizontalOn.enabled)
        assertTrue(store.canvasSplitMode.value)
        assertFalse(store.dynamicCanvasSplit.value)

        val verticalOn =
            splitDividerMenuCommand(
                SplitDividerMenuAction.CanvasSplit,
                listOf("a", "b"),
                "a",
                phone = false,
                branchOrientation = SplitOrientation.Vertical,
                canvasOn = store.dynamicCanvasSplit.value,
            ) as SplitDividerMenuCommand.ToggleCanvas
        assertEquals(SplitOrientation.Vertical, verticalOn.orientation)
        assertTrue(verticalOn.enabled)
        store.dynamicCanvasSplit.set(verticalOn.enabled)
        assertTrue(store.dynamicCanvasSplit.value)

        val horizontalOff =
            splitDividerMenuCommand(
                SplitDividerMenuAction.CanvasSplit,
                listOf("a", "b"),
                "a",
                phone = false,
                branchOrientation = SplitOrientation.Horizontal,
                canvasOn = store.canvasSplitMode.value,
            ) as SplitDividerMenuCommand.ToggleCanvas
        assertFalse(horizontalOff.enabled)
        store.canvasSplitMode.set(horizontalOff.enabled)
        assertFalse(store.canvasSplitMode.value)
        assertTrue("vertical canvas stays on independently", store.dynamicCanvasSplit.value)

        val restored = SidebarModeStore(backend)
        assertFalse(restored.canvasSplitMode.value)
        assertTrue(restored.dynamicCanvasSplit.value)
    }

    @Test
    fun `WHEN settings are exported and imported THEN Canvas split mode and Dynamic canvas split are part of the backup`() {
        val source = SidebarModeStore(InMemorySettingsBackend())
        source.canvasSplitMode.set(true)
        source.dynamicCanvasSplit.set(true)
        val json = source.exportSettings()

        val fresh = SidebarModeStore(InMemorySettingsBackend())
        fresh.importSettings(json)

        assertTrue(fresh.canvasSplitMode.value)
        assertTrue(fresh.dynamicCanvasSplit.value)
    }

    @Test
    fun `WHEN both canvas settings are stored THEN a new store over the same backend restores them`() {
        val backend = InMemorySettingsBackend()
        val first = SidebarModeStore(backend)
        first.canvasSplitMode.set(true)
        first.dynamicCanvasSplit.set(true)

        val second = SidebarModeStore(backend)

        assertTrue(second.canvasSplitMode.value)
        assertTrue(second.dynamicCanvasSplit.value)
    }
}
