/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pt.dweep.sideraven.ui.SideravenTourSheet

/**
 * The first-run tour (ticket 34): three steps over Spaces, Essentials and the modes.
 *
 * It shows once on a genuinely fresh install, never over an upgrade, and can be replayed from
 * Sideraven Settings. Skip, finish and dismissing the overlay all mark it seen.
 */
object SideravenTour {
    const val TAG = "sideraven_tour"
    internal const val PREFS = "sideraven_tour"
    private const val SEEN = "seen"

    /** Shows the tour if this is a fresh, unseen install. The gate reads disk, so it runs off-main. */
    fun maybeShow(activity: FragmentActivity) {
        activity.lifecycleScope.launch {
            val showNow = withContext(Dispatchers.IO) { shouldShow(activity) }
            if (
                showNow &&
                !activity.isFinishing &&
                !activity.isDestroyed &&
                // The activity may have saved state while the disk read ran (screen off, background).
                !activity.supportFragmentManager.isStateSaved
            ) {
                show(activity.supportFragmentManager)
            }
        }
    }

    /** Shows the tour, unless it is already on screen. */
    fun show(fragmentManager: FragmentManager) {
        if (fragmentManager.findFragmentByTag(TAG) != null) return
        SideravenTourSheet().show(fragmentManager, TAG)
    }

    fun markSeen(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(SEEN, true).apply()
    }

    fun hasSeen(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(SEEN, false)

    fun shouldShow(context: Context): Boolean = shouldShow(hasSeen(context), isFreshInstall(context))

    /** The gate itself: unseen, and a fresh install rather than an upgrade. */
    internal fun shouldShow(
        seen: Boolean,
        freshInstall: Boolean,
    ): Boolean = !seen && freshInstall

    internal fun isFreshInstall(context: Context): Boolean {
        val info =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
        // An upgrade moves lastUpdateTime past firstInstallTime; a fresh install has them equal.
        return info.firstInstallTime == info.lastUpdateTime
    }
}
