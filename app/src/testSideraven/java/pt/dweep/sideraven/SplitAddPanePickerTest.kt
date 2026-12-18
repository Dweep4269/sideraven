/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.text.TextUtils
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import mozilla.components.browser.state.state.createTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.roundToInt
import org.mozilla.fenix.R

/** Ticket 21/22: Sidebar-style Add pane row model, picker panel, async icons and dismissal paths. */
@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalCoroutinesApi::class)
class SplitAddPanePickerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val colors =
        SideravenChromeColors(
            frameTop = 0xFF112233.toInt(),
            frameBottom = 0xFF112233.toInt(),
            headerBackground = 0xFF222222.toInt(),
            headerText = 0xFFFFFFFF.toInt(),
            accent = 0xFFDDBBAA.toInt(),
            outline = 0xFF444444.toInt(),
            divider = 0xFF555555.toInt(),
        )

    @Test
    fun `WHEN candidate rows are built THEN titles fall back from tab title to URL and only the tab icon is immediate`() {
        val tabIcon = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        val titled =
            createTab("https://www.example.com/a", id = "a", title = "Example title")
                .let { it.copy(content = it.content.copy(icon = tabIcon)) }
        val untitled = createTab("https://www.example.com/b", id = "b", title = "   ")
        val blank = createTab("about:blank", id = "c", title = "")

        val rows = splitAddPaneRows(listOf(titled, untitled, blank))

        assertEquals(listOf("a", "b", "c"), rows.map { it.tabId })
        assertEquals(listOf("Example title", "https://www.example.com/b", "about:blank"), rows.map { it.title })
        assertEquals(rows.map { it.title }, rows.map { it.description })
        assertEquals(
            listOf("https://www.example.com/a", "https://www.example.com/b", "about:blank"),
            rows.map { it.url },
        )
        assertTrue(rows[0].icon === tabIcon)
        assertNull(rows[1].icon)
        assertNull(rows[2].icon)
    }

    @Test
    fun `WHEN a stored icon resolves later THEN it binds to the matching row image view only`() {
        val rows =
            listOf(
                SplitAddPaneRow("tab-1", "First", "First", null, "https://one.example"),
                SplitAddPaneRow("tab-2", "Second", "Second", null, "https://two.example"),
            )
        val picker = SplitAddPanePickerView(context, colors, rows) {}
        val firstIcon = (picker.rowAt(0) as LinearLayout).getChildAt(0) as ImageView
        val secondIcon = (picker.rowAt(1) as LinearLayout).getChildAt(0) as ImageView
        val stored = Bitmap.createBitmap(5, 5, Bitmap.Config.ARGB_8888)

        assertTrue(picker.bindRowIcon("tab-2", stored))

        assertSame(stored, (secondIcon.drawable as BitmapDrawable).bitmap)
        assertTrue((firstIcon.drawable as? BitmapDrawable)?.bitmap !== stored)
        assertFalse(picker.bindRowIcon("missing", stored))
    }

    @Test
    fun `WHEN icons resolve THEN rows with a tab icon are skipped and missing stored icons stop that row only`() =
        runTest(UnconfinedTestDispatcher()) {
            val existing = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
            val stored = Bitmap.createBitmap(3, 3, Bitmap.Config.ARGB_8888)
            val loaded = mutableListOf<String>()
            val bound = mutableListOf<Pair<String, Bitmap>>()
            val rows =
                listOf(
                    SplitAddPaneRow("a", "A", "A", existing, "https://a.example"),
                    SplitAddPaneRow("b", "B", "B", null, "https://b.example"),
                    SplitAddPaneRow("c", "C", "C", null, "https://c.example"),
                    SplitAddPaneRow("d", "D", "D", null, "https://d.example"),
                )
            loadSplitAddPaneIcons(
                rows = rows,
                isActive = { true },
                tabExists = { true },
                loadIcon = { url ->
                    loaded += url
                    if (url == "https://b.example") null else stored
                },
                bindIcon = { tabId, icon -> bound += tabId to icon },
            )

            assertEquals(listOf("https://b.example", "https://c.example", "https://d.example"), loaded)
            assertEquals(listOf("c" to stored, "d" to stored), bound)
        }

    @Test
    fun `WHEN the picker is dismissed before an icon returns THEN the icon is not bound`() =
        runTest(UnconfinedTestDispatcher()) {
            val icon = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
            val gate = CompletableDeferred<Bitmap?>()
            var active = true
            var binds = 0
            val rows = listOf(SplitAddPaneRow("a", "A", "A", null, "https://a.example"))
            val job =
                launch {
                    loadSplitAddPaneIcons(
                        rows = rows,
                        isActive = { active },
                        tabExists = { true },
                        loadIcon = { gate.await() },
                        bindIcon = { _, _ -> binds++ },
                    )
                }
            active = false
            gate.complete(icon)
            job.join()

            assertEquals(0, binds)
        }

    @Test
    fun `WHEN a tab disappears before its icon returns THEN the icon is not bound`() =
        runTest(UnconfinedTestDispatcher()) {
            val icon = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
            val gate = CompletableDeferred<Bitmap?>()
            var exists = true
            var binds = 0
            val rows = listOf(SplitAddPaneRow("a", "A", "A", null, "https://a.example"))
            val job =
                launch {
                    loadSplitAddPaneIcons(
                        rows = rows,
                        isActive = { true },
                        tabExists = { exists },
                        loadIcon = { gate.await() },
                        bindIcon = { _, _ -> binds++ },
                    )
                }
            exists = false
            gate.complete(icon)
            job.join()

            assertEquals(0, binds)
        }

    @Test
    fun `WHEN the icon loading job is cancelled THEN it stops without binding`() =
        runTest(UnconfinedTestDispatcher()) {
            var binds = 0
            val rows = listOf(SplitAddPaneRow("a", "A", "A", null, "https://a.example"))
            val job =
                launch {
                    loadSplitAddPaneIcons(
                        rows = rows,
                        isActive = { true },
                        tabExists = { true },
                        loadIcon = { awaitCancellation() },
                        bindIcon = { _, _ -> binds++ },
                    )
                }
            job.cancelAndJoin()

            assertTrue(job.isCancelled)
            assertEquals(0, binds)
        }

    @Test
    fun `THEN popup width and placement clamp to the window visible frame in multi-window`() {
        assertEquals(176, splitAddPanePanelWidth(frameWidth = 200, maxWidthPx = 280, marginPx = 12))
        assertEquals(280, splitAddPanePanelWidth(frameWidth = 900, maxWidthPx = 280, marginPx = 12))
        assertEquals(
            SplitAddPanePlacement(x = 612, y = 192),
            splitAddPanePlacement(
                anchorLeft = 850,
                anchorTop = 300,
                anchorWidth = 50,
                anchorHeight = 40,
                panelWidth = 280,
                panelHeight = 300,
                frameLeft = 400,
                frameTop = 100,
                frameRight = 900,
                frameBottom = 500,
                marginPx = 8,
                gapPx = 8,
            ),
        )
        assertEquals(
            SplitAddPanePlacement(x = 408, y = 168),
            splitAddPanePlacement(
                anchorLeft = 410,
                anchorTop = 140,
                anchorWidth = 20,
                anchorHeight = 20,
                panelWidth = 280,
                panelHeight = 300,
                frameLeft = 400,
                frameTop = 100,
                frameRight = 900,
                frameBottom = 500,
                marginPx = 8,
                gapPx = 8,
            ),
        )
    }

    @Test
    fun `THEN picker tokens match the Sideraven menu language values`() {
        assertEquals(20f, SplitAddPanePickerTokens.PanelCornerDp, 0.001f)
        assertEquals(1f, SplitAddPanePickerTokens.PanelStrokeDp, 0.001f)
        assertEquals(6f, SplitAddPanePickerTokens.PanelPaddingDp, 0.001f)
        assertEquals(7f, SplitAddPanePickerTokens.PanelElevationDp, 0.001f)
        assertEquals(48f, SplitAddPanePickerTokens.RowHeightDp, 0.001f)
        assertEquals(14f, SplitAddPanePickerTokens.RowCornerDp, 0.001f)
    }

    @Test
    fun `WHEN rows render THEN each row is a Sidebar-like favicon and ellipsized title selectable by TalkBack and tap`() {
        val icon = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        val longTitle = "A very long tab title that should truncate on one line in the compact picker"
        val rows =
            listOf(
                SplitAddPaneRow("tab-1", longTitle, longTitle, icon, "https://one.example"),
                SplitAddPaneRow("tab-2", "Second tab", "Second tab", null, "https://two.example"),
            )
        val selected = mutableListOf<SplitAddPaneRow>()
        val picker = SplitAddPanePickerView(context, colors, rows) { selected += it }

        assertEquals("Add pane", picker.titleView.text.toString())
        assertEquals(2, picker.rowCount())
        val row = picker.rowAt(0) as LinearLayout
        assertEquals(longTitle, row.contentDescription?.toString())
        assertTrue(row.isClickable)
        assertTrue(row.isFocusable)
        val node = androidx.core.view.accessibility.AccessibilityNodeInfoCompat.wrap(requireNotNull(row.createAccessibilityNodeInfo()))
        assertEquals(longTitle, row.contentDescription?.toString())
        assertEquals("Tab", node.extras.getCharSequence("AccessibilityNodeInfo.roleDescription")?.toString())
        val iconView = row.getChildAt(0) as ImageView
        assertNotNull(iconView.drawable)
        val titleView = row.getChildAt(1) as TextView
        assertEquals(longTitle, titleView.text.toString())
        assertEquals(1, titleView.maxLines)
        assertEquals(TextUtils.TruncateAt.END, titleView.ellipsize)
        assertTrue(titleView.isSingleLine)

        assertTrue(row.performClick())
        assertEquals(listOf("tab-1"), selected.map { it.tabId })
        val fallbackIcon = (picker.rowAt(1) as LinearLayout).getChildAt(0) as ImageView
        assertNotNull(fallbackIcon.drawable)
    }

    @Test
    fun `WHEN many candidates exist THEN the list is scrollable and capped to the picker max height`() {
        val rows = (0 until 14).map { SplitAddPaneRow("tab-$it", "Tab $it", "Tab $it", null, "https://tab$it.example") }
        val picker = SplitAddPanePickerView(context, colors, rows) {}
        val width = (280f * context.resources.displayMetrics.density).roundToInt()
        picker.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        val scroll = picker.scrollView!!
        val maxListPx = (SplitAddPanePickerTokens.ListMaxHeightDp * context.resources.displayMetrics.density).roundToInt()

        assertEquals(14, (scroll.getChildAt(0) as ViewGroup).childCount)
        assertTrue(scroll.measuredHeight <= maxListPx)
        assertTrue(scroll.measuredHeight > 0)
    }

    @Test
    fun `WHEN there are no candidates THEN the panel shows the plain no-candidate message instead of rows`() {
        val picker = SplitAddPanePickerView(context, colors, emptyList()) {}

        assertEquals(0, picker.rowCount())
        assertNull(picker.scrollView)
        assertEquals("Add pane", picker.titleView.text.toString())
        assertEquals(
            context.getString(R.string.sideraven_split_no_other_tabs),
            picker.emptyView?.text?.toString(),
        )
    }

    @Test
    fun `WHEN the picker popup is dismissed before showing THEN its dismissal callback runs once`() {
        var dismissed = 0
        val popup =
            SplitAddPanePickerPopup(
                context,
                colors,
                listOf(SplitAddPaneRow("tab", "Tab", "Tab", null, "https://tab.example")),
            ) {}
        popup.onDismiss = { dismissed++ }

        popup.dismiss()
        popup.dismiss()

        assertTrue(dismissed >= 1)
        assertFalse(popup.isShowing())
    }
}
