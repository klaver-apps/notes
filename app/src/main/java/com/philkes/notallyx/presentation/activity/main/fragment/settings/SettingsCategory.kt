package com.philkes.notallyx.presentation.activity.main.fragment.settings

import com.philkes.notallyx.R

/** Categories of the settings, each one opens its own page (see [SettingsFragment]). */
enum class SettingsCategory(val titleResId: Int, val summaryResId: Int, val iconResId: Int) {
    APPEARANCE(R.string.appearance, R.string.settings_appearance_summary, R.drawable.change_color),
    NOTES(R.string.notes_and_lists, R.string.settings_notes_summary, R.drawable.edit_note),
    BACKUPS(R.string.backups, R.string.settings_backups_summary, R.drawable.backup),
    PRIVACY(R.string.privacy, R.string.settings_privacy_summary, R.drawable.lock),
    ABOUT(R.string.about, R.string.settings_about_summary, R.drawable.baseline_info_outline_24),
    /** Rarely used options, displayed apart at the bottom of the root page. */
    ADVANCED(R.string.advanced, R.string.settings_advanced_summary, R.drawable.tune);

    companion object {
        /** Categories displayed with an icon and a summary on the root page. */
        val MAIN = listOf(APPEARANCE, NOTES, BACKUPS, PRIVACY, ABOUT)
    }
}
