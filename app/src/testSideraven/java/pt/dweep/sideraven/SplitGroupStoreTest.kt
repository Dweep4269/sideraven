/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/** The split group survives process death and restart in Sideraven's preference store. */
@RunWith(AndroidJUnit4::class)
class SplitGroupStoreTest {
    private class FakePrefs : SettingsBackend {
        val values = mutableMapOf<String, Any>()

        override fun getBoolean(
            key: String,
            default: Boolean,
        ) = values[key] as? Boolean ?: default

        override fun putBoolean(
            key: String,
            value: Boolean,
        ) {
            values[key] = value
        }

        override fun getString(key: String): String? = values[key] as? String

        override fun putString(
            key: String,
            value: String,
        ) {
            values[key] = value
        }
    }

    @Test
    fun `THEN a group with its panes, orientation and ratio survives a round trip through fake prefs`() {
        val prefs = FakePrefs()
        val group = SplitGroup(listOf("a", "b"), SplitOrientation.Vertical, 0.62f)

        SplitGroupStore(prefs).group.set(group)

        assertEquals(group, SplitGroupStore(prefs).group.value)
    }

    @Test
    fun `WHEN equal split ratios are requested THEN the boundaries are evenly spaced cumulative fractions`() {
        assertEquals(listOf(0.5f), equalSplitRatios(2))
        assertEquals(listOf(1f / 3f, 2f / 3f), equalSplitRatios(3))
    }

    @Test
    fun `THEN saving no group clears the stored group`() {
        val prefs = FakePrefs()
        SplitGroupStore(prefs).group.set(SplitGroup(listOf("a", "b")))

        SplitGroupStore(prefs).group.set(null)

        assertNull(SplitGroupStore(prefs).group.value)
    }

    @Test
    fun `THEN a corrupted stored value loads as no group`() {
        val prefs = FakePrefs()
        val store = SplitGroupStore(prefs)
        store.group.set(SplitGroup(listOf("a", "b")))
        val key = prefs.values.keys.single()
        prefs.putString(key, "{not json")

        assertNull(SplitGroupStore(prefs).group.value)
    }

    @Test
    fun `THEN a three-pane group with its per-boundary ratios and orientation survives a round trip`() {
        val prefs = FakePrefs()
        val group = SplitGroup(listOf("a", "b", "c"), SplitOrientation.Vertical, listOf(0.3f, 0.7f))

        SplitGroupStore(prefs).group.set(group)

        assertEquals(group, SplitGroupStore(prefs).group.value)
    }

    @Test
    fun `THEN an old stored pair with a single ratio migrates to a one-boundary ratios list`() {
        val prefs = FakePrefs()
        prefs.putString(
            "split_group",
            """{"paneIds":["a","b"],"orientation":"Vertical","ratio":0.62}""",
        )

        val restored = SplitGroupStore(prefs).group.value!!

        assertEquals(listOf("a", "b"), restored.paneIds)
        assertEquals(SplitOrientation.Vertical, restored.orientation)
        assertEquals(listOf(0.62f), restored.ratios)
        assertEquals(0.62f, restored.ratio, 0.001f)
    }

    @Test
    fun `THEN an invalid three-pane ratio list loads as equal splits`() {
        val prefs = FakePrefs()
        prefs.putString(
            "split_group",
            """{"paneIds":["a","b","c"],"orientation":"Horizontal","ratios":[0.8]}""",
        )

        val restored = SplitGroupStore(prefs).group.value!!

        assertEquals(equalSplitRatios(3), restored.ratios)
    }

    @Test
    fun `THEN corrupt or out-of-range pane lists and ratios load safely as no group or equal splits`() {
        val cases =
            listOf(
                """{"paneIds":["a"],"orientation":"Horizontal","ratios":[]}""",
                """{"paneIds":["a","b","c","d"]}""",
                """{"paneIds":["a","a"]}""",
                """{"paneIds":["a",""],"ratios":[0.5]}""",
                """{"paneIds":"not-an-array"}""",
                """{"paneIds":[1,2]}""",
                """{}""",
            )
        for (raw in cases) {
            val prefs = FakePrefs()
            prefs.putString("split_group", raw)
            assertNull(raw, SplitGroupStore(prefs).group.value)
        }

        listOf(
            """{"paneIds":["a","b"],"orientation":"Horizontal","ratios":[-1.0]}""",
            """{"paneIds":["a","b"],"orientation":"Horizontal","ratios":[1.0]}""",
            """{"paneIds":["a","b"],"orientation":"Horizontal","ratios":["NaN"]}""",
            """{"paneIds":["a","b"],"orientation":"Horizontal","ratios":[null]}""",
            """{"paneIds":["a","b","c"],"orientation":"Vertical","ratios":[0.7,0.3]}""",
            """{"paneIds":["a","b","c"],"orientation":"Vertical","ratios":[0.2,0.2]}""",
            """{"paneIds":["a","b","c"],"orientation":"Vertical","ratios":["NaN",0.5]}""",
        ).forEach { raw ->
            val prefs = FakePrefs()
            prefs.putString("split_group", raw)
            val restored = SplitGroupStore(prefs).group.value!!
            val paneCount = if (restored.paneIds.size == 2) 2 else 3
            assertEquals(raw, equalSplitRatios(paneCount), restored.ratios)
            restored.ratios.zipWithNext().forEach { (left, right) ->
                assert(left > 0f && left < right && right < 1f)
            }
        }
    }

    @Test
    fun `THEN unknown orientation falls back to horizontal while preserving panes and ratios`() {
        val prefs = FakePrefs()
        prefs.putString(
            "split_group",
            """{"paneIds":["a","b"],"orientation":"Diagonal","ratios":[0.75]}""",
        )

        val restored = SplitGroupStore(prefs).group.value!!

        assertEquals(listOf("a", "b"), restored.paneIds)
        assertEquals(SplitOrientation.Horizontal, restored.orientation)
        assertEquals(listOf(0.75f), restored.ratios)
    }

    @Test
    fun `THEN the stored group survives real SharedPreferences`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("sideraven_split_test", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val group = SplitGroup(listOf("a", "b"), SplitOrientation.Vertical, 0.62f)

        SplitGroupStore(PreferencesSettingsBackend(prefs)).group.set(group)

        val reloaded = SplitGroupStore(PreferencesSettingsBackend(prefs))
        assertEquals(group, reloaded.group.value)
        prefs.edit().clear().commit()
    }
}
