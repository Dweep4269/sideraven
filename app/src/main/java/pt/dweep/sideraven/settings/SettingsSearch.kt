/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.settings

import android.content.Context
import androidx.preference.DialogPreference
import androidx.preference.ListPreference
import androidx.preference.MultiSelectListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceGroup
import androidx.preference.PreferenceManager
import androidx.preference.SeekBarPreference
import androidx.preference.TwoStatePreference
import org.mozilla.fenix.settings.ComposePreference
import pt.dweep.sideraven.PreferencesSidebarModeStore
import pt.dweep.sideraven.SidebarGate
import pt.dweep.sideraven.SidebarModeStore
import pt.dweep.sideraven.SidebarTier
import pt.dweep.sideraven.sync.ZenSyncPreferences

/**
 * One row Sideraven Settings contributes to Fenix's settings search (ticket 35). A null [key] is
 * the category itself, which opens without a row to highlight.
 */
internal data class SettingsSearchEntry(
    val key: String?,
    val title: String,
    val summary: String?,
    val category: SettingsCategory,
    val keywords: List<String> = emptyList(),
)

/**
 * The index Sideraven contributes to Fenix's settings search (ticket 35).
 *
 * The category screens are installed offscreen with the same code that shows them, so a row added
 * later is indexed without a second list to maintain. Zen Sync's screen is live-wired to desktop
 * sync and cannot be built offscreen, so it supplies its static rows instead.
 */
internal object SettingsSearch {
    /** The index for this window's tier. */
    fun entries(context: Context): List<SettingsSearchEntry> =
        entries(context, SidebarTier.from(context), PreferencesSidebarModeStore.get(context))

    internal fun entries(
        context: Context,
        tier: SidebarTier,
        store: SidebarModeStore,
    ): List<SettingsSearchEntry> {
        val showsSidebar = SidebarGate.showsSidebar(tier)
        return buildList {
            SettingsCategory.entries
                .filter { showsSidebar || !it.needsSidebar }
                .forEach { category ->
                    add(
                        SettingsSearchEntry(
                            key = null,
                            title = context.getString(category.title),
                            summary = context.getString(category.summary),
                            category = category,
                            keywords = CATEGORY_KEYWORDS[category].orEmpty(),
                        ),
                    )
                    addAll(rows(context, category, tier, store))
                }
        }
    }

    private fun rows(
        context: Context,
        category: SettingsCategory,
        tier: SidebarTier,
        store: SidebarModeStore,
    ): List<SettingsSearchEntry> {
        if (category == SettingsCategory.ZenSync) {
            return ZenSyncPreferences.searchRows(context).map { (key, title) ->
                SettingsSearchEntry(
                    key = key,
                    title = context.getString(title),
                    summary = null,
                    category = category,
                    keywords = keywordsFor(key),
                )
            }
        }
        val screen = PreferenceManager(context).createPreferenceScreen(context)
        when (category) {
            SettingsCategory.Backup -> BackupPreferences.install(context, screen, onExport = {}, onImport = {})
            else -> SidebarPreferences.install(context, screen, category, tier, store)
        }
        return buildList { collect(screen, category, this) }
    }

    private fun collect(
        group: PreferenceGroup,
        category: SettingsCategory,
        out: MutableList<SettingsSearchEntry>,
    ) {
        for (index in 0 until group.preferenceCount) {
            val preference = group.getPreference(index)
            if (!preference.isVisible) continue
            if (preference is PreferenceCategory) {
                collect(preference, category, out)
                continue
            }
            if (!preference.isActionable()) continue
            val key = preference.key ?: continue
            val title = preference.title?.toString()?.takeIf { it.isNotBlank() } ?: continue
            out +=
                SettingsSearchEntry(
                    key = key,
                    title = title,
                    summary = null,
                    category = category,
                    keywords = keywordsFor(key),
                )
        }
    }

    /**
     * A row with something to change or do. Notes are plain [Preference]s with
     * `isSelectable = false`; the custom Compose and swatch rows set that too but are interactive.
     */
    private fun Preference.isActionable(): Boolean =
        this is ComposePreference ||
            this is AccentSwatchesPreference ||
            this is TwoStatePreference ||
            this is DialogPreference ||
            this is SeekBarPreference ||
            this is ListPreference ||
            this is MultiSelectListPreference ||
            onPreferenceClickListener != null ||
            isSelectable

    private fun keywordsFor(key: String): List<String> =
        KEYWORDS[key]
            ?: when {
                key.startsWith(SidebarPreferences.PLACE_KEY_PREFIX) -> listOf("button", "place", "menu", "sidebar")
                key.startsWith(ZenSyncPreferences.SPACE_KEY_PREFIX) -> listOf("space", "sync")
                else -> emptyList()
            }
}

/** The words a row is found by besides its title. */
private val KEYWORDS: Map<String, List<String>> =
    mapOf(
        SidebarPreferences.MODE_KEY to listOf("sidebar", "mode", "persistent", "collapsed", "auto hide", "tablet", "phone"),
        SidebarPreferences.SKIP_COLLAPSED_KEY to listOf("sidebar", "mode", "cycle", "switch", "collapsed", "icons", "expand", "compact", "toggle", "button"),
        SidebarPreferences.SIDE_KEY to listOf("side", "left", "right", "edge", "dock"),
        SidebarPreferences.WIDTH_KEY to listOf("width", "wide", "narrow", "size"),
        SidebarPreferences.PHONE_SIDEBAR_KEY to listOf("phone", "mobile", "sidebar", "tab tray"),
        SidebarPreferences.SWIPE_ZONE_KEY to listOf("swipe", "edge", "gesture", "open"),
        SidebarPreferences.FLAP_KEY to listOf("flap", "handle", "grabber", "peek"),
        SidebarPreferences.SPACES_SHOWN_KEY to listOf("spaces", "header", "icons", "row"),
        SidebarPreferences.HIDE_BUTTONS_KEY to listOf("hide", "scroll", "buttons"),
        SidebarPreferences.TAB_SCRUBBING_KEY to listOf("scrub", "scrubber", "drag", "edge", "tabs", "fast", "niagara"),
        SidebarPreferences.NEW_TAB_KEY to listOf("new tab", "home", "blank", "search"),
        SidebarPreferences.LAYOUT_KEY to listOf("layout", "address bar", "url", "toolbar", "sidebar"),
        SidebarPreferences.TAB_LIST_DIRECTION_KEY to listOf("tab list", "direction", "top", "bottom", "order"),
        SidebarPreferences.NEW_TAB_POSITION_KEY to listOf("new tab", "position", "top", "bottom"),
        SidebarPreferences.INACTIVE_KEY to listOf("inactive", "sleep", "sleeping", "unload", "memory"),
        SidebarPreferences.SWIPE_TO_CLOSE_KEY to listOf("swipe", "close", "gesture"),
        SidebarPreferences.CLOSE_BUTTONS_KEY to listOf("close", "buttons", "x"),
        SidebarPreferences.SLEEP_TIMER_KEY to listOf("sleep", "timer", "minutes", "hours", "auto sleep", "memory"),
        SidebarPreferences.ESSENTIALS_PER_ROW_KEY to listOf("essentials", "row", "grid", "icons"),
        SidebarPreferences.ESSENTIAL_TAP_KEY to listOf("essentials", "tap", "open"),
        SidebarPreferences.PINNED_TAP_KEY to listOf("pinned", "pins", "tap", "open"),
        SidebarPreferences.ADDRESS_SWIPE_NEW_TAB_KEY to listOf("address", "url", "swipe", "new tab"),
        SidebarPreferences.ADDRESS_SWIPE_TABS_KEY to listOf("address", "url", "swipe", "tabs"),
        SidebarPreferences.POPUP_KEYBOARD_KEY to listOf("search popup", "pop-up", "keyboard", "close"),
        SidebarPreferences.POPUP_OUTSIDE_KEY to listOf("search popup", "pop-up", "outside", "close"),
        SidebarPreferences.TOOLBAR_TAB_BUTTONS_KEY to listOf("toolbar", "tabs", "buttons"),
        SidebarPreferences.ACCENT_KEY to listOf("accent", "colour", "color", "swatches", "theme"),
        SidebarPreferences.SPACE_THEMES_KEY to listOf("space", "theme", "colour", "color"),
        SidebarPreferences.FRAME_KEY to listOf("frame", "rounded", "corners", "border"),
        SidebarPreferences.CORNER_RADIUS_KEY to listOf("corner", "radius", "rounded", "frame"),
        SidebarPreferences.ANIMATIONS_KEY to listOf("animation", "motion", "reduce"),
        SidebarPreferences.HAPTICS_KEY to listOf("haptic", "vibration", "buzz", "feedback"),
        SidebarPreferences.TIPS_KEY to listOf("tips", "coach", "guide", "replay", "reset", "onboarding"),
        SidebarPreferences.FULL_SCREEN_KEY to listOf("full screen", "fullscreen", "immersive"),
        SidebarPreferences.FRAME_IN_FULL_SCREEN_KEY to listOf("frame", "full screen", "immersive", "rounded"),
        SidebarPreferences.TAB_ROWS_KEY to listOf("tab rows", "height", "comfortable", "compact", "density"),
        BackupPreferences.EXPORT_KEY to listOf("backup", "export", "save", "file"),
        BackupPreferences.IMPORT_KEY to listOf("backup", "import", "restore", "file"),
        BackupPreferences.AUTO_ENABLED_KEY to listOf("backup", "automatic", "auto", "folder", "daily"),
        BackupPreferences.AUTO_FOLDER_KEY to listOf("backup", "folder", "directory", "storage", "automatic"),
        BackupPreferences.AUTO_KEEP_KEY to listOf("backup", "keep", "count", "history", "automatic"),
        ZenSyncPreferences.SWITCH_KEY to listOf("zen sync", "sync", "desktop", "zen"),
        ZenSyncPreferences.STATUS_KEY to listOf("zen sync", "desktop", "status", "connection"),
        ZenSyncPreferences.SYNC_NOW_KEY to listOf("sync now", "sync", "zen"),
        ZenSyncPreferences.SPACES_KEY to listOf("spaces", "sync"),
        ZenSyncPreferences.ESSENTIALS_KEY to listOf("essentials", "sync"),
        ZenSyncPreferences.COLOURS_KEY to listOf("colours", "colors", "sync"),
        ZenSyncPreferences.AUTOMATIC_KEY to listOf("automatic", "sync", "background"),
    )

/** The words a category is found by besides its title. */
private val CATEGORY_KEYWORDS: Map<SettingsCategory, List<String>> =
    mapOf(
        SettingsCategory.Sidebar to listOf("sidebar", "mode", "side", "width", "buttons"),
        SettingsCategory.Tabs to listOf("tabs", "tab list", "closing", "essentials", "pinned", "sleep"),
        SettingsCategory.AddressBar to listOf("address", "url", "search", "popup", "toolbar"),
        SettingsCategory.LookAndFeel to listOf("look", "theme", "accent", "colour", "color", "animation", "haptics"),
        SettingsCategory.ZenSync to listOf("zen", "sync", "desktop", "account"),
        SettingsCategory.Backup to listOf("backup", "export", "import", "restore"),
    )
