/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui.menu

import android.app.Dialog
import android.content.DialogInterface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentManager
import mozilla.components.compose.base.theme.Theme as FenixTheme
import org.mozilla.fenix.R
import org.mozilla.fenix.theme.getThemeProvider
import pt.dweep.sideraven.PreferencesSidebarModeStore
import pt.dweep.sideraven.SideravenContextMenuEntry
import pt.dweep.sideraven.SideravenContextMenuFeature
import pt.dweep.sideraven.SideravenContextMenuView
import pt.dweep.sideraven.Spaces
import pt.dweep.sideraven.collectAsState
import pt.dweep.sideraven.theme.SideravenTheme
import pt.dweep.sideraven.theme.effectiveAccent
import pt.dweep.sideraven.ui.LocalSidebarMotion

internal const val SIDERAVEN_CONTEXT_MENU_TAG = "sideraven_context_menu_dialog"

/** Test tags for the Sideraven link long-press menu. */
internal object SideravenContextMenuTestTag {
    const val SCRIM = "sideraven.contextMenu.scrim"
    const val PANEL = "sideraven.contextMenu.panel"
    const val TITLE = "sideraven.contextMenu.title"

    fun item(id: String): String = "sideraven.contextMenu.item.$id"
}

/** The full-window layer that hosts the Sideraven link/image menu panel. */
@Composable
fun SideravenContextMenuContent(
    title: String,
    entries: List<SideravenContextMenuEntry>,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = sideravenMenuColors()
    val motion = LocalSidebarMotion.current
    val configuration = LocalConfiguration.current
    val form = remember(configuration.smallestScreenWidthDp) { sideravenMenuForm(configuration.smallestScreenWidthDp) }
    val spec = sideravenMenuFormSpec(form)
    val shown = remember { Animatable(0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, motion.fade(180)) }
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val horizontalMargin = 20.dp
        val panelWidth = minOf(sideravenMenuPanelMaxWidth, maxWidth - horizontalMargin * 2)
        val maxPanelHeight = maxHeight * spec.maxHeightFraction
        Box(
            modifier =
                Modifier
                    .matchParentSize()
                    .background(Color.Transparent)
                    .testTag(SideravenContextMenuTestTag.SCRIM)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    ),
        )
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(horizontal = horizontalMargin, vertical = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            SideravenMenuPanel(
                form = form,
                modifier =
                    Modifier
                        .width(panelWidth)
                        .heightIn(max = maxPanelHeight)
                        .testTag(SideravenContextMenuTestTag.PANEL)
                        .pointerInput(Unit) { detectTapGestures(onTap = {}) }
                        .graphicsLayer {
                            alpha = shown.value
                            val scale = if (motion.moves) 0.94f + 0.06f * shown.value else 1f
                            scaleX = scale
                            scaleY = scale
                            transformOrigin = TransformOrigin(0.5f, 0.5f)
                        },
            ) {
                Text(
                    text = title,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .testTag(SideravenContextMenuTestTag.TITLE)
                            .padding(
                                horizontal = SideravenMenuTokens.RowHorizontalPadding,
                                vertical = SideravenMenuTokens.RowVerticalPadding,
                            ),
                    color = colors.supportingText,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                SideravenMenuDivider()
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    entries.forEach { entry ->
                        SideravenMenuItem(
                            text = entry.label,
                            onClick = { onSelect(entry.id) },
                            testTag = SideravenContextMenuTestTag.item(entry.id),
                        )
                    }
                }
            }
        }
    }
}

private val sideravenMenuPanelMaxWidth = 320.dp

/** The Compose dialog hosting [SideravenContextMenuContent], styled like Fenix's full-screen dialogs. */
class SideravenContextMenuFragment : DialogFragment() {
    internal var feature: SideravenContextMenuFeature? = null

    private val tabId: String by lazy { requireArguments().getString(KEY_TAB_ID)!! }
    private val title: String by lazy { requireArguments().getString(KEY_TITLE).orEmpty() }
    private val itemIds: List<String> by lazy {
        requireArguments().getStringArrayList(KEY_IDS).orEmpty()
    }
    private val itemLabels: List<String> by lazy {
        requireArguments().getStringArrayList(KEY_LABELS).orEmpty()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setStyle(STYLE_NO_FRAME, R.style.SideravenTourDialog)
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog =
        super.onCreateDialog(savedInstanceState).apply {
            setCanceledOnTouchOutside(true)
        }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View =
        ComposeView(requireContext()).apply {
            setContent {
                val context = requireContext()
                val theme = getThemeProvider().provideTheme()
                val isPrivateTheme = theme == FenixTheme.Private
                val darkTheme = theme == FenixTheme.Dark || theme == FenixTheme.Oled
                val pureBlack = theme == FenixTheme.Oled
                val modeStore = remember(context) { PreferencesSidebarModeStore.get(context) }
                val chosenAccent by modeStore.accent.collectAsState()
                val currentSpaceAccent = remember(context) { Spaces.get(context).data.current.accent }
                val spaceAccent = if (isPrivateTheme) null else effectiveAccent(currentSpaceAccent, chosenAccent)
                val animations by modeStore.animations.collectAsState()
                val entries =
                    remember(itemIds, itemLabels) {
                        itemIds.indices.map { index ->
                            SideravenContextMenuEntry(
                                id = itemIds[index],
                                label = itemLabels.getOrElse(index) { "" },
                            )
                        }
                    }
                SideravenMenuMotionHost(animations) {
                    SideravenTheme(
                        darkTheme = darkTheme,
                        isPrivate = isPrivateTheme,
                        spaceAccent = spaceAccent,
                        pureBlack = pureBlack,
                    ) {
                        SideravenContextMenuContent(
                            title = title,
                            entries = entries,
                            onSelect = { id ->
                                feature?.onMenuItemSelected(tabId, id)
                                dismiss()
                            },
                            onDismiss = { dialog?.cancel() },
                        )
                    }
                }
            }
        }

    override fun onCancel(dialog: DialogInterface) {
        feature?.onMenuCancelled(tabId)
    }

    companion object {
        private const val KEY_TAB_ID = "tab_id"
        private const val KEY_TITLE = "title"
        private const val KEY_IDS = "ids"
        private const val KEY_LABELS = "labels"

        fun create(
            tabId: String,
            title: String,
            entries: List<SideravenContextMenuEntry>,
        ): SideravenContextMenuFragment {
            val args =
                Bundle().apply {
                    putString(KEY_TAB_ID, tabId)
                    putString(KEY_TITLE, title)
                    putStringArrayList(KEY_IDS, ArrayList(entries.map { it.id }))
                    putStringArrayList(KEY_LABELS, ArrayList(entries.map { it.label }))
                }
            return SideravenContextMenuFragment().apply { arguments = args }
        }
    }
}

/** Shows and hides [SideravenContextMenuFragment] through the browser fragment's FragmentManager. */
class FragmentSideravenContextMenuView(
    private val fragmentManager: FragmentManager,
) : SideravenContextMenuView {
    private fun existing(): SideravenContextMenuFragment? =
        fragmentManager.findFragmentByTag(SIDERAVEN_CONTEXT_MENU_TAG) as? SideravenContextMenuFragment

    override fun isShowing(): Boolean = existing() != null

    override fun show(
        tabId: String,
        title: String,
        entries: List<SideravenContextMenuEntry>,
        feature: SideravenContextMenuFeature,
    ) {
        if (existing() != null) return
        val fragment = SideravenContextMenuFragment.create(tabId, title, entries)
        fragment.feature = feature
        fragment.show(fragmentManager, SIDERAVEN_CONTEXT_MENU_TAG)
    }

    override fun reattach(feature: SideravenContextMenuFeature) {
        existing()?.feature = feature
    }

    override fun hide() {
        existing()?.let { fragment ->
            fragment.feature = null
            fragmentManager.beginTransaction().remove(fragment).commitAllowingStateLoss()
        }
    }
}
