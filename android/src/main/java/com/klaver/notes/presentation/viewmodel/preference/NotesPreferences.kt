package com.klaver.notes.presentation.viewmodel.preference

import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.preference.PreferenceManager
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.klaver.commons.extensions.baseConfig
import com.klaver.commons.helpers.ACCENT_SYSTEM
import com.klaver.commons.helpers.THEME_MODE_AUTO
import com.klaver.commons.helpers.THEME_MODE_DARK
import com.klaver.commons.helpers.THEME_MODE_LIGHT
import com.klaver.commons.helpers.applyArdoiseThemeMode
import com.klaver.notes.R
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.viewmodel.preference.Constants.PASSWORD_EMPTY
import com.klaver.notes.utils.backup.importPreferences
import com.klaver.notes.utils.getExternalBackupsDirectory
import com.klaver.notes.utils.toCamelCase
import org.json.JSONArray
import org.json.JSONObject

class NotesPreferences private constructor(private val context: ContextWrapper) {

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
    val notesView = createEnumPreference(preferences, "view", NotesView.LIST, R.string.view)
    val notesSorting = NotesSortPreference(preferences)
    val startView =
        StringPreference("startView", preferences, START_VIEW_DEFAULT, R.string.start_view)
    /**
     * Tab of the overview: the name of its [Type] (`NOTE`, `LIST`, `DOCUMENT` since the documents),
     * read by [com.klaver.notes.presentation.viewmodel.main.fragment.NotesViewModel].
     */
    val overviewTab = StringPreference("overviewTab", preferences, Type.NOTE.name)
    /** Tab of the hidden notes (Notes / Lists / Documents), apart from the one of the overview. */
    val hiddenOverviewTab = StringPreference("hiddenOverviewTab", preferences, Type.NOTE.name)
    /**
     * The quality of the export of a document by default (D31, setting "Documents", design M8 A):
     * chosen again at each export (M6 B2), the default of the PDF beside the exports of notes
     * (D29).
     */
    val documentExportQuality =
        createEnumPreference(
            preferences,
            DOCUMENT_EXPORT_QUALITY_KEY,
            DocumentExportQuality.BALANCED,
            R.string.default_export_quality,
        )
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
    /** Date des cartes relative (« il y a 2 jours ») ou complète, au format du téléphone. */
    val cardDateRelative = BooleanPreference(CARD_DATE_RELATIVE_KEY, preferences, false)
    /**
     * Whether the hint about the state "in progress" of the items of a list (long press on a box)
     * was shown: once per device, the first time an item is checked.
     */
    val listInProgressHintShown = BooleanPreference("listInProgressHintShown", preferences, false)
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
        // Unreadable (imported with another type): migrated as preferences without schema id
        val schemaId =
            preferences.readOrDefault(PREFERENCES_SCHEMA_KEY, 0) {
                getInt(PREFERENCES_SCHEMA_KEY, 0)
            }
        if (schemaId >= LATEST_PREFERENCES_SCHEMA) {
            return
        }
        preferences.edit(commit = true) {
            if (schemaId < 1) {
                // 1: "dark-first" redesign. The search bar is always displayed in the overview
                remove(LEGACY_ALWAYS_SHOW_SEARCH_BAR_KEY)
            }
            if (schemaId < 2) {
                // 2: HIG-inspired redesign. The editor bars have fixed actions and the read-only
                // mode no longer exists
                LEGACY_REMOVED_KEYS_SCHEMA_2.forEach { remove(it) }
            }
            if (schemaId < 3) {
                // 3: Commons Klaver. Theme and accent are stored by Commons (baseConfig, Réglages ›
                // Apparence); pure black and dynamic colors no longer exist (the accent follows the
                // wallpaper by default); dates follow the format of the device
                context.baseConfig.themeMode =
                    legacyThemeMode(
                        preferences.readOrDefault(LEGACY_THEME_KEY, null) {
                            getString(LEGACY_THEME_KEY, null)
                        },
                        isFreshInstall,
                        schemaId,
                    )
                putBoolean(
                    CARD_DATE_RELATIVE_KEY,
                    preferences.readOrDefault(LEGACY_DATE_FORMAT_OVERVIEW_KEY, null) {
                        getString(LEGACY_DATE_FORMAT_OVERVIEW_KEY, null)
                    } == LEGACY_DATE_FORMAT_RELATIVE,
                )
                LEGACY_REMOVED_KEYS_SCHEMA_3.forEach { remove(it) }
            }
            if (schemaId < 4) {
                // 4: text size, cards, start view, sorting of list items, emptying of the bin and
                // auto-save are no longer settings: they keep their default value
                FIXED_KEYS_SCHEMA_4.forEach { remove(it) }
            }
            putInt(PREFERENCES_SCHEMA_KEY, LATEST_PREFERENCES_SCHEMA)
        }
        fixedPreferences.forEach { it.refresh() }
        context.applyArdoiseThemeMode()
    }

    /**
     * Theme mode of Commons for the theme stored by Notes before schema 3: dark, light or following
     * the system ("superDark", former pure black, is dark). Without stored theme, a new
     * installation follows the system, an existing one keeps the dark default of the redesign (or
     * the system theme, for installations older than the redesign).
     */
    private fun legacyThemeMode(storedTheme: String?, isFreshInstall: Boolean, schemaId: Int) =
        when (storedTheme) {
            null -> if (isFreshInstall || schemaId < 1) THEME_MODE_AUTO else THEME_MODE_DARK
            "light",
            "LIGHT" -> THEME_MODE_LIGHT
            "followSystem",
            "FOLLOW_SYSTEM" -> THEME_MODE_AUTO
            else -> THEME_MODE_DARK
        }

    fun setDataSchemaId(value: Int) {
        preferences.edit(true) { putInt(dataSchemaId.key, value) }
        dataSchemaId.refresh()
    }

    /**
     * The note of the widget [id], 0 if none. Read as any number: settings imported by older
     * versions stored a small id as an Int (JSON doesn't keep the type of a number).
     */
    fun getWidgetData(id: Int): Long =
        (preferences.all["$WIDGET_KEY_PREFIX$id"] as? Number)?.toLong() ?: 0

    fun getWidgetNoteType(id: Int): Type? =
        preferences
            .readOrDefault("$WIDGET_NOTE_TYPE_KEY_PREFIX$id", null) {
                getString("$WIDGET_NOTE_TYPE_KEY_PREFIX$id", null)
            }
            ?.let { name -> Type.entries.find { it.name == name } }

    fun deleteWidget(id: Int) {
        preferences.edit(true) {
            remove("$WIDGET_KEY_PREFIX$id")
            remove("$WIDGET_NOTE_TYPE_KEY_PREFIX$id")
        }
    }

    fun updateWidget(id: Int, noteId: Long, noteType: Type) {
        preferences.edit(true) {
            putLong("$WIDGET_KEY_PREFIX$id", noteId)
            putString("$WIDGET_NOTE_TYPE_KEY_PREFIX$id", noteType.name)
            commit()
        }
    }

    fun getUpdatableWidgets(noteIds: LongArray? = null): List<Pair<Int, Long>> {
        val updatableWidgets = ArrayList<Pair<Int, Long>>()
        val pairs = preferences.all
        pairs.keys.forEach { key ->
            val token = WIDGET_KEY_PREFIX
            if (key.startsWith(token)) {
                val end = key.substringAfter(token)
                val id = end.toIntOrNull()
                if (id != null) {
                    // A small id imported by older versions is an Int, see getWidgetData
                    val value = (pairs[key] as? Number)?.toLong()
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
        // Theme and accent are stored by Commons (Réglages › Apparence)
        jsonObject.put(THEME_MODE_KEY, context.baseConfig.themeMode)
        jsonObject.put(ACCENT_CHOICE_KEY, context.baseConfig.accentChoice)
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
        val success =
            context.importPreferences(uri, editor, importExportIgnored, ::storedType, ::bounded)
        migratePreferences(isFreshInstall = false)
        importAppearance()
        reload()
        return success
    }

    /**
     * Moves the theme and the accent of imported preferences (see [toJsonString]) to Commons and
     * applies them.
     */
    private fun importAppearance() {
        if (!preferences.contains(THEME_MODE_KEY) && !preferences.contains(ACCENT_CHOICE_KEY)) {
            return
        }
        val themeMode = context.baseConfig.themeMode
        val accentChoice = context.baseConfig.accentChoice
        applyAppearance(
            preferences.readOrDefault(THEME_MODE_KEY, themeMode) {
                getInt(THEME_MODE_KEY, themeMode)
            },
            preferences.readOrDefault(ACCENT_CHOICE_KEY, accentChoice) {
                getInt(ACCENT_CHOICE_KEY, accentChoice)
            },
        )
        preferences.edit(commit = true) {
            remove(THEME_MODE_KEY)
            remove(ACCENT_CHOICE_KEY)
        }
    }

    /** Stores the theme and the accent in Commons and applies the theme (backups, import). */
    fun applyAppearance(themeMode: Int, accentChoice: Int) {
        context.baseConfig.themeMode = themeMode
        context.baseConfig.accentChoice = accentChoice
        context.applyArdoiseThemeMode()
    }

    fun reset() {
        preferences.edit().clear().commit()
        migratePreferences(isFreshInstall = true)
        try {
            encryptedPreferences.edit().clear().apply()
        } catch (_: Exception) {}
        backupsFolder.refresh()
        dataInPublicFolder.refresh()
        applyAppearance(THEME_MODE_AUTO, ACCENT_SYSTEM)
        reload()
        startView.refresh()
    }

    /**
     * Every preference stored in [preferences]. Not [backupPassword] and
     * [fallbackDatabaseEncryptionKey], stored in [encryptedPreferences].
     */
    internal val allPreferences: List<BasePreference<*>>
        get() =
            listOf(
                textSizeNoteEditor,
                textSizeOverview,
                notesView,
                notesSorting,
                startView,
                overviewTab,
                hiddenOverviewTab,
                documentExportQuality,
                listItemSorting,
                maxItems,
                maxLines,
                maxTitle,
                labelsHidden,
                labelTagsHiddenInOverview,
                showDateOnCards,
                cardDateRelative,
                listInProgressHintShown,
                imagesHiddenInOverview,
                maxLabels,
                backupsFolder,
                backupOnSave,
                periodicBackups,
                periodicBackupLastExecution,
                autoRemoveDeletedNotesAfterDays,
                autoSaveAfterIdleTime,
                biometricLock,
                biometricLockEncryptsDb,
                iv,
                databaseEncryptionKey,
                secureFlag,
                dataInPublicFolder,
                dataSchemaId,
                defaultNoteColor,
            )

    private val storedTypes by lazy {
        allPreferences.fold(OTHER_STORED_TYPES) { types, preference ->
            types + preference.storedTypes
        }
    }

    /**
     * The type the setting [key] is stored with, `null` if it is not a setting of the app (an
     * imported value of such a key keeps its type in the JSON).
     */
    internal fun storedType(key: String): StoredType? =
        storedTypes[key]
            ?: when {
                key.startsWith(WIDGET_KEY_PREFIX) -> StoredType.LONG
                key.startsWith(WIDGET_NOTE_TYPE_KEY_PREFIX) -> StoredType.STRING
                else -> null
            }

    private val preferenceOfKey by lazy {
        allPreferences
            .flatMap { preference -> preference.storedTypes.keys.map { it to preference } }
            .toMap()
    }

    /** [value] of the setting [key], converted to its [storedType], within its bounds. */
    internal fun bounded(key: String, value: Any): Any =
        preferenceOfKey[key]?.bound(key, value) ?: value

    /** Preferences without setting since the schema 4: always their default value. */
    private val fixedPreferences
        get() =
            listOf(
                textSizeNoteEditor,
                textSizeOverview,
                maxItems,
                maxLines,
                maxTitle,
                labelTagsHiddenInOverview,
                imagesHiddenInOverview,
                showDateOnCards,
                cardDateRelative,
                startView,
                listItemSorting,
                autoRemoveDeletedNotesAfterDays,
                autoSaveAfterIdleTime,
            )

    val isLockEnabled: Boolean
        get() = biometricLock.value == BiometricLock.ENABLED

    fun isDefaultOrEmptyBackupFolder(value: String) =
        value == EMPTY_PATH || value == backupsFolder.defaultValue

    private fun reload() {
        setOf(
                backupsFolder,
                textSizeNoteEditor,
                textSizeOverview,
                notesView,
                notesSorting,
                overviewTab,
                hiddenOverviewTab,
                documentExportQuality,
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
                cardDateRelative,
                autoRemoveDeletedNotesAfterDays,
                defaultNoteColor,
                biometricLock,
                biometricLockEncryptsDb,
            )
            .forEach { it.refresh() }
    }

    companion object {
        private const val TAG = "NotesPreferences"
        const val EMPTY_PATH = "emptyPath"

        /** [documentExportQuality]: the same key in `settings.json` of the PC (sous-étape 18). */
        const val DOCUMENT_EXPORT_QUALITY_KEY = "documentExportQuality"
        const val START_VIEW_DEFAULT = ""
        const val START_VIEW_UNLABELED = "com.philkes.notallyx.startview.UNLABELED"

        /** See [migratePreferences]. */
        internal const val PREFERENCES_SCHEMA_KEY = "preferencesSchemaId"
        internal const val LATEST_PREFERENCES_SCHEMA = 4
        internal const val LEGACY_ALWAYS_SHOW_SEARCH_BAR_KEY = "alwaysShowSearchBar"
        internal const val LEGACY_THEME_KEY = "theme"
        internal const val LEGACY_DATE_FORMAT_OVERVIEW_KEY = "dateFormatOverview"
        private const val LEGACY_DATE_FORMAT_RELATIVE = "relative"
        internal const val CARD_DATE_RELATIVE_KEY = "cardDateRelative"

        /** Keys of the theme and accent of Commons in exported preferences and backups. */
        const val THEME_MODE_KEY = "themeMode"
        const val ACCENT_CHOICE_KEY = "accentChoice"

        private const val WIDGET_KEY_PREFIX = "widget:"
        private const val WIDGET_NOTE_TYPE_KEY_PREFIX = "widgetNoteType:"

        /** Keys read by the app outside of a preference, with the type they are stored with. */
        private val OTHER_STORED_TYPES =
            mapOf(
                PREFERENCES_SCHEMA_KEY to StoredType.INT,
                THEME_MODE_KEY to StoredType.INT,
                ACCENT_CHOICE_KEY to StoredType.INT,
                LEGACY_THEME_KEY to StoredType.STRING,
                LEGACY_DATE_FORMAT_OVERVIEW_KEY to StoredType.STRING,
            )

        /** Keys of the preferences reset by the schema 4 (see [migratePreferences]). */
        internal val FIXED_KEYS_SCHEMA_4 =
            listOf(
                "textSizeNoteEditor",
                "textSizeOverview",
                "maxItemsToDisplayInList.v1",
                "maxLinesToDisplayInNote.v1",
                "maxLinesToDisplayInTitle",
                "labelsHiddenInOverview",
                "imagesHiddenInOverview",
                "showDateOnCards",
                CARD_DATE_RELATIVE_KEY,
                "startView",
                "listItemSorting",
                "autoRemoveDeletedNotesAfterDays",
                "autoSaveAfterIdleTime",
            )

        /** Preferences removed by the schema 3 (see [migratePreferences]). */
        internal val LEGACY_REMOVED_KEYS_SCHEMA_3 =
            listOf(
                LEGACY_THEME_KEY,
                "amoledBlack",
                "useDynamicColors",
                LEGACY_DATE_FORMAT_OVERVIEW_KEY,
                "timeFormatOverview",
            )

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

        @Volatile private var instance: NotesPreferences? = null

        fun getInstance(context: ContextWrapper): NotesPreferences {
            return instance
                ?: synchronized(this) {
                    val instance = NotesPreferences(context)
                    Companion.instance = instance
                    return instance
                }
        }

        fun clearInstance() {
            synchronized(this) { instance = null }
        }
    }
}

val NotesPreferences.autoSortByCheckedEnabled
    get() = listItemSorting.value.isAutoSortChecked
