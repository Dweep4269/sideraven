/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Ticket 14: the split group backdrop's geometry — union of the two row spans plus padding and
 * the row corner radius, clipped to the list viewport, with a missing row derived while scrolling.
 */
class SplitGroupBackdropGeometryTest {
    private fun bounds(
        first: SplitGroupRowSpan?,
        last: SplitGroupRowSpan?,
        viewportWidth: Float = 300f,
        viewportHeight: Float = 800f,
        rowHeight: Float = 48f,
        rowGap: Float = 2f,
        rowInset: Float = 8f,
        rowVerticalPadding: Float = 2f,
        backdropPadding: Float = 4f,
        cornerRadius: Float = 10f,
    ) = splitGroupBackdropBounds(
        first = first,
        last = last,
        rowHeight = rowHeight,
        rowGap = rowGap,
        rowInset = rowInset,
        rowVerticalPadding = rowVerticalPadding,
        backdropPadding = backdropPadding,
        cornerRadius = cornerRadius,
        viewportWidth = viewportWidth,
        viewportHeight = viewportHeight,
    )

    @Test
    fun `WHEN both linked rows are visible THEN the backdrop unions them with padding and the row radius`() {
        val result =
            bounds(
                first = SplitGroupRowSpan(offset = 100f, size = 48f),
                last = SplitGroupRowSpan(offset = 150f, size = 48f),
            )!!

        assertEquals(4f, result.left, 0.001f)
        assertEquals(98f, result.top, 0.001f)
        assertEquals(296f, result.right, 0.001f)
        assertEquals(200f, result.bottom, 0.001f)
        assertEquals(10f, result.cornerRadius, 0.001f)
        assertEquals(149f, result.linkCenterY, 0.001f)
    }

    @Test
    fun `WHEN one linked row scrolled just off view THEN it is derived from the visible partner`() {
        val firstMissing =
            bounds(
                first = null,
                last = SplitGroupRowSpan(offset = 150f, size = 48f),
            )!!
        val lastMissing =
            bounds(
                first = SplitGroupRowSpan(offset = 100f, size = 48f),
                last = null,
            )!!

        assertEquals(98f, firstMissing.top, 0.001f)
        assertEquals(200f, firstMissing.bottom, 0.001f)
        assertEquals(149f, firstMissing.linkCenterY, 0.001f)
        assertEquals(firstMissing, lastMissing)
    }

    @Test
    fun `WHEN the rows are partially above or below the viewport THEN the backdrop clips to the viewport`() {
        val topClipped =
            bounds(
                first = SplitGroupRowSpan(offset = -20f, size = 48f),
                last = SplitGroupRowSpan(offset = 30f, size = 48f),
            )!!
        val bottomClipped =
            bounds(
                first = SplitGroupRowSpan(offset = 760f, size = 48f),
                last = SplitGroupRowSpan(offset = 810f, size = 48f),
            )!!

        assertEquals(0f, topClipped.top, 0.001f)
        assertEquals(80f, topClipped.bottom, 0.001f)
        assertEquals(4f, topClipped.left, 0.001f)
        assertEquals(296f, topClipped.right, 0.001f)
        assertEquals(29f, topClipped.linkCenterY, 0.001f)
        assertEquals(758f, bottomClipped.top, 0.001f)
        assertEquals(800f, bottomClipped.bottom, 0.001f)
        assertEquals(4f, bottomClipped.left, 0.001f)
    }

    @Test
    fun `WHEN both rows are outside the viewport or missing THEN there is no backdrop`() {
        assertNull(bounds(first = null, last = null))
        assertNull(
            bounds(
                first = SplitGroupRowSpan(offset = -120f, size = 48f),
                last = SplitGroupRowSpan(offset = -70f, size = 48f),
            ),
        )
        assertNull(
            bounds(
                first = SplitGroupRowSpan(offset = 900f, size = 48f),
                last = SplitGroupRowSpan(offset = 950f, size = 48f),
            ),
        )
    }

    @Test
    fun `WHEN the viewport is tiny or the padding collapses it THEN there is no negative-size backdrop`() {
        assertNull(
            bounds(
                first = SplitGroupRowSpan(offset = 100f, size = 48f),
                last = SplitGroupRowSpan(offset = 150f, size = 48f),
                viewportWidth = 8f,
            ),
        )
        assertNull(
            bounds(
                first = SplitGroupRowSpan(offset = 100f, size = 48f),
                last = SplitGroupRowSpan(offset = 150f, size = 48f),
                viewportHeight = 0f,
            ),
        )
    }

    @Test
    fun `WHEN three rows are gathered THEN a link centre sits between each adjacent pair`() {
        val centres =
            splitGroupLinkCenters(
                rows =
                    listOf(
                        SplitGroupRowSpan(offset = 100f, size = 48f),
                        SplitGroupRowSpan(offset = 150f, size = 48f),
                        SplitGroupRowSpan(offset = 200f, size = 48f),
                    ),
                rowHeight = 48f,
                rowGap = 2f,
            )

        assertEquals(listOf(149f, 199f), centres)
    }

    @Test
    fun `WHEN a middle row scrolled off view THEN its link centres are derived from the visible rows`() {
        val centres =
            splitGroupLinkCenters(
                rows =
                    listOf(
                        SplitGroupRowSpan(offset = 100f, size = 48f),
                        null,
                        SplitGroupRowSpan(offset = 200f, size = 48f),
                    ),
                rowHeight = 48f,
                rowGap = 2f,
            )

        assertEquals(listOf(149f, 199f), centres)
        assertEquals(emptyList<Float>(), splitGroupLinkCenters(listOf(null, null), 48f, 2f))
    }

    @Test
    fun `WHEN the padding reaches past the viewport edge THEN the horizontal sides clamp to it`() {
        val result =
            bounds(
                first = SplitGroupRowSpan(offset = 100f, size = 48f),
                last = SplitGroupRowSpan(offset = 150f, size = 48f),
                rowInset = 2f,
                backdropPadding = 4f,
            )!!

        assertEquals(0f, result.left, 0.001f)
        assertEquals(300f, result.right, 0.001f)
    }
}
