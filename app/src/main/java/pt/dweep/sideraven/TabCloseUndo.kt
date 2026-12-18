/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.mozilla.fenix.R
import org.mozilla.fenix.ext.tabClosedUndoMessage

/** How long the tab-close undo prompt stays up; ~5s, matching the old undo feel. */
const val TAB_CLOSE_UNDO_TIMEOUT_MS = 5_000L

/** Where a tab-close undo came from, for its context-specific message. */
enum class TabCloseSource {
    Tab,
    Pane,
    PinnedTab,
    EssentialTab,
    InactiveTabs,
    SpaceTabs,
    SpaceDeleted,
}

/** One tab-close operation to remember: the source/count and the split before closing. */
data class TabCloseUndoInfo(
    val source: TabCloseSource,
    val count: Int = 1,
    val isPrivate: Boolean = false,
    val splitBefore: SplitGroup? = null,
)

/** The context-aware wording for one close path. */
fun tabCloseUndoMessage(
    context: Context,
    source: TabCloseSource,
    count: Int,
    isPrivate: Boolean = false,
    spaceName: String = "",
): String =
    when (source) {
        TabCloseSource.Tab -> context.tabClosedUndoMessage(isPrivate)
        TabCloseSource.Pane -> context.getString(R.string.sideraven_undo_pane_closed)
        TabCloseSource.PinnedTab -> context.getString(R.string.sideraven_undo_pinned_closed)
        TabCloseSource.EssentialTab -> context.getString(R.string.sideraven_undo_essential_closed)
        TabCloseSource.InactiveTabs ->
            context.resources.getQuantityString(R.plurals.sideraven_undo_inactive_closed, count, count)
        TabCloseSource.SpaceTabs ->
            context.resources.getQuantityString(R.plurals.sideraven_closed_tabs, count, count)
        TabCloseSource.SpaceDeleted -> context.getString(R.string.sideraven_space_deleted, spaceName)
    }

/**
 * The app-wide seam for offering the one Sideraven tab-close undo prompt. The Sidebar host
 * installs a [Presenter] while composed; split pane closes and other close paths offer through
 * [offer] so every close gets the same prompt. The presenter restores the split snapshot after
 * the close's own undo work (tab restore, Space restore) runs.
 */
object TabCloseUndo {
    interface Presenter {
        fun show(
            message: String,
            splitBefore: SplitGroup?,
            onUndo: () -> Unit,
        )
    }

    @Volatile
    var presenter: Presenter? = null

    fun offer(
        message: String,
        splitBefore: SplitGroup? = null,
        onUndo: () -> Unit,
    ) {
        presenter?.show(message, splitBefore, onUndo)
    }
}

/** The currently visible prompt; [id] keys its timeout so a replacement restarts the clock. */
data class UndoPrompt(
    val id: Long,
    val message: String,
    val onUndo: () -> Unit,
)

/**
 * One prompt at a time: a new close replaces the visible one (only the latest closes' undo
 * remains, matching Fenix's single undo-history slot), Undo consumes it once, and expiry only
 * clears the same prompt it was scheduled for. Compose observes [prompt].
 */
class TabCloseUndoController {
    var prompt by mutableStateOf<UndoPrompt?>(null)
        private set

    private var nextId = 0L

    fun show(
        message: String,
        onUndo: () -> Unit,
    ): UndoPrompt {
        val next = UndoPrompt(++nextId, message, onUndo)
        prompt = next
        return next
    }

    fun undo(): Boolean {
        val current = prompt ?: return false
        prompt = null
        current.onUndo()
        return true
    }

    /** Clears the prompt only if [id] is still the current one (a rapid close may have replaced it). */
    fun expire(id: Long): Boolean {
        if (prompt?.id != id) return false
        prompt = null
        return true
    }

    fun dismiss() {
        prompt = null
    }

    fun isShowing(): Boolean = prompt != null
}

/** Production presenter: runs the close's undo work, then restores the split snapshot it captured. */
class TabCloseUndoPresenter(
    private val controller: TabCloseUndoController,
    private val restoreSplit: (SplitGroup) -> Unit,
) : TabCloseUndo.Presenter {
    override fun show(
        message: String,
        splitBefore: SplitGroup?,
        onUndo: () -> Unit,
    ) {
        controller.show(message) {
            onUndo()
            splitBefore?.let(restoreSplit)
        }
    }
}
