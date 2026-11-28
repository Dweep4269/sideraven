/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** Ticket 46: the sleeping marks survive a restart. */
@RunWith(AndroidJUnit4::class)
class SleepingTabsStoreTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun `THEN the sleeping set survives a save and load`() {
        SleepingTabsStore.save(context, setOf("a", "b"))
        assertEquals(setOf("a", "b"), SleepingTabsStore.load(context))
    }

    @Test
    fun `THEN an empty set round-trips`() {
        SleepingTabsStore.save(context, emptySet())
        assertEquals(emptySet<String>(), SleepingTabsStore.load(context))
    }
}
