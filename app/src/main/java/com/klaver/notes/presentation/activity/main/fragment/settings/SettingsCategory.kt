package com.klaver.notes.presentation.activity.main.fragment.settings

import com.klaver.commons.R as CommonsR
import com.klaver.notes.R

/** Categories of the settings, each one opens its own page (see [SettingsFragment]). */
enum class SettingsCategory(val titleResId: Int, val summaryResId: Int, val iconResId: Int) {
    /**
     * Theme and accent: opens Réglages › Apparence of Commons (AppearanceActivity), as in Messages.
     */
    APPEARANCE(
        CommonsR.string.appearance,
        R.string.settings_appearance_summary,
        R.drawable.change_color,
    ),
    /** Text size and cards. */
    DISPLAY(R.string.settings_display, R.string.settings_display_summary, R.drawable.text_format),
    NOTES(R.string.notes_and_lists, R.string.settings_notes_summary, R.drawable.edit_note),
    BACKUPS(CommonsR.string.backups, R.string.settings_backups_summary, R.drawable.backup),
    PRIVACY(R.string.privacy, R.string.settings_privacy_summary, R.drawable.lock),
    /** Opens the About screen of Commons (version, licenses, FAQ). */
    ABOUT(
        CommonsR.string.about,
        R.string.settings_about_summary,
        R.drawable.baseline_info_outline_24,
    ),
    /** Logs and crashes of Notes, displayed apart at the bottom of the root page. */
    HELP(R.string.help_and_diagnostics, R.string.view_logs, CommonsR.drawable.ardoise_ic_help),
    /** Rarely used options, displayed apart at the bottom of the root page. */
    ADVANCED(R.string.advanced, R.string.settings_advanced_summary, R.drawable.tune);

    companion object {
        /** Categories displayed with an icon and a summary on the root page. */
        val MAIN = listOf(APPEARANCE, DISPLAY, NOTES, BACKUPS, PRIVACY, ABOUT)
    }
}
