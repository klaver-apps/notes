package com.klaver.notes.desktop.settings

import com.klaver.notes.desktop.ardoise.ArdoiseAccent
import com.klaver.notes.desktop.ardoise.ArdoiseThemeMode
import com.klaver.notes.desktop.ardoise.DefaultArdoiseAccent
import com.klaver.notes.desktop.data.NoteSortBy
import com.klaver.notes.desktop.data.SortDirection as NoteSortDirection
import com.klaver.notes.desktop.main.NotesView
import com.klaver.notes.shared.model.NoteType
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/**
 * The settings of the app PC (sous-étape 14), under the keys and in the format of Notes Android
 * (`NotesPreferences`, the theme and the accent of Commons): a file of settings exported by one app
 * is imported by the other. The keys proper to the PC start with `desktop`.
 */
object AppSettings {
    /** Theme (Android: Commons `themeMode`, 0 automatic, 1 dark, 2 light). */
    val ThemeMode =
        numberChoiceSetting(
            "themeMode",
            ArdoiseThemeMode.System,
            mapOf(
                ArdoiseThemeMode.System to 0,
                ArdoiseThemeMode.Dark to 1,
                ArdoiseThemeMode.Light to 2,
            ),
        )

    /**
     * Accent (Android: Commons `accentChoice`, 0 the one of the wallpaper, then the presets). The
     * PC has no wallpaper accent: 0 is its default accent.
     */
    val Accent =
        SettingKey(
            "accentChoice",
            DefaultArdoiseAccent,
            { element ->
                val number = (element as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull
                when (number) {
                    ACCENT_WALLPAPER -> DefaultArdoiseAccent
                    else -> ACCENTS.entries.firstOrNull { it.value == number }?.key
                }
            },
            { JsonPrimitive(ACCENTS.getValue(it)) },
        )

    /**
     * Language of the app, a BCP 47 tag of [com.klaver.notes.desktop.ardoise.NotesLanguages];
     * empty: the one of the session. Proper to the PC (Android follows the language chosen for the
     * app in the system).
     */
    val Language = stringSetting("desktopLanguage", "")

    /** List or grid (Android: `view`, `list` / `grid`; list by default there, grid on the PC). */
    val View =
        choiceSetting(
            "view",
            NotesView.GRID,
            mapOf(NotesView.LIST to "list", NotesView.GRID to "grid"),
        )

    /** Criterion of the sort (Android: `notesSorting`). */
    val SortBy =
        choiceSetting(
            "notesSorting",
            NoteSortBy.CREATION_DATE,
            mapOf(
                NoteSortBy.TITLE to "autoSortByTitle",
                NoteSortBy.CREATION_DATE to "autoSortByCreationDate",
                NoteSortBy.MODIFIED_DATE to "autoSortByModifiedDate",
                NoteSortBy.COLOR to "autoSortByColor",
            ),
        )

    /** Direction of the sort (Android: `notesSortingDirection`). */
    val SortDirection =
        choiceSetting(
            "notesSortingDirection",
            NoteSortDirection.DESC,
            NoteSortDirection.entries.associateWith { it.name },
        )

    /** Tab of the overview, Notes or Lists (Android: `overviewTab`). */
    val OverviewTab = tabSetting("overviewTab")

    /** Tab of the hidden notes, their own (Android: `hiddenOverviewTab`). */
    val HiddenOverviewTab = tabSetting("hiddenOverviewTab")

    /**
     * Labels hidden in the navigation (Android: `labelsHiddenInNavigation`): no chip, and their
     * notes are not in the overview.
     */
    val LabelsHiddenInNavigation = stringSetSetting("labelsHiddenInNavigation")

    /**
     * The labels of the menu on the left folded to their header (proper to the PC, nouveau design,
     * sous-étape 07). Not exported: a state of the window, not a choice that Android has.
     */
    val LabelsFolded = booleanSetting("desktopLabelsFolded", false)

    /**
     * The notes open in the tabs of the editor, in the order of the tab bar (proper to the PC): the
     * window opened again (from the system tray, or the app launched again) opens them again. Never
     * a hidden note (the file is not encrypted). Not exported, as [LabelsFolded].
     */
    val OpenTabs = stringListSetting("desktopOpenTabs")

    /** The note of the tab shown among [OpenTabs]; empty if none. */
    val ActiveTab = stringSetting("desktopActiveTab", "")

    /**
     * The settings that "Export settings…", "Import settings…" and "Reset settings…" handle,
     * besides those of the sections ([SettingsSection.keys]).
     */
    val all: List<SettingKey<*>> =
        listOf(
            ThemeMode,
            Accent,
            Language,
            View,
            SortBy,
            SortDirection,
            OverviewTab,
            HiddenOverviewTab,
            LabelsHiddenInNavigation,
        )

    private const val ACCENT_WALLPAPER = 0

    private val ACCENTS =
        mapOf(
            ArdoiseAccent.Mint to 1,
            ArdoiseAccent.Ocean to 2,
            ArdoiseAccent.Lavender to 3,
            ArdoiseAccent.Coral to 4,
            ArdoiseAccent.Amber to 5,
        )

    private fun tabSetting(name: String) =
        choiceSetting(name, NoteType.NOTE, NoteType.entries.associateWith { it.name })
}
