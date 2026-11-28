/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.content.Context
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import mozilla.components.browser.state.action.CustomTabListAction
import mozilla.components.browser.state.action.TabListAction
import mozilla.components.browser.state.state.createCustomTab
import mozilla.components.browser.state.state.createTab
import mozilla.components.browser.state.store.BrowserStore
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import pt.dweep.sideraven.settings.SidebarPreferences

/** New tabs appear at the top or the bottom of the Tab List. */
@RunWith(AndroidJUnit4::class)
class NewTabPositionTest {
    private fun tabListAfterOpening(position: NewTabPosition): List<String> {
        val store = BrowserStore(middleware = listOf(NewTabPositionMiddleware { position }))
        listOf("first", "second", "third").forEach { id ->
            store.dispatch(TabListAction.AddTabAction(createTab("https://$id.example", id = id)))
        }
        return store.state.toSidebarUiState(isPrivate = false, tier = SidebarTier.Tablet, screen = SidebarScreen.Browser).tabs.map { it.id }
    }

    @Test
    fun `THEN new tabs appear at the top, or at the bottom when chosen`() {
        assertEquals(listOf("third", "second", "first"), tabListAfterOpening(NewTabPosition.Top))
        assertEquals(listOf("first", "second", "third"), tabListAfterOpening(NewTabPosition.Bottom))
    }

    @Test
    fun `WHEN a Custom Tab is opened in the browser THEN it lands at the chosen end too`() {
        val store = BrowserStore(middleware = listOf(NewTabPositionMiddleware { NewTabPosition.Bottom }))
        listOf("first", "second").forEach { id ->
            store.dispatch(TabListAction.AddTabAction(createTab("https://$id.example", id = id)))
        }
        store.dispatch(CustomTabListAction.AddCustomTabAction(createCustomTab("https://custom.example", id = "custom")))
        store.dispatch(CustomTabListAction.TurnCustomTabIntoNormalTabAction("custom"))

        val listed =
            store.state.toSidebarUiState(isPrivate = false, tier = SidebarTier.Tablet, screen = SidebarScreen.Browser).tabs.map { it.id }
        // "Open in Sideraven" migrates the Custom Tab without an AddTabAction; Bottom still holds.
        assertEquals(listOf("first", "second", "custom"), listed)
    }

    @Test
    fun `THEN the position is a segmented choice writing the store`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val screen = PreferenceManager(context).createPreferenceScreen(context)
        val store = InMemorySidebarModeStore()

        SidebarPreferences.bindNewTabPosition(context, screen, store).choose(NewTabPosition.Bottom)

        assertEquals(NewTabPosition.Bottom, store.newTabPosition.value)
    }
}
