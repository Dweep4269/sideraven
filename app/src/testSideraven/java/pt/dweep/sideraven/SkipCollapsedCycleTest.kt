/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.content.Context
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.preference.PreferenceManager
import androidx.preference.SwitchPreferenceCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import mozilla.components.browser.state.action.TabListAction
import mozilla.components.browser.state.state.BrowserState
import mozilla.components.browser.state.state.createTab
import mozilla.components.browser.state.store.BrowserStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.fenix.R
import org.robolectric.annotation.Config
import pt.dweep.sideraven.settings.SettingsCategory
import pt.dweep.sideraven.settings.SettingsSearch
import pt.dweep.sideraven.settings.SidebarPreferences
import pt.dweep.sideraven.theme.SideravenTheme
import pt.dweep.sideraven.ui.SidebarContent
import pt.dweep.sideraven.ui.SidebarTestTag

/** Ticket 50: opt-in to skip Collapsed (icons only) when cycling Sidebar Modes. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w1280dp-h800dp")
class SkipCollapsedCycleTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun uiState(
        tier: SidebarTier,
        chosenMode: SidebarMode? = null,
        skipCollapsed: Boolean = false,
        controlPlaces: ControlPlaces = ControlPlaces(),
    ): SidebarUiState {
        val store =
            BrowserStore().apply {
                dispatch(TabListAction.AddTabAction(createTab("https://one.example", id = "1"), select = true))
            }
        return store.state.toSidebarUiState(
            isPrivate = false,
            tier = tier,
            screen = SidebarScreen.Browser,
            chosenMode = chosenMode,
            skipCollapsedInCycle = skipCollapsed,
            controlPlaces = controlPlaces,
        )
    }

    @Test
    fun `GIVEN skipping Collapsed off THEN the tablet and phone cycles keep their current modes`() {
        assertFalse(InMemorySidebarModeStore().skipCollapsedInCycle.value)
        assertEquals(SidebarMode.Collapsed, SidebarMode.next(SidebarMode.Persistent, SidebarTier.Tablet))
        assertEquals(SidebarMode.AutoHide, SidebarMode.next(SidebarMode.Collapsed, SidebarTier.Tablet))
        assertEquals(SidebarMode.Persistent, SidebarMode.next(SidebarMode.AutoHide, SidebarTier.Tablet))
        assertEquals(SidebarMode.AutoHide, SidebarMode.next(SidebarMode.Collapsed, SidebarTier.Phone))
        assertEquals(SidebarMode.Collapsed, SidebarMode.next(SidebarMode.AutoHide, SidebarTier.Phone))
        assertEquals(SidebarMode.AutoHide, SidebarMode.next(SidebarMode.Collapsed, SidebarTier.LargePhone))
    }

    @Test
    fun `WHEN Collapsed is skipped on a tablet THEN the Toggle cycles Expanded and Compact only`() {
        assertTrue(SidebarMode.canSkipCollapsed(SidebarTier.Tablet))
        assertEquals(SidebarMode.AutoHide, SidebarMode.next(SidebarMode.Persistent, SidebarTier.Tablet, skipCollapsed = true))
        assertEquals(SidebarMode.Persistent, SidebarMode.next(SidebarMode.AutoHide, SidebarTier.Tablet, skipCollapsed = true))
        // An explicitly chosen Collapsed still cycles out to the first mode in the skip cycle.
        assertEquals(SidebarMode.Persistent, SidebarMode.next(SidebarMode.Collapsed, SidebarTier.Tablet, skipCollapsed = true))
    }

    @Test
    fun `GIVEN only two modes on a phone tier THEN skipping Collapsed is unavailable and the Toggle still cycles both`() {
        assertFalse(SidebarMode.canSkipCollapsed(SidebarTier.Phone))
        assertFalse(SidebarMode.canSkipCollapsed(SidebarTier.LargePhone))
        assertFalse(SidebarMode.canSkipCollapsed(SidebarTier.None))
        assertEquals(listOf(SidebarMode.Collapsed, SidebarMode.AutoHide), SidebarMode.cycle(SidebarTier.Phone, skipCollapsed = true))
        assertEquals(SidebarMode.AutoHide, SidebarMode.next(SidebarMode.Collapsed, SidebarTier.Phone, skipCollapsed = true))
        assertEquals(SidebarMode.Collapsed, SidebarMode.next(SidebarMode.AutoHide, SidebarTier.Phone, skipCollapsed = true))
        assertEquals(SidebarMode.AutoHide, SidebarMode.next(SidebarMode.Collapsed, SidebarTier.LargePhone, skipCollapsed = true))
    }

    @Test
    fun `WHEN Collapsed is skipped THEN the Toggle and keyboard cycle skip it and stay visible`() {
        val modeStore = InMemorySidebarModeStore().apply { skipCollapsedInCycle.set(true) }
        val handler = SidebarIntentHandler(selectTab = {}, openNewTab = {}, setChosenMode = modeStore.chosenMode::set)

        val persistent = uiState(SidebarTier.Tablet, chosenMode = SidebarMode.Persistent, skipCollapsed = true)
        assertEquals(SidebarMode.AutoHide, persistent.nextMode)
        assertTrue(SidebarControlKind.Toggle in persistent.controls)

        handler.handle(SidebarIntent.ToggleMode, persistent)
        assertEquals(SidebarMode.AutoHide, modeStore.chosenMode.value)
        assertEquals(SidebarMode.Persistent, uiState(SidebarTier.Tablet, modeStore.chosenMode.value, skipCollapsed = true).nextMode)

        var animate: Boolean? = null
        val keyboardHandler =
            SidebarIntentHandler(
                selectTab = {},
                openNewTab = {},
                setChosenMode = modeStore.chosenMode::set,
                setAnimateModeChanges = { animate = it },
            )
        keyboardHandler.handle(SidebarIntent.KeyboardToggleMode, uiState(SidebarTier.Tablet, modeStore.chosenMode.value, skipCollapsed = true))
        assertFalse(animate!!)
        assertEquals(SidebarMode.Persistent, modeStore.chosenMode.value)
    }

    @Test
    fun `GIVEN Collapsed was chosen explicitly THEN it still shows and cycles out when skipped`() {
        val ui = uiState(SidebarTier.Tablet, chosenMode = SidebarMode.Collapsed, skipCollapsed = true)

        assertEquals(SidebarMode.Collapsed, ui.mode)
        assertEquals(SidebarMode.Persistent, ui.nextMode)
        assertTrue(SidebarControlKind.Toggle in ui.controls)
    }

    @Test
    fun `GIVEN Collapsed skipping on a phone THEN the Toggle is never hidden or dead`() {
        val store = InMemorySidebarModeStore()
        val handler = SidebarIntentHandler(selectTab = {}, openNewTab = {}, setChosenMode = store.chosenMode::set)

        val autoHide = uiState(SidebarTier.Phone, chosenMode = null, skipCollapsed = true)
        assertEquals(SidebarMode.AutoHide, autoHide.mode)
        assertEquals(SidebarMode.Collapsed, autoHide.nextMode)
        assertTrue(SidebarControlKind.Toggle in autoHide.controls)
        handler.handle(SidebarIntent.ToggleMode, autoHide)
        assertEquals(SidebarMode.Collapsed, store.chosenMode.value)

        val collapsed = uiState(SidebarTier.Phone, chosenMode = SidebarMode.Collapsed, skipCollapsed = true)
        assertEquals(SidebarMode.Collapsed, collapsed.mode)
        assertEquals(SidebarMode.AutoHide, collapsed.nextMode)
        assertTrue(SidebarControlKind.Toggle in collapsed.controls)
        handler.handle(SidebarIntent.ToggleMode, collapsed)
        assertEquals(SidebarMode.AutoHide, store.chosenMode.value)
    }

    @Test
    fun `THEN the Main Menu mode entry follows the skipped cycle and stays offered on phones`() {
        val tablet =
            uiState(
                SidebarTier.Tablet,
                chosenMode = SidebarMode.Persistent,
                skipCollapsed = true,
                controlPlaces = ControlPlaces(toggle = ControlPlace.InMenu),
            )
        assertEquals(SidebarMode.AutoHide, tablet.nextMode)
        assertTrue(
            SideravenMenuEntry.ChangeSidebarMode in
                sideravenMenuEntries(ControlPlaces(toggle = ControlPlace.InMenu), SidebarMenuInfo(nextMode = tablet.nextMode)),
        )

        val phone =
            uiState(
                SidebarTier.Phone,
                chosenMode = SidebarMode.AutoHide,
                skipCollapsed = true,
                controlPlaces = ControlPlaces(toggle = ControlPlace.InMenu),
            )
        assertEquals(SidebarMode.Collapsed, phone.nextMode)
        assertTrue(
            SideravenMenuEntry.ChangeSidebarMode in
                sideravenMenuEntries(ControlPlaces(toggle = ControlPlace.InMenu), SidebarMenuInfo(nextMode = phone.nextMode)),
        )
    }

    @Test
    fun `GIVEN skip Collapsed on a tablet THEN the Sidebar Toggle renders and sends ToggleMode`() {
        val intents = mutableListOf<SidebarIntent>()
        val state = uiState(SidebarTier.Tablet, chosenMode = SidebarMode.Persistent, skipCollapsed = true)
        composeRule.setContent { SideravenTheme { SidebarContent(state = state, onIntent = { intents += it }) } }

        composeRule.onNodeWithTag(SidebarTestTag.TOGGLE).assertExists().performClick()
        assertEquals(listOf<SidebarIntent>(SidebarIntent.ToggleMode), intents)
    }

    @Test
    fun `THEN skipping Collapsed is off by default persists and survives Backup`() {
        val backend = InMemorySettingsBackend()
        val store = SidebarModeStore(backend)
        assertFalse(store.skipCollapsedInCycle.value)

        store.skipCollapsedInCycle.set(true)
        assertTrue(SidebarModeStore(backend).skipCollapsedInCycle.value)

        val restored = InMemorySidebarModeStore().apply { importSettings(store.exportSettings()) }
        assertTrue(restored.skipCollapsedInCycle.value)
    }

    @Test
    fun `GIVEN a tablet THEN the Mode screen has the skip switch and still offers Collapsed in the picker`() {
        val screen = PreferenceManager(context).createPreferenceScreen(context)
        val store = InMemorySidebarModeStore().apply { skipCollapsedInCycle.set(true) }

        SidebarPreferences.install(context, screen, SettingsCategory.Sidebar, SidebarTier.Tablet, store)

        val preference = screen.findPreference<SwitchPreferenceCompat>(SidebarPreferences.SKIP_COLLAPSED_KEY)
        assertNotNull(preference)
        assertEquals(context.getString(R.string.sideraven_settings_skip_collapsed), preference!!.title)
        preference.onPreferenceChangeListener?.onPreferenceChange(preference, false)
        assertFalse(store.skipCollapsedInCycle.value)

        val picker = SidebarPreferences.bindMode(context, PreferenceManager(context).createPreferenceScreen(context), SidebarTier.Tablet, store)
        assertEquals(listOf(SidebarMode.Persistent, SidebarMode.Collapsed, SidebarMode.AutoHide), picker.offered)
        picker.choose(SidebarMode.Collapsed)
        assertEquals(SidebarMode.Collapsed, store.chosenMode.value)
    }

    @Test
    fun `GIVEN a phone tier THEN the skip switch is hidden because it cannot apply`() {
        listOf(SidebarTier.Phone, SidebarTier.LargePhone).forEach { tier ->
            val screen = PreferenceManager(context).createPreferenceScreen(context)
            SidebarPreferences.install(context, screen, SettingsCategory.Sidebar, tier, InMemorySidebarModeStore())

            assertNull("$tier", screen.findPreference<SwitchPreferenceCompat>(SidebarPreferences.SKIP_COLLAPSED_KEY))
        }
    }

    @Test
    fun `THEN settings search indexes the skip switch with cycle and Collapsed keywords on tablets only`() {
        val tablet = SettingsSearch.entries(context, SidebarTier.Tablet, InMemorySidebarModeStore())
        val entry = tablet.firstOrNull { it.key == SidebarPreferences.SKIP_COLLAPSED_KEY }
        assertNotNull("tablet search entry", entry)
        assertEquals(SettingsCategory.Sidebar, entry!!.category)
        assertEquals(context.getString(R.string.sideraven_settings_skip_collapsed), entry.title)
        assertTrue(entry.keywords.containsAll(listOf("sidebar", "mode", "cycle", "collapsed", "icons", "toggle")))

        val phone = SettingsSearch.entries(context, SidebarTier.Phone, InMemorySidebarModeStore())
        assertTrue(phone.none { it.key == SidebarPreferences.SKIP_COLLAPSED_KEY })
    }
}
