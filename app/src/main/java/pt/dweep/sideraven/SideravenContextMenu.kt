/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.view.HapticFeedbackConstants
import androidx.fragment.app.FragmentManager
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.map
import mozilla.components.browser.state.selector.findTabOrCustomTab
import mozilla.components.browser.state.selector.findTabOrCustomTabOrSelectedTab
import mozilla.components.browser.state.state.SessionState
import mozilla.components.browser.state.store.BrowserStore
import mozilla.components.concept.engine.EngineView
import mozilla.components.concept.engine.HitResult
import mozilla.components.feature.contextmenu.ContextMenuCandidate
import mozilla.components.feature.contextmenu.ContextMenuUseCases
import mozilla.components.feature.contextmenu.facts.ContextMenuFacts
import mozilla.components.lib.state.ext.flowScoped
import mozilla.components.support.base.Component
import mozilla.components.support.base.facts.Action as FactAction
import mozilla.components.support.base.facts.Fact
import mozilla.components.support.base.facts.collect
import mozilla.components.support.base.feature.LifecycleAwareFeature
import pt.dweep.sideraven.ui.menu.FragmentSideravenContextMenuView

/** One action in the link/image long-press menu, keeping the upstream candidate's id and label. */
data class SideravenContextMenuEntry(
    val id: String,
    val label: String,
)

/** The candidates that apply to this tab and hit result, in their original order. */
fun sideravenContextMenuEntries(
    candidates: List<ContextMenuCandidate>,
    tab: SessionState,
    hitResult: HitResult,
): List<SideravenContextMenuEntry> =
    candidates
        .filter { candidate -> candidate.showFor(tab, hitResult) }
        .map { candidate -> SideravenContextMenuEntry(candidate.id, candidate.label) }

private const val MAX_TITLE_LENGTH = 2500

private fun String.takeOrReplace(
    maximumLength: Int,
    replacement: String,
): String = if (length > maximumLength) replacement else this

/** The link/image title shown above the menu, matching the upstream context menu's choice. */
fun sideravenContextMenuTitle(hitResult: HitResult): String =
    when (hitResult) {
        is HitResult.UNKNOWN -> hitResult.src
        is HitResult.IMAGE_SRC -> hitResult.uri
        is HitResult.IMAGE ->
            if (hitResult.title.isNullOrBlank()) {
                hitResult.src.takeOrReplace(MAX_TITLE_LENGTH, "image")
            } else {
                hitResult.title.toString()
            }
        is HitResult.VIDEO -> if (hitResult.title.isNullOrBlank()) hitResult.src else hitResult.title.toString()
        is HitResult.AUDIO -> if (hitResult.title.isNullOrBlank()) hitResult.src else hitResult.title.toString()
        else -> "about:blank"
    }

private fun emitDisplayFact(labels: String) {
    Fact(
        component = Component.FEATURE_CONTEXTMENU,
        action = FactAction.DISPLAY,
        item = ContextMenuFacts.Items.MENU,
        value = labels,
    ).collect()
}

private fun emitClickFact(candidate: ContextMenuCandidate) {
    Fact(
        component = Component.FEATURE_CONTEXTMENU,
        action = FactAction.CLICK,
        item = ContextMenuFacts.Items.ITEM,
        metadata = mapOf("item" to candidate.id),
    ).collect()
}

private fun emitCancelMenuFact() {
    Fact(
        component = Component.FEATURE_CONTEXTMENU,
        action = FactAction.CANCEL,
        item = ContextMenuFacts.Items.MENU,
    ).collect()
}

/** The presentation side of [SideravenContextMenuFeature], replaceable in unit tests. */
interface SideravenContextMenuView {
    fun isShowing(): Boolean

    fun show(
        tabId: String,
        title: String,
        entries: List<SideravenContextMenuEntry>,
        feature: SideravenContextMenuFeature,
    )

    fun reattach(feature: SideravenContextMenuFeature)

    fun hide()
}

/**
 * App-level replacement for android-components' `ContextMenuFeature` (ticket 41). It observes the
 * selected tab's hit result like the upstream feature, consumes it on selection/cancel, emits the
 * same context-menu facts and keeps the `shouldHide` Private-lock semantics, but presents the
 * actions through Sideraven's own menu panel instead of Fenix's Material dialog.
 */
class SideravenContextMenuFeature(
    private val store: BrowserStore,
    private val candidates: List<ContextMenuCandidate>,
    private val useCases: ContextMenuUseCases,
    private val view: SideravenContextMenuView,
    private val haptic: () -> Unit = {},
    private val tabId: String? = null,
    private val mainDispatcher: CoroutineDispatcher = Dispatchers.Main,
    private val shouldHide: () -> Boolean = { false },
) : LifecycleAwareFeature {
    private var scope: CoroutineScope? = null

    override fun start() {
        scope =
            store.flowScoped(dispatcher = mainDispatcher) { flow ->
                flow
                    .map { state -> state.findTabOrCustomTabOrSelectedTab(tabId) }
                    .distinctUntilChangedBy { it?.content?.hitResult }
                    .collect { state ->
                        val hitResult = state?.content?.hitResult
                        if (hitResult != null) {
                            showContextMenu(state, hitResult)
                        } else {
                            hideContextMenu()
                        }
                    }
            }
    }

    override fun stop() {
        scope?.cancel()
        if (shouldHide()) {
            hideContextMenu()
        }
    }

    internal fun showContextMenu(
        tab: SessionState,
        hitResult: HitResult,
    ) {
        if (view.isShowing()) {
            view.reattach(this)
            return
        }
        val entries = sideravenContextMenuEntries(candidates, tab, hitResult)
        if (entries.isEmpty()) {
            useCases.consumeHitResult(tab.id)
            return
        }
        haptic()
        emitDisplayFact(entries.map { it.label }.joinToString())
        view.show(tab.id, sideravenContextMenuTitle(hitResult), entries, this)
    }

    internal fun hideContextMenu() {
        emitCancelMenuFact()
        view.hide()
    }

    internal fun onMenuItemSelected(
        tabId: String,
        itemId: String,
    ) {
        val tab = store.state.findTabOrCustomTab(tabId) ?: return
        val candidate = candidates.find { it.id == itemId } ?: return
        useCases.consumeHitResult(tab.id)
        tab.content.hitResult?.let { hitResult ->
            candidate.action.invoke(tab, hitResult)
            emitClickFact(candidate)
        }
    }

    internal fun onMenuCancelled(tabId: String) {
        useCases.consumeHitResult(tabId)
    }
}

/**
 * Builds the production feature with the same parameter names/order as the upstream
 * `ContextMenuFeature`, so the Fenix hook only swaps the constructor.
 */
fun sideravenContextMenuFeature(
    fragmentManager: FragmentManager,
    store: BrowserStore,
    candidates: List<ContextMenuCandidate>,
    engineView: EngineView,
    useCases: ContextMenuUseCases,
    tabId: String? = null,
    shouldHide: () -> Boolean = { false },
): SideravenContextMenuFeature =
    SideravenContextMenuFeature(
        store = store,
        candidates = candidates,
        useCases = useCases,
        view = FragmentSideravenContextMenuView(fragmentManager),
        haptic = {
            engineView.asView().performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        },
        tabId = tabId,
        shouldHide = shouldHide,
    )
