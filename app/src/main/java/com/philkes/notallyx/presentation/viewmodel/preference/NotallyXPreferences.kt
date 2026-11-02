package com.philkes.notallyx.presentation.viewmodel.preference

import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.preference.PreferenceManager
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.philkes.notallyx.R
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.presentation.viewmodel.preference.Constants.PASSWORD_EMPTY
import com.philkes.notallyx.utils.backup.importPreferences
import com.philkes.notallyx.utils.getExternalBackupsDirectory
import com.philkes.notallyx.utils.toCamelCase
import org.json.JSONArray
import org.json.JSONObject

class NotallyXPreferences private constructor(private val context: ContextWrapper) {

    private val preferences = PreferenceManager.getDefaultSharedPreferences(context)

    private val encryptedPreferences by lazy {
        EncryptedSharedPreferences.create(
            context,
            "secret_shared_prefs",
            MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    /**
     * Dark is the default theme for new installations only: existing installations that never
     * changed the theme keep following the system (see [migratePreferences]).
     */
    val theme = createEnumPreference(preferences, "theme", Theme.DARK, R.string.theme)
    val amoledBlack = BooleanPreference("amoledBlack", preferences, false, R.string.amoled_black)
    val useDynamicColors =
        BooleanPreference(
            "useDynamicColors",
            preferences,
            false,
            R.string.theme_use_dynamic_colors,
        )
    val textSizeNoteEditor =
        FloatPreference(
            "textSizeNoteEditor",
            preferences,
            16f,
            12f,
            32f,
            R.string.text_size_note_editor,
        )
    val textSizeOverview =
        FloatPreference("textSizeOverview", preferences, 16f, 12f, 32f, R.string.text_size_overview)
    val dateFormatOverview =
        createEnumPreference(
            preferences,
            "dateFormatOverview",
            DateFormat.DD_MM_YY_GER,
            R.string.date_format_overview,
        )
    val timeFormatOverview =
        createEnumPreference(
            preferences,
            "timeFormatOverview",
            TimeFormat.NONE,
            R.string.time_format_overview,
        )

    val notesView = createEnumPreference(preferences, "view", NotesView.LIST, R.string.view)
    val notesSorting = NotesSortPreference(preferences)
    val startView =
        StringPreference("startView", preferences, START_VIEW_DEFAULT, R.string.start_view)
    val overviewTab = StringPreference("overviewTab", preferences, Type.NOTE.name)
    val listItemSorting =
        createEnumPreference(
            preferences,
            "listItemSorting",
            ListItemSort.AUTO_SORT_BY_CHECKED,
            R.string.list_item_auto_sort,
        )

    val maxItems =
        IntPreference(
            "maxItemsToDisplayInList.v1",
            preferences,
            4,
            0,
            10,
            R.string.max_items_to_display,
        )
    val maxLines =
        IntPreference(
            "maxLinesToDisplayInNote.v1",
            preferences,
            8,
            0,
            10,
            R.string.max_lines_to_display,
        )
    val maxTitle =
        IntPreference(
            "maxLinesToDisplayInTitle",
            preferences,
            1,
            1,
            10,
            R.string.max_lines_to_display_title,
        )
    val labelsHidden = StringSetPreference("labelsHiddenInNavigation", preferences, setOf())
    val labelTagsHiddenInOverview =
        BooleanPreference(
            "labelsHiddenInOverview",
            preferences,
            false,
            R.string.labels_hidden_in_overview_title,
        )
    val showDateOnCards =
        BooleanPreference("showDateOnCards", preferences, false, R.string.show_date_on_cards)
    val imagesHiddenInOverview =
        BooleanPreference(
            "imagesHiddenInOverview",
            preferences,
            false,
            R.string.images_hidden_in_overview_title,
        )
    val maxLabels =
        IntPreference(
            "maxLabelsInNavigation",
            preferences,
            5,
            0,
            200,
            R.string.max_labels_to_display,
        )

    val backupsFolder =
        StringPreference(
            "autoBackup",
            preferences,
            try {
                context.getExternalBackupsDirectory().toUri().toString()
            } catch (_: Exception) {
                EMPTY_PATH
            },
            R.string.auto_backups_folder,
        )
    val backupOnSave =
        BooleanPreference("backupOnSave", preferences, false, R.string.auto_backup_on_save)
    val periodicBackups = PeriodicBackupsPreference(preferences)
    val periodicBackupLastExecution =
        LongPreference("periodicBackupLastExecution", preferences, -1L)
    val autoRemoveDeletedNotesAfterDays =
        IntPreference(
            "autoRemoveDeletedNotesAfterDays",
            preferences,
            0,
            0,
            3650,
            R.string.auto_remove_deleted_notes,
        )

    val backupPassword by lazy {
        StringPreference(
            "backupPassword",
            encryptedPreferences,
            PASSWORD_EMPTY,
            R.string.backup_password,
        )
    }

    val autoSaveAfterIdleTime =
        IntPreference(
            "autoSaveAfterIdleTime",
            preferences,
            5,
            -1,
            60 * 60 * 5,
            R.string.auto_save_after_idle_time,
        )

    val biometricLock =
        createEnumPreference(
            preferences,
            "biometricLock",
            BiometricLock.DISABLED,
            R.string.biometric_lock,
        )

    val biometricLockEncryptsDb = BooleanPreference("biometricLockEncryptsDb", preferences, false)

    val iv = ByteArrayPreference("encryption_iv", preferences, null)
    val databaseEncryptionKey =
        EncryptedPassphrasePreference("database_encryption_key", preferences, ByteArray(0))
    val fallbackDatabaseEncryptionKey by lazy {
        ByteArrayPreference("fallback_database_encryption_key", encryptedPreferences, ByteArray(0))
    }
    val secureFlag =
        BooleanPreference("secureFlag", preferences, false, R.string.disallow_screenshots)

    val dataInPublicFolder =
        BooleanPreference("dataOnExternalStorage", preferences, false, R.string.data_in_public)

    /**
     * Tracks app-internal data schema/migration steps. 0 = initial state, no migrations run yet See
     * [DataSchemaMigrations.kt]
     */
    val dataSchemaId = IntPreference("dataSchemaId", preferences, 0, 0, Integer.MAX_VALUE)

    val defaultNoteColor = StringPreference("defaultNoteColor", preferences, BaseNote.COLOR_DEFAULT)

    init {
        migratePreferences(isFreshInstall = preferences.all.isEmpty())
    }

    /**
     * Migrates stored preference values to the current preferences schema
     * ([LATEST_PREFERENCES_SCHEMA]). Runs silently on startup and after importing preferences, so
     * that values from older versions (or older exported JSON files) stay compatible.
     *
     * @param isFreshInstall whether there are no preferences stored yet (new installation).
     */
    internal fun migratePreferences(isFreshInstall: Boolean) {
        val schemaId = preferences.getInt(PREFERENCES_SCHEMA_KEY, 0)
        if (schemaId >= LATEST_PREFERENCES_SCHEMA) {
            return
        }
        preferences.edit(commit = true) {
            if (schemaId < 1) {
                // 1: "dark-first" redesign
                val storedTheme = preferences.getString(theme.key, null)
                when {
                    storedTheme == null && !isFreshInstall ->
                        // Existing installation that never changed the theme: keep following the
                        // system, the new DARK default only applies to new installations
                        putString(theme.key, Theme.FOLLOW_SYSTEM.name.toCamelCase())
                    storedTheme != null && storedTheme.isLegacySuperDarkTheme() -> {
                        putString(theme.key, Theme.DARK.name.toCamelCase())
                        putBoolean(amoledBlack.key, true)
                    }
                }
                // The search bar is now always displayed in the notes overview
                remove(LEGACY_ALWAYS_SHOW_SEARCH_BAR_KEY)
            }
            if (schemaId < 2) {
                // 2: HIG-inspired redesign. The editor bars have fixed actions and the read-only
                // mode no longer exists
                LEGACY_REMOVED_KEYS_SCHEMA_2.forEach { remove(it) }
            }
            putInt(PREFERENCES_SCHEMA_KEY, LATEST_PREFERENCES_SCHEMA)
        }
        theme.refresh()
        amoledBlack.refresh()
    }

    private fun String.isLegacySuperDarkTheme() =
        this == LEGACY_SUPER_DARK_THEME || this == LEGACY_SUPER_DARK_THEME_NAME

    fun setDataSchemaId(value: Int) {
        preferences.edit(true) { putInt(dataSchemaId.key, value) }
        dataSchemaId.refresh()
    }

    fun getWidgetData(id: Int) = preferences.getLong("widget:$id", 0)

    fun getWidgetNoteType(id: Int) =
        preferences.getString("widgetNoteType:$id", null)?.let { Type.valueOf(it) }

    fun deleteWidget(id: Int) {
        preferences.edit(true) {
            remove("widget:$id")
            remove("widgetNoteType:$id")
        }
    }

    fun updateWidget(id: Int, noteId: Long, noteType: Type) {
        preferences.edit(true) {
            putLong("widget:$id", noteId)
            putString("widgetNoteType:$id", noteType.name)
            commit()
        }
    }

    fun getUpdatableWidgets(noteIds: LongArray? = null): List<Pair<Int, Long>> {
        val updatableWidgets = ArrayList<Pair<Int, Long>>()
        val pairs = preferences.all
        pairs.keys.forEach { key ->
            val token = "widget:"
            if (key.startsWith(token)) {
                val end = key.substringAfter(token)
                val id = end.toIntOrNull()
                if (id != null) {
                    val value = pairs[key] as? Long
                    if (value != null) {
                        if (noteIds == null || noteIds.contains(value)) {
                            updatableWidgets.add(Pair(id, value))
                        }
                    }
                }
            }
        }
        return updatableWidgets
    }

    /** Exported notes always include their creation date (formatted like the device). */
    fun showDateCreated(): Boolean = true

    private val importExportIgnored
        get() =
            setOf(
                biometricLock.key,
                biometricLockEncryptsDb.key,
                iv.key,
                databaseEncryptionKey.key,
                dataInPublicFolder.key,
            )

    fun toJsonString(): String {
        val jsonObject = JSONObject()
        for ((key, value) in preferences.all) {
            if (key in importExportIgnored) {
                continue
            }
            when (value) {
                is Collection<*> -> jsonObject.put(key, JSONArray(value))
                is Enum<*> -> jsonObject.put(key, value.name.toCamelCase())
                else -> jsonObject.put(key, value)
            }
        }
        return jsonObject.toString(4)
    }

    fun import(context: Context, uri: Uri): Boolean {
        // Preferences exported by older versions do not contain the schema id, they are migrated
        // after being imported
        val editor = preferences.edit().remove(PREFERENCES_SCHEMA_KEY)
        val success = context.importPreferences(uri, editor, importExportIgnored)
        migratePreferences(isFreshInstall = false)
        reload()
        return success
    }

    fun reset() {
        preferences.edit().clear().commit()
        migratePreferences(isFreshInstall = true)
        try {
            encryptedPreferences.edit().clear().apply()
        } catch (_: Exception) {}
        backupsFolder.refresh()
        dataInPublicFolder.refresh()
        theme.refresh()
        reload()
        startView.refresh()
    }

    val isLockEnabled: Boolean
        get() = biometricLock.value == BiometricLock.ENABLED

    fun isDefaultOrEmptyBackupFolder(value: String) =
        value == EMPTY_PATH || value == backupsFolder.defaultValue

    private fun reload() {
        setOf(
                backupsFolder,
                textSizeNoteEditor,
                textSizeOverview,
                dateFormatOverview,
                timeFormatOverview,
                notesView,
                notesSorting,
                overviewTab,
                listItemSorting,
                maxItems,
                maxLines,
                maxTitle,
                secureFlag,
                labelsHidden,
                labelTagsHiddenInOverview,
                maxLabels,
                periodicBackups,
                backupPassword,
                backupOnSave,
                autoSaveAfterIdleTime,
                imagesHiddenInOverview,
                showDateOnCards,
                autoRemoveDeletedNotesAfterDays,
                defaultNoteColor,
                theme,
                amoledBlack,
                biometricLock,
                biometricLockEncryptsDb,
            )
            .forEach { it.refresh() }
    }

    companion object {
        private const val TAG = "NotallyXPreferences"
        const val EMPTY_PATH = "emptyPath"
        const val START_VIEW_DEFAULT = ""
        const val START_VIEW_UNLABELED = "com.philkes.notallyx.startview.UNLABELED"

        /** See [migratePreferences]. */
        internal const val PREFERENCES_SCHEMA_KEY = "preferencesSchemaId"
        internal const val LATEST_PREFERENCES_SCHEMA = 2
        internal const val LEGACY_ALWAYS_SHOW_SEARCH_BAR_KEY = "alwaysShowSearchBar"
        private const val LEGACY_SUPER_DARK_THEME = "superDark"
        private const val LEGACY_SUPER_DARK_THEME_NAME = "SUPER_DARK"

        /** Preferences removed by the schema 2 (see [migratePreferences]). */
        internal val LEGACY_REMOVED_KEYS_SCHEMA_2 =
            listOf(
                "editNoteActivityTopActions",
                "editNoteActivityBottomAction",
                "defaultListNoteViewMode",
                // Editor dates follow the format of the device
                "dateFormatNoteView",
                "timeFormatNoteView",
                // The settings are split into categories instead of collapsible sections
                "settingsCollapsedSections",
            )

        @Volatile private var instance: NotallyXPreferences? = null

        fun getInstance(context: ContextWrapper): NotallyXPreferences {
            return instance
                ?: synchronized(this) {
                    val instance = NotallyXPreferences(context)
                    Companion.instance = instance
                    return instance
                }
        }

        fun clearInstance() {
            synchronized(this) { instance = null }
        }
    }
}

val NotallyXPreferences.autoSortByCheckedEnabled
    get() = listItemSorting.value.isAutoSortChecked
