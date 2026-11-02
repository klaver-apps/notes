package com.philkes.notallyx.preference

import android.app.Application
import android.content.SharedPreferences
import android.net.Uri
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.philkes.notallyx.presentation.viewmodel.preference.EditAction
import com.philkes.notallyx.presentation.viewmodel.preference.NotallyXPreferences
import com.philkes.notallyx.presentation.viewmodel.preference.NotallyXPreferences.Companion.LATEST_PREFERENCES_SCHEMA
import com.philkes.notallyx.presentation.viewmodel.preference.NotallyXPreferences.Companion.LEGACY_ALWAYS_SHOW_SEARCH_BAR_KEY
import com.philkes.notallyx.presentation.viewmodel.preference.NotallyXPreferences.Companion.PREFERENCES_SCHEMA_KEY
import com.philkes.notallyx.presentation.viewmodel.preference.Theme
import com.philkes.notallyx.test.FakeAndroidKeyStore
import java.io.File
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [35])
class NotallyXPreferencesMigrationTest {

    private lateinit var application: Application
    private lateinit var sharedPreferences: SharedPreferences

    @Before
    fun setUp() {
        FakeAndroidKeyStore.setup
        application = ApplicationProvider.getApplicationContext()
        sharedPreferences = PreferenceManager.getDefaultSharedPreferences(application)
        sharedPreferences.edit(commit = true) { clear() }
        NotallyXPreferences.clearInstance()
    }

    @After
    fun tearDown() {
        NotallyXPreferences.clearInstance()
    }

    private fun createPreferences() = NotallyXPreferences.getInstance(application)

    @Test
    fun `new installation uses the dark theme by default`() {
        val preferences = createPreferences()

        assertThat(preferences.theme.value).isEqualTo(Theme.DARK)
        assertThat(preferences.amoledBlack.value).isFalse()
        assertThat(sharedPreferences.getInt(PREFERENCES_SCHEMA_KEY, 0))
            .isEqualTo(LATEST_PREFERENCES_SCHEMA)
    }

    @Test
    fun `existing installation that never changed the theme keeps following the system`() {
        sharedPreferences.edit(commit = true) { putString("view", "grid") }

        val preferences = createPreferences()

        assertThat(preferences.theme.value).isEqualTo(Theme.FOLLOW_SYSTEM)
        assertThat(preferences.amoledBlack.value).isFalse()
    }

    @Test
    fun `existing theme choice is kept`() {
        sharedPreferences.edit(commit = true) { putString("theme", "light") }

        assertThat(createPreferences().theme.value).isEqualTo(Theme.LIGHT)
    }

    @Test
    fun `super dark theme is migrated to dark with pure black enabled`() {
        sharedPreferences.edit(commit = true) { putString("theme", "superDark") }

        val preferences = createPreferences()

        assertThat(preferences.theme.value).isEqualTo(Theme.DARK)
        assertThat(preferences.amoledBlack.value).isTrue()
        assertThat(sharedPreferences.getString("theme", null)).isEqualTo("dark")
    }

    @Test
    fun `super dark theme stored as enum name is migrated as well`() {
        sharedPreferences.edit(commit = true) { putString("theme", "SUPER_DARK") }

        val preferences = createPreferences()

        assertThat(preferences.theme.value).isEqualTo(Theme.DARK)
        assertThat(preferences.amoledBlack.value).isTrue()
    }

    @Test
    fun `always show search bar preference is silently removed`() {
        sharedPreferences.edit(commit = true) {
            putString("theme", "light")
            putBoolean(LEGACY_ALWAYS_SHOW_SEARCH_BAR_KEY, true)
        }

        createPreferences()

        assertThat(sharedPreferences.contains(LEGACY_ALWAYS_SHOW_SEARCH_BAR_KEY)).isFalse()
        assertThat(sharedPreferences.getString("theme", null)).isEqualTo("light")
    }

    @Test
    fun `migrations only run once`() {
        createPreferences()
        NotallyXPreferences.clearInstance()
        // A value written after the migration must not be migrated again
        sharedPreferences.edit(commit = true) {
            putBoolean(LEGACY_ALWAYS_SHOW_SEARCH_BAR_KEY, true)
        }

        createPreferences()

        assertThat(sharedPreferences.contains(LEGACY_ALWAYS_SHOW_SEARCH_BAR_KEY)).isTrue()
    }

    @Test
    fun `reset restores the dark default theme`() {
        sharedPreferences.edit(commit = true) { putString("theme", "light") }
        val preferences = createPreferences()

        preferences.reset()

        assertThat(preferences.theme.value).isEqualTo(Theme.DARK)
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
        assertThat(preferences.theme.value).isEqualTo(Theme.DARK)
        assertThat(preferences.amoledBlack.value).isTrue()
        assertThat(sharedPreferences.contains(LEGACY_ALWAYS_SHOW_SEARCH_BAR_KEY)).isFalse()
        assertThat(sharedPreferences.getInt(PREFERENCES_SCHEMA_KEY, 0))
            .isEqualTo(LATEST_PREFERENCES_SCHEMA)
    }

    @Test
    fun `exported preferences can be imported again`() {
        val preferences = createPreferences()
        preferences.amoledBlack.refresh()
        sharedPreferences.edit(commit = true) {
            putString("theme", "dark")
            putBoolean("amoledBlack", true)
        }
        val json =
            File.createTempFile("preferences", ".json").apply {
                writeText(preferences.toJsonString())
                deleteOnExit()
            }
        sharedPreferences.edit(commit = true) {
            putString("theme", "light")
            putBoolean("amoledBlack", false)
        }

        preferences.import(application, Uri.fromFile(json))

        assertThat(preferences.theme.value).isEqualTo(Theme.DARK)
        assertThat(preferences.amoledBlack.value).isTrue()
    }

    @Test
    fun `legacy default editor top actions are replaced by the new default`() {
        sharedPreferences.edit(commit = true) {
            putString("theme", "dark")
            putString("editNoteActivityTopActions", "SEARCH,REMINDERS,PIN")
        }

        val preferences = createPreferences()

        assertThat(preferences.getSafeEditNoteActivityTopActions())
            .containsExactly(EditAction.PIN, EditAction.REMINDERS)
    }

    @Test
    fun `customized editor top actions keep the first two actions`() {
        sharedPreferences.edit(commit = true) {
            putString("theme", "dark")
            putString("editNoteActivityTopActions", "SHARE,ARCHIVE,PIN")
            putString("editNoteActivityBottomAction", "share")
        }

        val preferences = createPreferences()

        assertThat(preferences.getSafeEditNoteActivityTopActions())
            .containsExactly(EditAction.SHARE, EditAction.ARCHIVE)
        // Kept for the compatibility of exported settings
        assertThat(preferences.editNoteActivityBottomAction.value).isEqualTo(EditAction.SHARE)
    }

    @Test
    fun `editor top actions with an unexpected size are completed with the defaults`() {
        val preferences = createPreferences()
        sharedPreferences.edit(commit = true) { putString("editNoteActivityTopActions", "SHARE") }
        preferences.editNoteActivityTopActions.refresh()

        assertThat(preferences.getSafeEditNoteActivityTopActions())
            .containsExactly(EditAction.SHARE, EditAction.PIN)
    }
}
