/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import mozilla.components.feature.contextmenu.R as contextMenuR

/** How long a Sideraven notice prompt stays up; ~5s, matching the undo prompt. */
const val SIDERAVEN_NOTICE_TIMEOUT_MS = 5_000L

/** The currently visible notice; [id] keys its timeout so a replacement restarts the clock. */
data class NoticePrompt(
    val id: Long,
    val message: String,
    val actionLabel: String,
    val onAction: () -> Unit,
)

/**
 * The app-wide seam for Sideraven notice prompts (ticket 42): short confirmations with one action,
 * shown in the same panel and position as the tab-close undo prompt. The Sidebar host installs a
 * [Presenter] while composed; callers offer through [offer] and fall back to Fenix when no host is
 * present.
 */
object SideravenNotice {
    interface Presenter {
        fun show(
            message: String,
            actionLabel: String,
            onAction: () -> Unit,
        )
    }

    @Volatile
    var presenter: Presenter? = null

    /** Returns false when no Sideraven host is installed, so the caller can keep its old snackbar. */
    fun offer(
        message: String,
        actionLabel: String,
        onAction: () -> Unit,
    ): Boolean {
        val current = presenter ?: return false
        current.show(message, actionLabel, onAction)
        return true
    }

    /**
     * Routes the context menu's "New tab opened" / "New private tab opened" confirmations to the
     * Sideraven notice prompt. Other context-menu snackbars return false and stay with Fenix.
     */
    fun offerContextMenuMessage(
        context: Context,
        @StringRes text: Int,
        @StringRes action: Int,
        onAction: (() -> Unit)?,
    ): Boolean {
        val isNewTab =
            text == contextMenuR.string.mozac_feature_contextmenu_snackbar_new_tab_opened ||
                text == contextMenuR.string.mozac_feature_contextmenu_snackbar_new_private_tab_opened
        if (!isNewTab || action == 0 || onAction == null) return false
        return offer(
            message = context.getString(text),
            actionLabel = context.getString(action),
            onAction = onAction,
        )
    }
}

/**
 * One notice at a time: a new notice replaces the visible one and restarts its timeout, its
 * action consumes it once, and expiry only clears the same notice it was scheduled for.
 */
class SideravenNoticeController : SideravenNotice.Presenter {
    var prompt by mutableStateOf<NoticePrompt?>(null)
        private set

    private var nextId = 0L

    override fun show(
        message: String,
        actionLabel: String,
        onAction: () -> Unit,
    ) {
        prompt = NoticePrompt(++nextId, message, actionLabel, onAction)
    }

    fun activate(): Boolean {
        val current = prompt ?: return false
        prompt = null
        current.onAction()
        return true
    }

    /** Clears the notice only if [id] is still the current one (a newer notice may have replaced it). */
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
