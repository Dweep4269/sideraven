/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.components.menu

import android.app.Dialog
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
// SIDERAVEN-HOOK: menu haptics use Sideraven's helper instead of LocalHapticFeedback directly (31)
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat.Type.systemBars
import androidx.fragment.compose.content
import androidx.lifecycle.coroutineScope
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavOptions
import androidx.navigation.fragment.findNavController
import androidx.navigation.fragment.navArgs
import com.google.android.material.R as materialR
import com.google.android.material.bottomsheet.BottomSheetBehavior
// SIDERAVEN-HOOK: the menu dialog host is SideravenMenuDialog so no bottom-sheet silhouette flashes (ticket 28)
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
// SIDERAVEN-HOOK-END
import kotlin.getValue
import mozilla.components.compose.base.text.Text
import mozilla.components.compose.base.theme.Theme as FenixTheme
import mozilla.components.compose.menu.data.MenuAttribution
import mozilla.components.compose.menu.store.MenuState
import mozilla.components.compose.menu.store.MenuStore
import mozilla.components.compose.menu.ui.MenuItemIconRes
import mozilla.components.feature.automotive.isAndroidAutomotiveAvailable
import mozilla.components.lib.state.helpers.StoreProvider.Companion.composableStore
import mozilla.components.support.base.feature.ViewBoundFeatureWrapper
import mozilla.components.support.ktx.android.util.dpToPx
import mozilla.components.support.utils.ext.getWindowInsets
import mozilla.components.support.utils.ext.isLandscape
import mozilla.components.support.utils.ext.pixelSizeFor
import mozilla.components.support.utils.ext.top
import mozilla.telemetry.glean.private.NoExtras
import org.mozilla.fenix.GleanMetrics.Events
import org.mozilla.fenix.R
import org.mozilla.fenix.components.menu.compose.CustomizeMenuPopup
import org.mozilla.fenix.components.menu.configuration.BrowserMenuConfiguration
import org.mozilla.fenix.components.menu.configuration.CustomTabMenuConfiguration
import org.mozilla.fenix.components.menu.configuration.HomeMenuConfiguration
import org.mozilla.fenix.components.menu.middleware.MenuMiddleware
import org.mozilla.fenix.components.menu.middleware.MenuTelemetryMiddleware
import org.mozilla.fenix.ext.components
import org.mozilla.fenix.ext.isToolbarAtBottom
import org.mozilla.fenix.ext.nav
import org.mozilla.fenix.ext.openSetDefaultBrowserOption
import org.mozilla.fenix.ext.requireComponents
import org.mozilla.fenix.ipprotection.ui.IPProtectionSnackbarBinding
import org.mozilla.fenix.snackbar.FenixSnackbarDelegate
import org.mozilla.fenix.theme.getThemeProvider
import org.mozilla.fenix.translations.TranslationsEnabledSettings
import pt.dweep.sideraven.PreferencesSidebarModeStore
import pt.dweep.sideraven.Spaces
import pt.dweep.sideraven.collectAsState
import pt.dweep.sideraven.theme.SideravenTheme
import pt.dweep.sideraven.theme.effectiveAccent
import pt.dweep.sideraven.ui.menu.SideravenBrowserMenu
import pt.dweep.sideraven.ui.menu.SideravenMenuAnchor
import pt.dweep.sideraven.ui.menu.SideravenMenuForm
import pt.dweep.sideraven.ui.menu.SideravenMenuSheet
import pt.dweep.sideraven.ui.menu.sideravenMenuForm

private const val EXPANDED_OFFSET = 56
private const val HIDING_FRICTION = 0.9f
private const val MENU_ANIMATION_DURATION = 300L
private const val MENU_ANIMATION_START_OFFSET_RATIO = 0.2f
private const val PRIVATE_HOME_MENU_BACKGROUND_ALPHA = 100

/** A bottom sheet fragment hosting the customizable menu. */
class MenuFragment : BottomSheetDialogFragment() {
    private val args by navArgs<MenuFragmentArgs>()
    private val snackbarHostState = SnackbarHostState()
    private var bottomSheetBehavior: BottomSheetBehavior<View>? = null

    private val ipProtectionSnackbarBinding = ViewBoundFeatureWrapper<IPProtectionSnackbarBinding>()

    // SIDERAVEN-HOOK: shared animated-close handle for Back, key and menu-host dismissals (ticket 26)
    private val menuCloser = pt.dweep.sideraven.ui.menu.SideravenMenuCloser()
    // SIDERAVEN-HOOK-END

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        Events.toolbarMenuVisible.record(NoExtras())

        // SIDERAVEN-HOOK: transparent pre-show dialog host so no bottom-sheet silhouette flashes before the Compose panel (ticket 28)
        val privateHomeMenuBackground =
            if (args.accessPoint == MenuAccessPoint.Home &&
                requireComponents.appStore.state.mode.isPrivate
            ) {
                Color.BLACK.toDrawable().mutate().apply {
                    alpha = PRIVATE_HOME_MENU_BACKGROUND_ALPHA
                }
            } else {
                null
            }
        // SIDERAVEN-HOOK-END

        return object : pt.dweep.sideraven.ui.menu.SideravenMenuDialog(
            requireContext(),
            theme,
            privateHomeMenuBackground,
        ) {
                override fun onKeyDown(
                    keyCode: Int,
                    event: KeyEvent,
                ): Boolean {
                    // SIDERAVEN-HOOK: route the menu and Escape hardware keys through the animated close
                    if (event.action == KeyEvent.ACTION_DOWN &&
                        (event.keyCode == KeyEvent.KEYCODE_MENU || event.keyCode == KeyEvent.KEYCODE_ESCAPE)
                    ) {
                        // Repeats from a held down hardware key would otherwise keep dismissing
                        // and reopening the menu.
                        if (event.repeatCount == 0) {
                            menuCloser.close { dismissAllowingStateLoss() }
                        }
                        return true
                    }
                    // SIDERAVEN-HOOK-END
                    return super.onKeyDown(keyCode, event)
                }
            }
            .apply {
                // SIDERAVEN-HOOK: suppress the dialog window animation before show so it cannot compete with the panel grow
                window?.setWindowAnimations(0)
                // SIDERAVEN-HOOK-END
                setOnShowListener {
                    val safeActivity = activity ?: return@setOnShowListener
                    val isPrivate = safeActivity.components.appStore.state.mode.isPrivate

                    if (isPrivate && args.accessPoint == MenuAccessPoint.Home) {
                        window?.setBackgroundDrawable(
                            Color.BLACK.toDrawable().mutate().apply {
                                alpha = PRIVATE_HOME_MENU_BACKGROUND_ALPHA
                            }
                        )
                    }

                    val bottomSheet = findViewById<View?>(materialR.id.design_bottom_sheet)

                    bottomSheet?.let {
                        ViewCompat.setOnApplyWindowInsetsListener(it) { view, insets ->
                            val systemBarInsets = insets.getInsets(systemBars())
                            view.setPadding(0, systemBarInsets.top, 0, systemBarInsets.bottom)
                            insets
                        }
                    }
                    // SIDERAVEN-HOOK: transparent, handle-less full-window dialog for the Sideraven menu panel
                    bottomSheet?.setBackgroundColor(Color.TRANSPARENT)
                    // SIDERAVEN-HOOK-END

                    // https://bugzilla.mozilla.org/show_bug.cgi?id=1982004
                    // SIDERAVEN-HOOK: the Sideraven panel grows from the 3-dot anchor instead of the sheet sliding
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM &&
                        !pt.dweep.sideraven.ui.menu.sideravenMenuAnimatesFromAnchor()
                    ) {
                    // SIDERAVEN-HOOK-END
                        bottomSheet?.let { sheet ->
                            sheet.translationY = sheet.height * MENU_ANIMATION_START_OFFSET_RATIO
                            sheet
                                .animate()
                                .translationY(0f)
                                .setInterpolator(OvershootInterpolator())
                                .setDuration(MENU_ANIMATION_DURATION)
                                .start()
                        }
                    }

                    bottomSheetBehavior = bottomSheet?.let {
                        BottomSheetBehavior.from(it).apply {
                            // SIDERAVEN-HOOK: the Compose sheet fills the dialog window and positions its panel by anchor
                            val metrics = pt.dweep.sideraven.ui.menu.sideravenMenuSheetWindowMetrics(it, dialog?.window)
                            maxWidth = metrics.maxWidthPx
                            peekHeight = metrics.peekHeightPx
                            maxHeight = metrics.maxHeightPx
                            isDraggable = false
                            isHideable = false
                            // SIDERAVEN-HOOK-END
                            skipCollapsed = true
                            state = BottomSheetBehavior.STATE_EXPANDED
                            hideFriction = HIDING_FRICTION
                        }
                    }
                }
            }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        bottomSheetBehavior?.apply {
            // SIDERAVEN-HOOK: keep the transparent sheet full-window across rotation
            dialog?.findViewById<View?>(materialR.id.design_bottom_sheet)?.let { bottomSheet ->
                val metrics = pt.dweep.sideraven.ui.menu.sideravenMenuSheetWindowMetrics(bottomSheet, dialog?.window)
                maxWidth = metrics.maxWidthPx
                peekHeight = metrics.peekHeightPx
                maxHeight = metrics.maxHeightPx
            }
            // SIDERAVEN-HOOK-END
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ) = content {
        val context = requireContext()

        val menuStore by
            composableStore(
                MenuState(
                    menuGroups = emptyList(),
                    attribution =
                        if (args.accessPoint == MenuAccessPoint.External) {
                            MenuAttribution(
                                title =
                                    Text.Resource(
                                        R.string.browser_menu_powered_by2,
                                        listOf(context.getString(R.string.app_name)),
                                    ),
                                icon = MenuItemIconRes(R.drawable.ic_firefox),
                                showAtTop = context.isToolbarAtBottom(),
                            )
                        } else {
                            null
                        },
                )
            ) {
                buildMenuStore(it)
            }

        MenuFragmentContent(menuStore = menuStore)
    }

    @Composable
    private fun MenuFragmentContent(menuStore: MenuStore) {
        val context = requireContext()
        // SIDERAVEN-HOOK: the menu's long-press uses Sideraven's haptic vocabulary and Haptic feedback setting (31)
        val haptics = pt.dweep.sideraven.rememberSideravenHapticFeedback()
        val isMenuCustomizationAllowed = remember {
            args.accessPoint == MenuAccessPoint.Browser &&
                context.components.settings.isMenuCustomizationEnabled &&
                context.components.settings.isMenuCustomizationScreenEnabled
        }
        val theme = getThemeProvider().provideTheme()
        val isPrivateTheme = theme == FenixTheme.Private
        val darkTheme = theme == FenixTheme.Dark || theme == FenixTheme.Oled
        val pureBlack = theme == FenixTheme.Oled
        val modeStore = remember(context) { PreferencesSidebarModeStore.get(context) }
        val sidebarWidth by modeStore.sidebarWidth.collectAsState()
        // SIDERAVEN-HOOK: the menu panel follows the Sideraven Animations setting and shares its list state with dismiss drag (ticket 26)
        val animations by modeStore.animations.collectAsState()
        val menuListState = androidx.compose.foundation.lazy.rememberLazyListState()
        // SIDERAVEN-HOOK-END
        val chosenAccent by modeStore.accent.collectAsState()
        val currentSpaceAccent = remember(context) { Spaces.get(context).data.current.accent }
        val spaceAccent = if (isPrivateTheme) null else effectiveAccent(currentSpaceAccent, chosenAccent)
        val form = remember(context) { sideravenMenuForm(context.resources.configuration.smallestScreenWidthDp) }
        val anchor =
            remember(args.anchorLeft, args.anchorTop, args.anchorRight, args.anchorBottom) {
                if (args.anchorRight > args.anchorLeft && args.anchorBottom > args.anchorTop) {
                    SideravenMenuAnchor(
                        left = args.anchorLeft,
                        top = args.anchorTop,
                        right = args.anchorRight,
                        bottom = args.anchorBottom,
                    )
                } else {
                    null
                }
            }

        // SIDERAVEN-HOOK: provide the Sideraven Animations setting to the menu panel (ticket 26)
        pt.dweep.sideraven.ui.menu.SideravenMenuMotionHost(animations) {
            // SIDERAVEN-HOOK-END
        // SIDERAVEN-HOOK: Zen theme for the Sideraven menu panel (Private keeps Fenix's colours; Darkest is pure black)
        SideravenTheme(
            darkTheme = darkTheme,
            isPrivate = isPrivateTheme,
            spaceAccent = spaceAccent,
            pureBlack = pureBlack,
        ) {
            // SIDERAVEN-HOOK-END
            // SIDERAVEN-HOOK: Sideraven haptic vocabulary and Haptic feedback setting for the menu panel (31)
            pt.dweep.sideraven.SideravenHapticsHost {
            // SIDERAVEN-HOOK-END
            // SIDERAVEN-HOOK: Back closes through the animated panel shrink before dismissing (ticket 26)
            BackHandler { menuCloser.close { dismissAllowingStateLoss() } }
            // SIDERAVEN-HOOK-END

            var showCustomizeMenuPopup by remember { mutableStateOf(false) }
            var popupOffset by remember { mutableStateOf<Offset?>(null) }

            Box(
                modifier =
                    Modifier.then(
                        if (isMenuCustomizationAllowed) {
                            Modifier.pointerInput(Unit) {
                                detectLongPress(haptics) { offset ->
                                    popupOffset = offset
                                    showCustomizeMenuPopup = true
                                }
                            }
                        } else {
                            Modifier
                        }
                    )
            ) {
                // SIDERAVEN-HOOK: host and render the Sideraven 3-dot panel
                SideravenMenuSheet(
                    form = form,
                    sidebarWidth = sidebarWidth,
                    anchor = anchor,
                    onDismissRequest = ::dismiss,
                    snackbarHostState = snackbarHostState,
                    closer = menuCloser,
                    listAtEnd = { !menuListState.canScrollForward },
                ) {
                    SideravenBrowserMenu(
                        store = menuStore,
                        modifier = Modifier.testTag(MenuTestTag.MAIN_MENU),
                        form = form,
                        listState = menuListState,
                    )
                }
                // SIDERAVEN-HOOK-END

                CustomizeMenuPopupContainer(
                    popupOffset = popupOffset,
                    showPopup = showCustomizeMenuPopup,
                    onDismiss = { showCustomizeMenuPopup = false },
                    onCustomizeMenuClick = {
                        showCustomizeMenuPopup = false
                        nav(
                            id = R.id.menuFragment,
                            directions = MenuFragmentDirections.actionMenuFragmentToCustomizeMenuFragment(),
                            options = NavOptions.Builder().setPopUpTo(R.id.menuFragment, true).build(),
                        )
                    },
                )
            }
            // SIDERAVEN-HOOK: close the Sideraven haptics host (31)
            }
            // SIDERAVEN-HOOK-END
        }
        // SIDERAVEN-HOOK: close the menu-panel motion host (ticket 26)
        }
        // SIDERAVEN-HOOK-END
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        ipProtectionSnackbarBinding.set(
            feature =
                IPProtectionSnackbarBinding(
                    appStore = requireComponents.appStore,
                    context = requireContext(),
                    navController = findNavController(),
                    snackbarDelegate =
                        FenixSnackbarDelegate(
                            snackbarHostState = snackbarHostState,
                            scope = viewLifecycleOwner.lifecycleScope,
                            context = requireContext(),
                        ),
                ),
            owner = this,
            view = view,
        )
    }

    private fun calculateMenuSheetWidth(): Int {
        val isLandscape = requireContext().isLandscape()
        val screenWidthPx = requireContext().resources.configuration.screenWidthDp.dpToPx(resources.displayMetrics)
        val totalHorizontalPadding = 2 * pixelSizeFor(R.dimen.browser_menu_padding)
        val minScreenWidth = pixelSizeFor(R.dimen.browser_menu_max_width) + totalHorizontalPadding

        // We only want to restrict the width of the menu if the device is in landscape mode AND the
        // device's screen width is smaller than the menu's max width and total horizontal padding combined.
        // Otherwise, the menu being at max width would still leave sufficient padding on each side in landscape mode.
        return if (isLandscape && screenWidthPx < minScreenWidth) {
            screenWidthPx - totalHorizontalPadding
        } else {
            pixelSizeFor(R.dimen.browser_menu_max_width)
        }
    }

    private fun calculateMenuSheetHeight(): Int {
        val bottomSheet = dialog?.findViewById<View?>(materialR.id.design_bottom_sheet)
        val topBarHeight = bottomSheet?.getWindowInsets()?.top() ?: 0

        val orientationMaxHeight =
            if (requireContext().isLandscape()) {
                resources.displayMetrics.heightPixels
            } else {
                resources.displayMetrics.heightPixels - EXPANDED_OFFSET.dpToPx(resources.displayMetrics)
            }

        return orientationMaxHeight - topBarHeight
    }

    private fun buildMenuItemProvidersFactory(): MenuItemProvidersFactory {
        val components = requireComponents
        val context = requireContext()
        val activity = requireActivity()

        return MenuItemProvidersFactory(
            context = context,
            accessPoint = args.accessPoint,
            target =
                when (args.accessPoint) {
                    MenuAccessPoint.Home -> MenuTarget.Home
                    MenuAccessPoint.Browser -> MenuTarget.BrowserTab
                    MenuAccessPoint.External ->
                        args.customTabSessionId?.let { MenuTarget.CustomTab(it, args.isSandboxCustomTab) }
                            ?: MenuTarget.BrowserTab
                },
            browserStore = components.core.store,
            appStore = components.appStore,
            ipProtectionStore = components.ipProtection.store,
            syncStore = components.backgroundServices.syncStore,
            httpClient = components.core.client,
            historyStorage = components.core.historyStorage,
            bookmarksStorage = components.core.bookmarksStorage,
            pinnedSiteStorage = components.core.pinnedSiteStorage,
            tabCollectionStorage = components.core.tabCollectionStorage,
            permissionStorage = components.core.permissionStorage,
            useCases = components.useCases,
            addonManager = components.addonManager,
            engine = components.core.engine,
            settings = components.settings,
            summarizeFeatureSettings = components.core.summarizeFeatureSettings,
            summarizeEligibilityChecker = components.core.summarizationEligibilityChecker,
            translationsSettings = TranslationsEnabledSettings.dataStore(context),
            isAndroidAutomotiveAvailable = context.isAndroidAutomotiveAvailable(),
            quitApplicationDelegate = activity::finishAndRemoveTask,
            setAsDefaultBrowserDelegate = activity::openSetDefaultBrowserOption,
            menuViewScope = viewLifecycleOwner.lifecycle.coroutineScope,
            applicationScope = components.applicationScope,
        )
    }

    private fun buildMenuStore(initialState: MenuState): MenuStore {
        val menuItemsRegistry = buildMenuItemsRegistry()

        return MenuStore(
            initialState = initialState,
            middleware =
                listOf(
                    MenuMiddleware(
                        menuBuilder = MenuBuilder(menuItemsRegistry),
                        eventRouter =
                            MenuItemEventRouter(
                                registry = menuItemsRegistry,
                                // SIDERAVEN-HOOK: route item dismiss/navigation through the animated panel close (ticket 26)
                                host =
                                    pt.dweep.sideraven.ui.menu.SideravenMenuHost(
                                        delegate = DefaultMenuHost(findNavController()),
                                        closer = menuCloser,
                                        canNavigateBackTo = { destinationId ->
                                            findNavController().currentBackStack.value.any { it.destination.id == destinationId }
                                        },
                                    ),
                                // SIDERAVEN-HOOK-END
                            ),
                        scope = viewLifecycleOwner.lifecycle.coroutineScope,
                    ),
                    MenuTelemetryMiddleware(accessPoint = args.accessPoint),
                ),
        )
    }

    private fun buildMenuItemsRegistry() =
        MenuItemsRegistry(
            configuration = buildMenuConfigurationFor(args.accessPoint),
            resolver = buildMenuItemProvidersFactory()::buildProviderFor,
        )

    private fun buildMenuConfigurationFor(menuAccessPoint: MenuAccessPoint) =
        when (menuAccessPoint) {
            MenuAccessPoint.Browser ->
                BrowserMenuConfiguration.sections(
                    isToolbarAtBottom = requireContext().isToolbarAtBottom(),
                    isExpandedToolbarEnabled = requireComponents.settings.shouldUseExpandedToolbar,
                    customizationInfo = requireComponents.menuCustomizationRepository.customizedMenuInfo.value,
                )
            MenuAccessPoint.Home -> HomeMenuConfiguration.sections()
            MenuAccessPoint.External ->
                CustomTabMenuConfiguration.sections(
                    isToolbarAtBottom = requireContext().isToolbarAtBottom(),
                    shouldShowExtensions = requireComponents.settings.shouldShowCustomTabExtensions,
                )
        }
}

@Composable
private fun CustomizeMenuPopupContainer(
    popupOffset: Offset?,
    showPopup: Boolean,
    onDismiss: () -> Unit,
    onCustomizeMenuClick: () -> Unit,
) {
    if (showPopup) {
        CustomizeMenuPopup(
            popupOffset = popupOffset,
            onDismissRequest = onDismiss,
            onCustomizeMenuClick = onCustomizeMenuClick,
        )
    }
}

private suspend fun PointerInputScope.detectLongPress(
    haptics: HapticFeedback,
    onLongPress: (Offset) -> Unit,
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val startPosition = down.position

        if (awaitLongPressOrCancellation(down.id, startPosition)) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            onLongPress(startPosition)
            consumeRemainingPointerEvents()
        }
    }
}

private suspend fun AwaitPointerEventScope.awaitLongPressOrCancellation(
    pointerId: PointerId,
    startPosition: Offset,
): Boolean {
    return try {
        withTimeout(viewConfiguration.longPressTimeoutMillis) {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val pointerChange = event.changes.firstOrNull { it.id == pointerId } ?: event.changes.firstOrNull()

                if (pointerChange == null || !pointerChange.pressed) {
                    return@withTimeout false
                }

                val dx = pointerChange.position.x - startPosition.x
                val dy = pointerChange.position.y - startPosition.y
                val touchSlop = viewConfiguration.touchSlop
                if (dx * dx + dy * dy > touchSlop * touchSlop) {
                    return@withTimeout false
                }
            }
        }
        false
    } catch (_: PointerEventTimeoutCancellationException) {
        true
    }
}

private suspend fun AwaitPointerEventScope.consumeRemainingPointerEvents() {
    do {
        val event = awaitPointerEvent(PointerEventPass.Initial)
        event.changes.forEach { it.consume() }
    } while (event.changes.any { it.pressed })
}
