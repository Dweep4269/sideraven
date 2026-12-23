/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.app.Activity
import android.content.Context
import android.util.Xml
import android.view.KeyEvent
import android.widget.EditText
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.fenix.R
import org.mozilla.fenix.ext.components
import org.mozilla.fenix.perf.HomeActivityRootLinearLayout
import org.robolectric.Robolectric

/** Shortcuts still work while a text field has focus and the keyboard app would get the key first. */
@RunWith(AndroidJUnit4::class)
class ShortcutsPreImeTest {
    private val seenByField = mutableListOf<Int>()

    @Before
    fun setUp() {
        // The root view asks the app for its profiler.
        mockkStatic("org.mozilla.fenix.ext.ContextKt")
        every { any<Context>().components } returns mockk(relaxed = true)
    }

    @After
    fun tearDown() {
        SidebarKeyboard.visibleEssentials = -1
        unmockkStatic("org.mozilla.fenix.ext.ContextKt")
    }

    private fun rootWithFocusedField(): HomeActivityRootLinearLayout {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val field =
            object : EditText(activity) {
                override fun dispatchKeyEventPreIme(event: KeyEvent): Boolean {
                    seenByField += event.keyCode
                    return super.dispatchKeyEventPreIme(event)
                }
            }
        val root = HomeActivityRootLinearLayout(activity, Xml.asAttributeSet(activity.resources.getLayout(R.layout.activity_home))).apply { addView(field) }
        activity.setContentView(root)
        // Keys only go down to views that have bounds.
        root.layout(0, 0, 200, 100)
        field.layout(0, 0, 200, 100)
        assertTrue(field.requestFocus())
        return root
    }

    private fun down(
        keyCode: Int,
        meta: Int = 0,
    ) = KeyEvent(0L, 0L, KeyEvent.ACTION_DOWN, keyCode, 0, meta)

    @Test
    fun `a shortcut is taken before the field and its keyboard app`() {
        SidebarKeyboard.visibleEssentials = 0
        val root = rootWithFocusedField()
        assertTrue(root.dispatchKeyEventPreIme(down(KeyEvent.KEYCODE_L, KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON)))
        assertTrue(seenByField.isEmpty())
    }

    @Test
    fun `typing and the field's own shortcuts are left alone`() {
        SidebarKeyboard.visibleEssentials = 0
        val root = rootWithFocusedField()
        assertFalse(root.dispatchKeyEventPreIme(down(KeyEvent.KEYCODE_L)))
        assertFalse(root.dispatchKeyEventPreIme(down(KeyEvent.KEYCODE_C, KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON)))
        assertEquals(listOf(KeyEvent.KEYCODE_L, KeyEvent.KEYCODE_C), seenByField)
    }
}
