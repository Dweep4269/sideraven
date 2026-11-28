/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.content.Context
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pt.dweep.sideraven.ui.SideravenWhatsNewSheet

/**
 * The in-app changelog (ticket 36): after a version change, the current release's notes and images
 * from `docs/changelog` and `docs/readme/changelog`, bundled as assets. Dismissed per version;
 * never on a fresh install's first run (the tour owns that moment); reopenable from Sideraven
 * Settings.
 */
object SideravenWhatsNew {
    const val TAG = "sideraven_whats_new"
    internal const val PREFS = "sideraven_whats_new"
    private const val LAST_VERSION = "last_version"

    /** Must match the bundled changelog file (`docs/changelog/<version>.md`). */
    const val CURRENT_VERSION = "1.3.0"

    fun maybeShow(activity: FragmentActivity) {
        activity.lifecycleScope.launch {
            // One quiet update check per session, whether or not the notes open (ticket 37).
            launch { SideravenUpdateRepository.check() }
            val app = activity.applicationContext
            val fresh = withContext(Dispatchers.IO) { SideravenTour.isFreshInstall(app) }
            val seen = withContext(Dispatchers.IO) { lastVersion(app) }
            when {
                // A fresh install meets the tour instead; the notes wait for the next update.
                fresh -> withContext(Dispatchers.IO) { markSeen(app) }
                shouldShow(seen, CURRENT_VERSION, freshInstall = false) &&
                    !activity.isFinishing &&
                    !activity.isDestroyed &&
                    // The activity may have saved state while the gate read disk (screen off, background).
                    !activity.supportFragmentManager.isStateSaved ->
                    show(activity.supportFragmentManager)
            }
        }
    }

    /** Reopens the current version's notes, from Settings. */
    fun show(fragmentManager: FragmentManager) {
        if (fragmentManager.findFragmentByTag(TAG) != null) return
        SideravenWhatsNewSheet().show(fragmentManager, TAG)
    }

    fun markSeen(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(LAST_VERSION, CURRENT_VERSION).apply()
    }

    fun hasSeen(context: Context): Boolean = lastVersion(context) == CURRENT_VERSION

    internal fun lastVersion(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(LAST_VERSION, null)

    internal fun shouldShow(
        lastVersion: String?,
        currentVersion: String,
        freshInstall: Boolean,
    ): Boolean = !freshInstall && lastVersion != currentVersion
}

/** One block of the changelog's small Markdown subset. */
internal sealed interface ChangelogBlock {
    data class Heading(val text: String) : ChangelogBlock

    data class Bullet(val text: String) : ChangelogBlock

    data class Paragraph(val text: String) : ChangelogBlock

    /** `![alt](path)`: the image's description and its path or URL. */
    data class Image(val alt: String, val path: String) : ChangelogBlock
}

/** `![alt](path)` on its own line; the path may be a repo path or a URL. */
private val changelogImage = Regex("""^!\[([^\]]*)]\(([^)\s]+)\)$""")

/** The changelog's headings, bullets, paragraphs and images. */
internal fun parseChangelog(text: String): List<ChangelogBlock> =
    text.lines().mapNotNull { raw ->
        val line = raw.trim()
        when {
            line.isEmpty() -> null
            line.startsWith("# ") -> ChangelogBlock.Heading(line.removePrefix("# ").trim())
            line.startsWith("## ") -> ChangelogBlock.Heading(line.removePrefix("## ").trim())
            line.startsWith("- ") -> ChangelogBlock.Bullet(line.removePrefix("- ").trim())
            else ->
                changelogImage.matchEntire(line)?.let { match ->
                    ChangelogBlock.Image(alt = match.groupValues[1], path = match.groupValues[2])
                } ?: ChangelogBlock.Paragraph(line)
        }
    }
