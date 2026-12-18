/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import pt.dweep.sideraven.theme.zenColorScheme

/** Ticket 26: the search field border is stronger than the hairline divider colour. */
@RunWith(AndroidJUnit4::class)
class CompletingFieldBorderTest {
    private fun contrast(a: Color, b: Color): Float {
        val light = maxOf(a.luminance(), b.luminance())
        val dark = minOf(a.luminance(), b.luminance())
        return (light + 0.05f) / (dark + 0.05f)
    }

    @Test
    fun `unfocused field border uses the outline colour with readable contrast`() {
        listOf(true, false).forEach { dark ->
            val scheme = zenColorScheme(dark)

            assertEquals(scheme.outline, completingFieldBorderColor(focused = false, scheme = scheme))
            assertEquals(scheme.primary, completingFieldBorderColor(focused = true, scheme = scheme))
            val stronger = contrast(scheme.outline, scheme.surfaceContainer)
            val weaker = contrast(scheme.outlineVariant, scheme.surfaceContainer)
            assertTrue("dark=$dark outline $stronger vs outlineVariant $weaker", stronger > weaker)
            assertTrue("dark=$dark contrast $stronger", stronger >= 2f)
        }
    }
}
