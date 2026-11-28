/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.settings.settingssearch

/**
 * Class representing a settings item in the Settings Search.
 *
 * @property title Title [String] of the settings item.
 * @property summary Summary [String] of the settings item.
 * @property preferenceKey Preference key [String] of the settings item.
 * @property categoryHeader Category header [String] of the settings item.
 * @property preferenceFileInformation Preference file information [PreferenceFileInformation] of the settings item.
 * @property keywords Extra words the item is found by besides its title.
 */
data class SettingsSearchItem(
    val title: String,
    val summary: String,
    val preferenceKey: String,
    val categoryHeader: String,
    val preferenceFileInformation: PreferenceFileInformation,
    val keywords: List<String> = emptyList(),
) {

    /**
     * Copy this [SettingsSearchItem] with the given parameters replaced.
     *
     * @param title New title [String].
     * @param summary New summary [String].
     * @param preferenceKey New preference key [String].
     * @param categoryHeader New category header [String].
     * @param preferenceFileInformation New preference file information [PreferenceFileInformation].
     * @param keywords New keywords [List].
     * @return New [SettingsSearchItem] with the given parameters replaced.
     */
    fun copyWith(
        title: String? = null,
        summary: String? = null,
        preferenceKey: String? = null,
        categoryHeader: String? = null,
        preferenceFileInformation: PreferenceFileInformation? = null,
        keywords: List<String>? = null,
    ): SettingsSearchItem {
        return SettingsSearchItem(
            title = title ?: this.title,
            summary = summary ?: this.summary,
            preferenceKey = preferenceKey ?: this.preferenceKey,
            categoryHeader = categoryHeader ?: this.categoryHeader,
            preferenceFileInformation = preferenceFileInformation ?: this.preferenceFileInformation,
            keywords = keywords ?: this.keywords,
        )
    }
}
