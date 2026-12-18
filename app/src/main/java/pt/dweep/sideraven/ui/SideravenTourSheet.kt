/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui

import android.app.Dialog
import android.content.DialogInterface
import android.content.res.Configuration
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.DialogFragment
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import mozilla.components.compose.base.theme.Theme
import org.mozilla.fenix.R
import org.mozilla.fenix.ext.requireComponents
import org.mozilla.fenix.theme.FirefoxTheme
import pt.dweep.sideraven.SidebarMode
import pt.dweep.sideraven.SidebarTier
import pt.dweep.sideraven.SideravenTour

/** The three-step first-run tour (tickets 34, 54 and 55), as a full-screen overlay. */
class SideravenTourSheet : DialogFragment() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setStyle(STYLE_NO_FRAME, R.style.SideravenTourDialog)
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog =
        super.onCreateDialog(savedInstanceState).apply {
            // A tap on the dimmed area is ignored; Back still skips the tour.
            setCanceledOnTouchOutside(false)
        }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View =
        ComposeView(requireContext()).apply {
            setContent {
                FirefoxTheme(theme = tourTheme()) {
                    SideravenTourContent(onClose = { dismiss() })
                }
            }
        }

    /**
     * The card must use the activity's palette, not the system's: the app's theme setting can
     * disagree with the system, which is how the old sheet got black text on a dark background.
     */
    private fun tourTheme(): Theme {
        val night =
            (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        return when {
            requireComponents.appStore.state.mode.isPrivate -> Theme.Private
            night -> Theme.Dark
            else -> Theme.Light
        }
    }

    override fun onDismiss(dialog: DialogInterface) {
        // Skip, finish and the back button all count as seen. The write reads disk, so it runs
        // off-main (debug StrictMode kills the app for a main-thread read).
        context?.let { ctx ->
            val app = ctx.applicationContext
            CoroutineScope(Dispatchers.IO).launch { SideravenTour.markSeen(app) }
        }
        super.onDismiss(dialog)
    }
}

@Composable
internal fun SideravenTourContent(onClose: () -> Unit) {
    val phone = LocalConfiguration.current.smallestScreenWidthDp < 600
    val pages = tourPages(phone)
    val pagerState = rememberPagerState(pageCount = { pages.size })
    val scope = rememberCoroutineScope()
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.6f))
                // The dimmed app is a backdrop, not a dismiss target: taps are swallowed here.
                .pointerInput(Unit) { detectTapGestures { } },
    ) {
        Box(
            modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shadowElevation = 8.dp,
            ) {
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(24.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                painter = painterResource(R.drawable.sideraven_ic_icon_preview_raven_yellow),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.sideraven_tour_label),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        TextButton(onClick = onClose) {
                            Text(stringResource(R.string.sideraven_tour_skip))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    HorizontalPager(state = pagerState, modifier = Modifier.fillMaxWidth()) { index ->
                        TourStep(pages[index], phone, index)
                    }
                    Spacer(Modifier.height(20.dp))
                    PageDots(pagerState.currentPage, pages.size)
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (pagerState.currentPage > 0) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(stringResource(R.string.sideraven_tour_back))
                            }
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                        Button(
                            onClick = {
                                if (pagerState.currentPage < pages.lastIndex) {
                                    scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                                } else {
                                    onClose()
                                }
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                stringResource(
                                    if (pagerState.currentPage < pages.lastIndex) {
                                        R.string.sideraven_tour_next
                                    } else {
                                        R.string.sideraven_tour_start
                                    },
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class TourPage(
    val title: String,
    val body: String,
)

@Composable
private fun tourPages(phone: Boolean): List<TourPage> =
    listOf(
        TourPage(
            title = stringResource(R.string.sideraven_tour_spaces_title),
            body = stringResource(if (phone) R.string.sideraven_tour_spaces_body_phone else R.string.sideraven_tour_spaces_body),
        ),
        TourPage(
            title = stringResource(R.string.sideraven_tour_essentials_title),
            body = stringResource(if (phone) R.string.sideraven_tour_essentials_body_phone else R.string.sideraven_tour_essentials_body),
        ),
        TourPage(
            title = stringResource(R.string.sideraven_tour_modes_title),
            body = stringResource(if (phone) R.string.sideraven_tour_modes_body_phone else R.string.sideraven_tour_modes_body),
        ),
    )

@Composable
private fun TourStep(
    page: TourPage,
    phone: Boolean,
    index: Int,
) {
    Column(Modifier.fillMaxWidth()) {
        TourArtwork(index, phone)
        Spacer(Modifier.height(20.dp))
        Text(
            text = page.title,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = page.body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun PageDots(
    page: Int,
    count: Int,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(count) { index ->
            Box(
                Modifier
                    .size(if (index == page) 8.dp else 6.dp)
                    .clip(CircleShape)
                    .background(if (index == page) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
            )
        }
    }
}

@Composable
private fun TourArtwork(
    page: Int,
    phone: Boolean,
) {
    when (page) {
        0 -> SpacesSketch(phone)
        1 -> EssentialsSketch(phone)
        else -> ModesSketch(phone)
    }
}

/** A 16:9 landscape frame: the artwork cannot stretch. */
@Composable
private fun SketchFrame(content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                .padding(12.dp)
                .clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
        content = content,
    )
}

@Composable
private fun SpacesSketch(phone: Boolean) {
    SketchFrame {
        if (phone) {
            PhoneMockup {
                SpaceRow(MaterialTheme.colorScheme.primaryContainer)
                Spacer(Modifier.height(4.dp))
                SpaceRow(MaterialTheme.colorScheme.secondaryContainer)
                Spacer(Modifier.height(8.dp))
                repeat(4) { TabLine() }
            }
        } else {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SidebarMockup {
                    SpaceRow(MaterialTheme.colorScheme.primaryContainer)
                    Spacer(Modifier.height(4.dp))
                    SpaceRow(MaterialTheme.colorScheme.secondaryContainer)
                    Spacer(Modifier.height(8.dp))
                    repeat(4) { TabLine() }
                }
                PageMockup(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun EssentialsSketch(phone: Boolean) {
    SketchFrame {
        if (phone) {
            PhoneMockup {
                EssentialsRow()
                Spacer(Modifier.height(8.dp))
                repeat(4) { TabLine() }
            }
        } else {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SidebarMockup {
                    EssentialsRow()
                    Spacer(Modifier.height(8.dp))
                    repeat(4) { TabLine() }
                }
                PageMockup(Modifier.weight(1f))
            }
        }
    }
}

/** The modes as the sidebar really looks: Expanded, Collapsed and Compact with its Handle. */
@Composable
private fun ModesSketch(phone: Boolean) {
    SketchFrame {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(if (phone) 10.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tourModes(phone).forEach { mode ->
                ModeSketch(mode, Modifier.weight(1f))
            }
        }
    }
}

/**
 * The modes the tour draws: a tablet and a large phone show all three; a phone only the two it
 * offers (`SidebarMode.available`), Collapsed and Compact.
 */
internal fun tourModes(phone: Boolean): List<SidebarMode> =
    if (phone) {
        listOf(SidebarMode.Collapsed, SidebarMode.AutoHide)
    } else {
        SidebarMode.available(SidebarTier.Tablet)
    }

@Composable
private fun ModeSketch(
    mode: SidebarMode,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                .padding(5.dp),
        ) {
            when (mode) {
                SidebarMode.Persistent -> ExpandedModeSketch()
                SidebarMode.Collapsed -> CollapsedModeSketch()
                SidebarMode.AutoHide -> CompactModeSketch()
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text =
                stringResource(
                    when (mode) {
                        SidebarMode.Persistent -> R.string.sideraven_mode_persistent
                        SidebarMode.Collapsed -> R.string.sideraven_mode_collapsed
                        SidebarMode.AutoHide -> R.string.sideraven_mode_autohide
                    },
                ),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text =
                stringResource(
                    when (mode) {
                        SidebarMode.Persistent -> R.string.sideraven_mode_persistent_caption
                        SidebarMode.Collapsed -> R.string.sideraven_mode_collapsed_caption
                        SidebarMode.AutoHide -> R.string.sideraven_mode_autohide_caption
                    },
                ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** Expanded: the sidebar out, titles visible, the page beside it. */
@Composable
private fun ExpandedModeSketch() {
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Column(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(0.36f)
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(4.dp),
        ) {
            MiniSpaceRow()
            Spacer(Modifier.height(3.dp))
            repeat(3) { MiniTabLine() }
        }
        Box(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
        )
    }
}

/** Collapsed: the icons-only column, the page beside it. */
@Composable
private fun CollapsedModeSketch() {
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Column(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(0.18f)
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            repeat(4) {
                Box(
                    Modifier
                        .size(6.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                )
            }
        }
        Box(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
        )
    }
}

/** Compact: the page alone with the Handle, the small tab on the screen edge. */
@Composable
private fun CompactModeSketch() {
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
        )
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .width(5.dp)
                .fillMaxHeight(0.34f)
                .clip(RoundedCornerShape(topEnd = 3.dp, bottomEnd = 3.dp))
                .background(MaterialTheme.colorScheme.primary),
        )
    }
}

@Composable
private fun SidebarMockup(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier =
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(0.32f)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(8.dp),
        content = content,
    )
}

@Composable
private fun PhoneMockup(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier =
            Modifier
                .width(150.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                .padding(10.dp),
        content = content,
    )
}

@Composable
private fun PageMockup(modifier: Modifier = Modifier) {
    Column(
        modifier =
            modifier
                .fillMaxHeight()
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth(0.8f)
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)),
        )
        Box(
            Modifier
                .fillMaxWidth(0.6f)
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.2f)),
        )
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
        )
    }
}

@Composable
private fun SpaceRow(color: Color) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(14.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(color),
        )
        Spacer(Modifier.width(6.dp))
        Box(
            Modifier
                .fillMaxWidth(0.55f)
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)),
        )
    }
}

@Composable
private fun EssentialsRow() {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(4) {
            Box(
                Modifier
                    .size(16.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer),
            )
        }
    }
}

@Composable
private fun TabLine() {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
        )
        Spacer(Modifier.width(6.dp))
        Box(
            Modifier
                .fillMaxWidth(0.8f)
                .height(5.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)),
        )
    }
}

@Composable
private fun MiniSpaceRow() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(7.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
        )
        Spacer(Modifier.width(3.dp))
        Box(
            Modifier
                .fillMaxWidth(0.6f)
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)),
        )
    }
}

@Composable
private fun MiniTabLine() {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(4.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
        )
        Spacer(Modifier.width(3.dp))
        Box(
            Modifier
                .fillMaxWidth(0.8f)
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)),
        )
    }
}
