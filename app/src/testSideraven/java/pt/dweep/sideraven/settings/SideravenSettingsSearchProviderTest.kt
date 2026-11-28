/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.settings

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.fenix.settings.settingssearch.DefaultFenixSettingsIndexer
import org.mozilla.fenix.settings.settingssearch.PreferenceFileInformation
import pt.dweep.sideraven.InMemorySidebarModeStore
import pt.dweep.sideraven.SidebarTier

/** Ticket 35: Sideraven's rows inside Fenix's own settings index and query. */
@RunWith(AndroidJUnit4::class)
class SideravenSettingsSearchProviderTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val provider = SideravenSettingsSearchProvider(SidebarTier.Tablet, InMemorySidebarModeStore())

    private fun indexer() =
        DefaultFenixSettingsIndexer(
            context = context,
            preferenceFileInformationList = emptyList(),
            additionalProviders = listOf(provider),
        )

    @Test
    fun `WHEN the shared indexer searches for sleep THEN the Auto-Sleep row is found`() = runTest {
        val indexer = indexer()
        indexer.indexAllSettings()

        val results = indexer.getSettingsWithQuery("sleep")

        assertTrue(results.any { it.preferenceKey == "Tabs:${SidebarPreferences.SLEEP_TIMER_KEY}" })
    }

    @Test
    fun `THEN a keyword finds a row whose title uses other words`() = runTest {
        val indexer = indexer()
        indexer.indexAllSettings()

        val results = indexer.getSettingsWithQuery("memory")

        assertTrue(results.any { it.preferenceKey.endsWith(SidebarPreferences.SLEEP_TIMER_KEY) })
    }

    @Test
    fun `THEN every word must match, in any order`() = runTest {
        val indexer = indexer()
        indexer.indexAllSettings()

        assertTrue(indexer.getSettingsWithQuery("swipe close").any { it.preferenceKey.endsWith(SidebarPreferences.SWIPE_TO_CLOSE_KEY) })
        assertTrue(indexer.getSettingsWithQuery("close swipe").any { it.preferenceKey.endsWith(SidebarPreferences.SWIPE_TO_CLOSE_KEY) })
        assertTrue(indexer.getSettingsWithQuery("swipe corner").isEmpty())
    }

    @Test
    fun `THEN every item points at Sideraven and carries the category in its key`() {
        val items = provider.getSearchItems(context)

        assertTrue(items.isNotEmpty())
        assertTrue(items.all { it.preferenceFileInformation == PreferenceFileInformation.SideravenPreferences })
        assertTrue(items.all { SideravenSettings.categoryOf(it.preferenceKey) != null })
    }
}
