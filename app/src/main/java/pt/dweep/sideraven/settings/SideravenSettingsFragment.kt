/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.settings

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.util.TypedValue
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.AttrRes
import androidx.annotation.DrawableRes
import androidx.appcompat.R as appcompatR
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.content.ContextCompat
import androidx.navigation.fragment.findNavController
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceGroup
import org.mozilla.fenix.R
import org.mozilla.fenix.e2e.SystemInsetsPaddedFragment
import org.mozilla.fenix.ext.showToolbar
import org.mozilla.fenix.settings.scrollToPreferenceWithHighlight
import pt.dweep.sideraven.BackupAuto
import pt.dweep.sideraven.SidebarGate
import pt.dweep.sideraven.SidebarTier
import pt.dweep.sideraven.SideravenTour
import pt.dweep.sideraven.SideravenUpdateRepository
import pt.dweep.sideraven.SideravenWhatsNew
import pt.dweep.sideraven.UpdateCheck
import pt.dweep.sideraven.sync.ZenSyncPreferences

/** A settings row's icon, tinted to the theme's muted content colour (or [tintAttr]). */
private fun Context.settingsIcon(
    @DrawableRes id: Int,
    @AttrRes tintAttr: Int = appcompatR.attr.colorControlNormal,
): Drawable? =
    AppCompatResources.getDrawable(this, id)?.mutate()?.apply {
        setTint(themeColor(tintAttr))
    }

/** Resolves [attr] to a colour, falling back when a test theme does not define it. */
private fun Context.themeColor(@AttrRes attr: Int): Int {
    val value = TypedValue()
    theme.resolveAttribute(attr, value, true)
    return when {
        value.resourceId != 0 -> ContextCompat.getColor(this, value.resourceId)
        value.data != 0 -> value.data
        else -> Color.BLACK
    }
}

/**
 * Sideraven Settings: everything Sideraven adds, apart from Fenix's own settings.
 * Reached from the Sideraven entry near the top of Settings. Opened plain it lists the categories;
 * opened with a [SideravenSettings.ARG_CATEGORY] it shows that category's screen. Fenix's own
 * settings search reaches a row by putting its category in the key (ticket 35).
 */
class SideravenSettingsFragment : PreferenceFragmentCompat(), SystemInsetsPaddedFragment {
    // Backup's file pickers; registered with the fragment, used from the Backup screen.
    private val exportFile = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> uri?.let { BackupPreferences.export(requireContext(), it) } }
    private val importFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { BackupPreferences.confirmImport(requireContext(), it) } }
    private val backupFolder = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let {
            BackupAuto.chooseFolder(requireContext(), it) {
                view?.post { if (isResumed) showBackupScreen() }
            }
        }
    }

    private val category: SettingsCategory?
        get() =
            arguments?.getString(SideravenSettings.ARG_CATEGORY)?.let { name -> SettingsCategory.entries.firstOrNull { it.name == name } }
                ?: arguments?.getString(SideravenSettings.ARG_SCROLL_TO)?.let(SideravenSettings::categoryOf)

    override fun onCreatePreferences(
        savedInstanceState: Bundle?,
        rootKey: String?,
    ) {
        preferenceScreen = preferenceManager.createPreferenceScreen(requireContext())
    }

    private fun showBackupScreen() {
        val screen = preferenceScreen ?: return
        BackupPreferences.install(
            requireContext(),
            screen,
            onExport = { exportFile.launch(BackupPreferences.fileName()) },
            // Some file managers don't label JSON as such; the file's own contents decide.
            onImport = { importFile.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
            onChooseFolder = { backupFolder.launch(null) },
            onAutoChanged = { view?.post { if (isResumed) showBackupScreen() } },
        )
    }

    override fun onResume() {
        super.onResume()
        val category = category
        showToolbar(getString(category?.title ?: R.string.sideraven_settings_title))
        when (category) {
            null -> SideravenSettings.installMenu(this)
            SettingsCategory.Backup -> showBackupScreen()
            else -> SideravenSettings.installCategory(this, category)
        }
        // Fenix's settings search opens the category with the row key in `preference_to_scroll_to`.
        if (category != null) {
            arguments?.getString(SideravenSettings.ARG_SCROLL_TO)?.let { raw ->
                arguments?.remove(SideravenSettings.ARG_SCROLL_TO)
                val rowKey = SideravenSettings.rowKeyOf(raw)
                if (rowKey.isNotEmpty()) scrollToPreferenceWithHighlight(rowKey)
            }
        }
    }
}

/** What Sideraven Settings holds, and the entry that leads to it. */
object SideravenSettings {
    const val ENTRY_KEY = "sideraven_settings_entry"
    const val NARROW_NOTE_KEY = "sideraven_settings_narrow_note"
    const val REPLAY_KEY = "sideraven_replay_tour"
    const val WHATS_NEW_KEY = "sideraven_whats_new"
    const val CATEGORY_PREFIX = "sideraven_category."
    const val ARG_CATEGORY = "category"
    const val ARG_SCROLL_TO = "preference_to_scroll_to"

    /** The category and row are carried together through Fenix's search, which passes only the key. */
    private const val KEY_SEPARATOR = ':'

    /** The first screen: the categories, each opening its own screen. */
    fun installMenu(fragment: PreferenceFragmentCompat) {
        val context = fragment.requireContext()
        val screen = fragment.preferenceScreen ?: return
        installMenu(
            context = context,
            screen = screen,
            tier = SidebarTier.from(context),
            open = { category ->
                fragment.findNavController().navigate(R.id.action_global_sideravenSettingsFragment, Bundle().apply { putString(ARG_CATEGORY, category.name) })
            },
            onReplay = { SideravenTour.show(fragment.parentFragmentManager) },
            onWhatsNew = { SideravenWhatsNew.show(fragment.parentFragmentManager) },
        )
    }

    internal fun installMenu(
        context: Context,
        screen: PreferenceGroup,
        tier: SidebarTier,
        onReplay: () -> Unit = {},
        onWhatsNew: () -> Unit = {},
        open: (SettingsCategory) -> Unit,
    ) {
        val whatsNew =
            screen.findPreference(WHATS_NEW_KEY)
                ?: Preference(context).apply {
                    key = WHATS_NEW_KEY
                    title = context.getString(R.string.sideraven_updates)
                    icon = context.settingsIcon(R.drawable.sideraven_ic_settings_updates_24)
                    order = -2
                    screen.addPreference(this)
                }
        // A release the session's check found is named here too, so Settings hints at it.
        whatsNew.summary =
            when (val check = SideravenUpdateRepository.cached()) {
                is UpdateCheck.Available ->
                    context.getString(R.string.sideraven_updates_available_summary, check.update.version)
                else -> context.getString(R.string.sideraven_updates_summary)
            }
        whatsNew.setOnPreferenceClickListener {
            onWhatsNew()
            true
        }
        val replay =
            screen.findPreference(REPLAY_KEY)
                ?: Preference(context).apply {
                    key = REPLAY_KEY
                    title = context.getString(R.string.sideraven_tour_replay)
                    summary = context.getString(R.string.sideraven_tour_replay_summary)
                    icon = context.settingsIcon(R.drawable.sideraven_ic_settings_tour_24)
                    order = -1
                    screen.addPreference(this)
                }
        replay.setOnPreferenceClickListener {
            onReplay()
            true
        }
        val showsSidebar = SidebarGate.showsSidebar(tier)
        // Without a Sidebar on this window, say why its options are missing.
        narrowNote(context, screen, showsSidebar)
        SettingsCategory.entries.forEachIndexed { index, category ->
            val row =
                screen.findPreference(CATEGORY_PREFIX + category.name)
                    ?: Preference(context).apply {
                        key = CATEGORY_PREFIX + category.name
                        title = context.getString(category.title)
                        summary = context.getString(category.summary)
                        icon = context.settingsIcon(category.icon)
                        order = index + 1
                        screen.addPreference(this)
                    }
            row.isVisible = showsSidebar || !category.needsSidebar
            row.setOnPreferenceClickListener {
                open(category)
                true
            }
        }
    }

    /** One category's screen. */
    fun installCategory(
        fragment: PreferenceFragmentCompat,
        category: SettingsCategory,
    ) {
        if (category == SettingsCategory.ZenSync) ZenSyncPreferences.install(fragment) else SidebarPreferences.install(fragment, category)
    }

    /** The note shown instead of the Sidebar options on windows without a Sidebar. */
    fun narrowNote(
        context: Context,
        screen: PreferenceGroup,
        showsSidebar: Boolean,
    ): Preference {
        val note =
            screen.findPreference(NARROW_NOTE_KEY)
                ?: Preference(context).apply {
                    key = NARROW_NOTE_KEY
                    summary = context.getString(R.string.sideraven_settings_narrow)
                    isSelectable = false
                    isIconSpaceReserved = false
                    order = 0
                    screen.addPreference(this)
                }
        note.isVisible = !showsSidebar
        return note
    }

    /** The Sideraven entry, first in [general]; [open] navigates to Sideraven Settings. */
    fun entry(
        context: Context,
        general: PreferenceGroup,
        open: () -> Unit,
    ): Preference {
        val entry =
            general.findPreference(ENTRY_KEY)
                ?: Preference(context).apply {
                    key = ENTRY_KEY
                    title = context.getString(R.string.sideraven_settings_title)
                    summary = context.getString(R.string.sideraven_settings_entry_summary)
                    icon =
                        context.settingsIcon(
                            R.drawable.sideraven_ic_settings_entry_24,
                            appcompatR.attr.colorPrimary,
                        )
                    // First in General: Sideraven's own settings, kept apart from Fenix's.
                    order = -1
                    general.addPreference(this)
                }
        entry.setOnPreferenceClickListener {
            open()
            true
        }
        return entry
    }

    /** The Sideraven entry near the top of Fenix's Settings (one `SIDERAVEN-HOOK`). */
    fun installEntry(fragment: PreferenceFragmentCompat) {
        val context = fragment.requireContext()
        val general = fragment.findPreference<Preference>(context.getString(R.string.pref_key_search_settings))?.parent ?: return
        entry(context, general) { fragment.findNavController().navigate(R.id.action_global_sideravenSettingsFragment) }
    }

    /** The key Fenix's search stores for [entry]: its category, then the row's own key (or none). */
    internal fun searchKey(entry: SettingsSearchEntry): String = "${entry.category.name}$KEY_SEPARATOR${entry.key.orEmpty()}"

    /** The category [key] carries, or null when it is not one of Sideraven's search keys. */
    internal fun categoryOf(key: String): SettingsCategory? =
        SettingsCategory.entries.firstOrNull { it.name == key.substringBefore(KEY_SEPARATOR) }

    /** The row key inside [key]; empty for a category-only result. */
    internal fun rowKeyOf(key: String): String = key.substringAfter(KEY_SEPARATOR, "")
}
