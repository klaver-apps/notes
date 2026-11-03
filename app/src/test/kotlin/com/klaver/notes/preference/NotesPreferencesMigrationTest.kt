package com.klaver.notes.preference

import android.app.Application
import android.content.SharedPreferences
import android.net.Uri
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.klaver.commons.extensions.baseConfig
import com.klaver.commons.helpers.ACCENT_SYSTEM
import com.klaver.commons.helpers.THEME_MODE_AUTO
import com.klaver.commons.helpers.THEME_MODE_DARK
import com.klaver.commons.helpers.THEME_MODE_LIGHT
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences.Companion.LATEST_PREFERENCES_SCHEMA
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences.Companion.LEGACY_ALWAYS_SHOW_SEARCH_BAR_KEY
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences.Companion.PREFERENCES_SCHEMA_KEY
import com.klaver.notes.test.FakeAndroidKeyStore
import java.io.File
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36])
class NotesPreferencesMigrationTest {

    private lateinit var application: Application
    private lateinit var sharedPreferences: SharedPreferences

    @Before
    fun setUp() {
        FakeAndroidKeyStore.setup
        application = ApplicationProvider.getApplicationContext()
        sharedPreferences = PreferenceManager.getDefaultSharedPreferences(application)
        sharedPreferences.edit(commit = true) { clear() }
        application.getSharedPreferences("Prefs", 0).edit(commit = true) { clear() }
        NotesPreferences.clearInstance()
    }

    @After
    fun tearDown() {
        NotesPreferences.clearInstance()
    }

    private fun createPreferences() = NotesPreferences.getInstance(application)

    @Test
    fun `new installation follows the system theme`() {
        createPreferences()

        assertThat(application.baseConfig.themeMode).isEqualTo(THEME_MODE_AUTO)
        assertThat(application.baseConfig.accentChoice).isEqualTo(ACCENT_SYSTEM)
        assertThat(sharedPreferences.getInt(PREFERENCES_SCHEMA_KEY, 0))
            .isEqualTo(LATEST_PREFERENCES_SCHEMA)
    }

    @Test
    fun `existing installation without stored theme keeps the dark default of the redesign`() {
        sharedPreferences.edit(commit = true) {
            putString("view", "grid")
            putInt(PREFERENCES_SCHEMA_KEY, 2)
        }

        createPreferences()

        assertThat(application.baseConfig.themeMode).isEqualTo(THEME_MODE_DARK)
    }

    @Test
    fun `installation older than the redesign without stored theme follows the system`() {
        sharedPreferences.edit(commit = true) { putString("view", "grid") }

        createPreferences()

        assertThat(application.baseConfig.themeMode).isEqualTo(THEME_MODE_AUTO)
    }

    @Test
    fun `stored themes are moved to Commons`() {
        mapOf(
                "dark" to THEME_MODE_DARK,
                "light" to THEME_MODE_LIGHT,
                "followSystem" to THEME_MODE_AUTO,
                "superDark" to THEME_MODE_DARK,
                "SUPER_DARK" to THEME_MODE_DARK,
            )
            .forEach { (stored, expected) ->
                sharedPreferences.edit(commit = true) {
                    clear()
                    putString("theme", stored)
                    putBoolean("amoledBlack", true)
                    putBoolean("useDynamicColors", true)
                    putInt(PREFERENCES_SCHEMA_KEY, 2)
                }
                NotesPreferences.clearInstance()

                createPreferences()

                assertThat(application.baseConfig.themeMode).isEqualTo(expected)
                assertThat(sharedPreferences.contains("theme")).isFalse()
                assertThat(sharedPreferences.contains("amoledBlack")).isFalse()
                assertThat(sharedPreferences.contains("useDynamicColors")).isFalse()
            }
    }

    @Test
    fun `card date formats are replaced by the format of the device`() {
        sharedPreferences.edit(commit = true) {
            putString("theme", "dark")
            putBoolean("showDateOnCards", true)
            putString("dateFormatOverview", "relative")
            putString("timeFormatOverview", "twentyFourH")
            putInt(PREFERENCES_SCHEMA_KEY, 2)
        }

        val preferences = createPreferences()

        assertThat(preferences.cardDateRelative.value).isTrue()
        assertThat(preferences.showDateOnCards.value).isTrue()
        assertThat(sharedPreferences.contains("dateFormatOverview")).isFalse()
        assertThat(sharedPreferences.contains("timeFormatOverview")).isFalse()
    }

    @Test
    fun `always show search bar preference is silently removed`() {
        sharedPreferences.edit(commit = true) {
            putString("theme", "light")
            putBoolean(LEGACY_ALWAYS_SHOW_SEARCH_BAR_KEY, true)
        }

        createPreferences()

        assertThat(sharedPreferences.contains(LEGACY_ALWAYS_SHOW_SEARCH_BAR_KEY)).isFalse()
        assertThat(application.baseConfig.themeMode).isEqualTo(THEME_MODE_LIGHT)
    }

    @Test
    fun `migrations only run once`() {
        createPreferences()
        NotesPreferences.clearInstance()
        // A value written after the migration must not be migrated again
        sharedPreferences.edit(commit = true) {
            putBoolean(LEGACY_ALWAYS_SHOW_SEARCH_BAR_KEY, true)
        }

        createPreferences()

        assertThat(sharedPreferences.contains(LEGACY_ALWAYS_SHOW_SEARCH_BAR_KEY)).isTrue()
    }

    @Test
    fun `reset restores the automatic theme and the wallpaper accent`() {
        sharedPreferences.edit(commit = true) { putString("theme", "light") }
        val preferences = createPreferences()
        application.baseConfig.accentChoice = 2

        preferences.reset()

        assertThat(application.baseConfig.themeMode).isEqualTo(THEME_MODE_AUTO)
        assertThat(application.baseConfig.accentChoice).isEqualTo(ACCENT_SYSTEM)
        assertThat(sharedPreferences.getInt(PREFERENCES_SCHEMA_KEY, 0))
            .isEqualTo(LATEST_PREFERENCES_SCHEMA)
    }

    @Test
    fun `importing preferences exported by an older version migrates them`() {
        val preferences = createPreferences()
        val json =
            File.createTempFile("preferences", ".json").apply {
                writeText("""{"theme": "superDark", "alwaysShowSearchBar": true, "view": "grid"}""")
                deleteOnExit()
            }

        val success = preferences.import(application, Uri.fromFile(json))

        assertThat(success).isTrue()
        assertThat(application.baseConfig.themeMode).isEqualTo(THEME_MODE_DARK)
        assertThat(sharedPreferences.contains(LEGACY_ALWAYS_SHOW_SEARCH_BAR_KEY)).isFalse()
        assertThat(sharedPreferences.getInt(PREFERENCES_SCHEMA_KEY, 0))
            .isEqualTo(LATEST_PREFERENCES_SCHEMA)
    }

    @Test
    fun `exported preferences contain the theme and the accent of Commons`() {
        val preferences = createPreferences()
        application.baseConfig.themeMode = THEME_MODE_LIGHT
        application.baseConfig.accentChoice = 3
        val json =
            File.createTempFile("preferences", ".json").apply {
                writeText(preferences.toJsonString())
                deleteOnExit()
            }
        application.baseConfig.themeMode = THEME_MODE_DARK
        application.baseConfig.accentChoice = ACCENT_SYSTEM

        preferences.import(application, Uri.fromFile(json))

        assertThat(application.baseConfig.themeMode).isEqualTo(THEME_MODE_LIGHT)
        assertThat(application.baseConfig.accentChoice).isEqualTo(3)
        assertThat(sharedPreferences.contains(NotesPreferences.THEME_MODE_KEY)).isFalse()
        assertThat(sharedPreferences.contains(NotesPreferences.ACCENT_CHOICE_KEY)).isFalse()
    }

    @Test
    fun `removed editor and read-only mode preferences are deleted`() {
        sharedPreferences.edit(commit = true) {
            putString("theme", "dark")
            putInt(PREFERENCES_SCHEMA_KEY, 1)
            putString("editNoteActivityTopActions", "SHARE,ARCHIVE")
            putString("editNoteActivityBottomAction", "share")
            putString("defaultListNoteViewMode", "readOnly")
        }

        createPreferences()

        assertThat(sharedPreferences.contains("editNoteActivityTopActions")).isFalse()
        assertThat(sharedPreferences.contains("editNoteActivityBottomAction")).isFalse()
        assertThat(sharedPreferences.contains("defaultListNoteViewMode")).isFalse()
        assertThat(sharedPreferences.getInt(PREFERENCES_SCHEMA_KEY, 0))
            .isEqualTo(LATEST_PREFERENCES_SCHEMA)
    }
}
