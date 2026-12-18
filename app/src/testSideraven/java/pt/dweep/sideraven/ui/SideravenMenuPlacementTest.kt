/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import pt.dweep.sideraven.SidebarWidth
import pt.dweep.sideraven.ui.menu.SideravenMenuAnchor
import pt.dweep.sideraven.ui.menu.SideravenMenuForm
import pt.dweep.sideraven.ui.menu.sideravenMenuAnchorInWindow
import pt.dweep.sideraven.ui.menu.sideravenMenuForm
import pt.dweep.sideraven.ui.menu.sideravenMenuFormSpec
import pt.dweep.sideraven.ui.menu.sideravenMenuPlacement
import pt.dweep.sideraven.ui.menu.sideravenMenuSheetMetrics
import pt.dweep.sideraven.ui.menu.sideravenMenuTileMetrics
import pt.dweep.sideraven.ui.menu.sideravenMenuWidthPx

/** Pure layout rules for the Sideraven 3-dot panel (menu 02). */
@RunWith(AndroidJUnit4::class)
class SideravenMenuPlacementTest {
    @Test
    fun `phone and tablet layout buckets match the design bounds`() {
        assertEquals(SideravenMenuForm.Phone, sideravenMenuForm(599))
        assertEquals(SideravenMenuForm.Tablet, sideravenMenuForm(600))

        val phone = sideravenMenuFormSpec(SideravenMenuForm.Phone)
        assertEquals(5, phone.columns)
        assertTrue(phone.cornerDp in 26f..30f)
        assertTrue(phone.marginDp in 8f..12f)
        assertTrue(phone.maxHeightFraction in 0.85f..0.90f)

        val tablet = sideravenMenuFormSpec(SideravenMenuForm.Tablet)
        assertEquals(4, tablet.columns)
        assertTrue(tablet.cornerDp in 24f..28f)
        assertTrue(tablet.paddingDp in 20f..24f)
        assertTrue(tablet.maxHeightFraction in 0.65f..0.70f)
    }

    @Test
    fun `phone tiles fill the panel width on a portrait phone and scale icons corners and customise glyph`() {
        // A 411dp phone panel minus 2 x 10dp margin and 2 x 16dp padding leaves 359dp for the 5 columns.
        val metrics = sideravenMenuTileMetrics(availableWidthDp = 359f, columns = 5, gapDp = 8f, cornerDp = 18f, form = SideravenMenuForm.Phone)

        assertEquals(65.4f, metrics.tileSizeDp, 0.01f)
        assertEquals(5 * 65.4f + 4 * 8f, 359f, 0.01f)
        assertEquals(65.4f * 22f / 58f, metrics.iconSizeDp, 0.01f)
        assertEquals(65.4f * 18f / 58f, metrics.tileCornerDp, 0.01f)
        assertEquals(65.4f * 40f / 58f, metrics.customiseCircleDp, 0.01f)
        assertEquals(65.4f * 18f / 58f, metrics.customiseIconDp, 0.01f)
    }

    @Test
    fun `phone landscape tiles stop at the phone cap while icons stay proportional`() {
        // A 780dp landscape phone panel leaves 748dp for the grid; tiles cap at 72dp instead of stretching.
        val metrics = sideravenMenuTileMetrics(availableWidthDp = 748f, columns = 5, gapDp = 8f, cornerDp = 18f, form = SideravenMenuForm.Phone)

        assertEquals(72f, metrics.tileSizeDp, 0.01f)
        assertEquals(72f * 22f / 58f, metrics.iconSizeDp, 0.01f)
        assertEquals(72f * 18f / 58f, metrics.tileCornerDp, 0.01f)
        assertEquals(72f * 40f / 58f, metrics.customiseCircleDp, 0.01f)
        assertEquals(72f * 18f / 58f, metrics.customiseIconDp, 0.01f)
    }

    @Test
    fun `tablet tiles keep the compact 58dp cap and their fixed icon corner and customise sizes`() {
        val wide = sideravenMenuTileMetrics(availableWidthDp = 300f, columns = 4, gapDp = 10f, cornerDp = 18f, form = SideravenMenuForm.Tablet)
        assertEquals(58f, wide.tileSizeDp, 0.01f)
        assertEquals(22f, wide.iconSizeDp, 0.01f)
        assertEquals(18f, wide.tileCornerDp, 0.01f)
        assertEquals(40f, wide.customiseCircleDp, 0.01f)
        assertEquals(18f, wide.customiseIconDp, 0.01f)

        val narrow = sideravenMenuTileMetrics(availableWidthDp = 200f, columns = 4, gapDp = 10f, cornerDp = 18f, form = SideravenMenuForm.Tablet)
        assertEquals(42.5f, narrow.tileSizeDp, 0.01f)
        assertEquals(22f, narrow.iconSizeDp, 0.01f)
        assertEquals(18f, narrow.tileCornerDp, 0.01f)
        assertEquals(42.5f * 0.72f, narrow.customiseCircleDp, 0.01f)
        assertEquals(18f, narrow.customiseIconDp, 0.01f)
    }

    @Test
    fun `tablet panel width follows the Sidebar width setting`() {
        assertEquals(
            480,
            sideravenMenuWidthPx(SideravenMenuForm.Tablet, SidebarWidth.Compact, screenWidthPx = 2560, density = 2f, marginPx = 24),
        )
        assertEquals(
            560,
            sideravenMenuWidthPx(SideravenMenuForm.Tablet, SidebarWidth.Standard, screenWidthPx = 2560, density = 2f, marginPx = 24),
        )
        assertEquals(
            680,
            sideravenMenuWidthPx(SideravenMenuForm.Tablet, SidebarWidth.Wide, screenWidthPx = 2560, density = 2f, marginPx = 24),
        )
    }

    @Test
    fun `panel width clamps inside narrow windows and phones use screen width minus margins`() {
        assertEquals(
            560,
            sideravenMenuWidthPx(SideravenMenuForm.Tablet, SidebarWidth.Wide, screenWidthPx = 600, density = 2f, marginPx = 20),
        )
        assertEquals(
            680,
            sideravenMenuWidthPx(SideravenMenuForm.Phone, SidebarWidth.Standard, screenWidthPx = 720, density = 2f, marginPx = 20),
        )
    }

    @Test
    fun `toolbar top right opens below with its right edge aligned to the button`() {
        val placement =
            sideravenMenuPlacement(
                panelWidthPx = 560,
                panelHeightPx = 800,
                screenWidthPx = 2560,
                screenHeightPx = 1600,
                anchor = SideravenMenuAnchor(2360, 20, 2500, 100),
                gapPx = 16,
                marginPx = 24,
            )

        assertEquals(1940, placement.x)
        assertEquals(116, placement.y)
        assertEquals(2500, placement.x + 560)
    }

    @Test
    fun `toolbar bottom right flips above the button`() {
        val placement =
            sideravenMenuPlacement(
                panelWidthPx = 560,
                panelHeightPx = 800,
                screenWidthPx = 2560,
                screenHeightPx = 1600,
                anchor = SideravenMenuAnchor(2360, 1450, 2500, 1530),
                gapPx = 16,
                marginPx = 24,
            )

        assertEquals(1940, placement.x)
        assertEquals(634, placement.y)
    }

    @Test
    fun `sidebar left opens over the page and sidebar right opens over the sidebar`() {
        val left =
            sideravenMenuPlacement(
                panelWidthPx = 560,
                panelHeightPx = 800,
                screenWidthPx = 2560,
                screenHeightPx = 1600,
                anchor = SideravenMenuAnchor(400, 1400, 496, 1496),
                gapPx = 16,
                marginPx = 24,
            )
        assertEquals(400, left.x)
        assertEquals(584, left.y)
        assertTrue(left.x + 280 > 560)

        val right =
            sideravenMenuPlacement(
                panelWidthPx = 560,
                panelHeightPx = 800,
                screenWidthPx = 2560,
                screenHeightPx = 1600,
                anchor = SideravenMenuAnchor(2448, 1400, 2544, 1496),
                gapPx = 16,
                marginPx = 24,
            )
        assertEquals(1976, right.x)
        assertEquals(584, right.y)
        assertEquals(2536, right.x + 560)
        assertTrue(right.x + 280 > 2560 - 560)
    }

    @Test
    fun `placement clamps against the margins at screen edges`() {
        val left =
            sideravenMenuPlacement(
                panelWidthPx = 560,
                panelHeightPx = 400,
                screenWidthPx = 1000,
                screenHeightPx = 800,
                anchor = SideravenMenuAnchor(4, 80, 100, 160),
                gapPx = 16,
                marginPx = 24,
            )
        assertEquals(24, left.x)
        assertEquals(176, left.y)

        val right =
            sideravenMenuPlacement(
                panelWidthPx = 560,
                panelHeightPx = 400,
                screenWidthPx = 1000,
                screenHeightPx = 800,
                anchor = SideravenMenuAnchor(960, 80, 1050, 160),
                gapPx = 16,
                marginPx = 24,
            )
        assertEquals(416, right.x)
        assertEquals(176, right.y)
    }

    @Test
    fun `oversized panel and absent anchor stay inside the window`() {
        val huge =
            sideravenMenuPlacement(
                panelWidthPx = 900,
                panelHeightPx = 760,
                screenWidthPx = 1000,
                screenHeightPx = 800,
                anchor = SideravenMenuAnchor(400, 300, 500, 380),
                gapPx = 16,
                marginPx = 24,
            )
        assertEquals(76, huge.x)
        assertEquals(24, huge.y)

        val fallback =
            sideravenMenuPlacement(
                panelWidthPx = 560,
                panelHeightPx = 400,
                screenWidthPx = 1000,
                screenHeightPx = 800,
                anchor = null,
                gapPx = 16,
                marginPx = 24,
            )
        assertTrue(fallback.x in 24..416)
        assertTrue(fallback.y in 24..376)
    }

    @Test
    fun `screen anchor is converted into a non-origin dialog window frame`() {
        val screen =
            SideravenMenuAnchor(
                left = 820,
                top = 180,
                right = 900,
                bottom = 260,
            )

        val local = sideravenMenuAnchorInWindow(screen, windowOriginX = 300, windowOriginY = 120)

        assertEquals(SideravenMenuAnchor(left = 520, top = 60, right = 600, bottom = 140), local)
        assertNull(sideravenMenuAnchorInWindow(null, windowOriginX = 300, windowOriginY = 120))
    }

    @Test
    fun `converted anchor places and clamps inside a narrower window frame`() {
        val screen = SideravenMenuAnchor(left = 820, top = 180, right = 900, bottom = 260)
        val windowOriginX = 300
        val windowOriginY = 120
        val windowWidth = 700
        val windowHeight = 620
        val local = sideravenMenuAnchorInWindow(screen, windowOriginX, windowOriginY)!!

        val placement =
            sideravenMenuPlacement(
                panelWidthPx = 560,
                panelHeightPx = 400,
                screenWidthPx = windowWidth,
                screenHeightPx = windowHeight,
                anchor = local,
                gapPx = 16,
                marginPx = 24,
            )

        // The left edge aligns with the converted button and stays inside the narrower frame.
        assertEquals(40, placement.x)
        assertEquals(156, placement.y)
        assertTrue(placement.x >= 24)
        assertTrue(placement.x + 560 <= windowWidth - 24)
        assertTrue(placement.y + 400 <= windowHeight - 24)
    }

    @Test
    fun `sheet behavior sizes come from the window frame minus system bar insets`() {
        val metrics =
            sideravenMenuSheetMetrics(
                windowWidthPx = 900,
                windowHeightPx = 720,
                insetTopPx = 40,
                insetBottomPx = 48,
            )

        assertEquals(900, metrics.maxWidthPx)
        assertEquals(632, metrics.maxHeightPx)
        assertEquals(632, metrics.peekHeightPx)

        val degraded =
            sideravenMenuSheetMetrics(
                windowWidthPx = 0,
                windowHeightPx = 30,
                insetTopPx = 20,
                insetBottomPx = 30,
            )
        assertEquals(1, degraded.maxWidthPx)
        assertEquals(1, degraded.maxHeightPx)
    }
}
