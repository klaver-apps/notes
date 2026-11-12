package com.klaver.notes.desktop.settings

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.klaver.notes.desktop.APP_ROOT_TAG
import com.klaver.notes.desktop.ardoise.ArdoiseAccent
import com.klaver.notes.desktop.ardoise.ArdoiseThemeMode
import com.klaver.notes.desktop.data.SampleData
import com.klaver.notes.desktop.main.MainModel
import com.klaver.notes.desktop.main.MainTestData
import com.klaver.notes.desktop.main.Screen
import com.klaver.notes.desktop.main.WINDOW_WIDTH
import com.klaver.notes.desktop.main.awaitText
import com.klaver.notes.desktop.main.showMainWindow
import com.klaver.notes.desktop.sync.SyncOptions
import com.klaver.notes.desktop.sync.SyncService
import io.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import java.nio.file.Files
import java.util.Locale
import org.junit.After
import org.junit.Before
import org.junit.Test

/**
 * Images of the settings (sous-étape 14), on the sample notes, in French, light and dark
 * (desktop/src/screenshots/Settings_*, Labels_hidden_*): `./gradlew :desktop:recordRoborazziJvm`
 * records them, `./gradlew :desktop:verifyRoborazziJvm` compares.
 */
@OptIn(ExperimentalTestApi::class)
class SettingsScreenshotTest {
    private lateinit var defaultLocale: Locale
    private lateinit var data: MainTestData
    private val syncDir: File = Files.createTempDirectory("notes-settings-sync").toFile()

    @Before
    fun setUp() {
        defaultLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        data = MainTestData()
    }

    @After
    fun tearDown() {
        AppLanguage.apply("")
        Locale.setDefault(defaultLocale)
        data.close()
        check(syncDir.deleteRecursively())
    }

    /** Every section, the synchronisation running (no device paired). */
    @Test fun settingsLight() = captureSettings("Settings_light", dark = false)

    @Test fun settingsDark() = captureSettings("Settings_dark", dark = true)

    /** "Appearance", the theme and the accent taken from the settings (dark, Ocean). */
    @Test
    fun appearanceDark() =
        capture(
            "Settings_appearance_dark",
            SettingsStore.inMemory(
                AppSettings.ThemeMode to ArdoiseThemeMode.Dark,
                AppSettings.Accent to ArdoiseAccent.Ocean,
            ),
        ) { model ->
            runOnIdle {
                model.open(Screen.Settings)
                model.open(Screen.SettingsPage(AppearanceSettingsSection.APPEARANCE_PAGE))
            }
        }

    @Test
    fun appearanceLight() =
        capture(
            "Settings_appearance_light",
            SettingsStore.inMemory(AppSettings.ThemeMode to ArdoiseThemeMode.Light),
        ) { model ->
            runOnIdle {
                model.open(Screen.Settings)
                model.open(Screen.SettingsPage(AppearanceSettingsSection.APPEARANCE_PAGE))
            }
        }

    /** The choice of the language. */
    @Test
    fun languageLight() =
        capture("Settings_language_light", SettingsStore.inMemory(), dark = false) { model ->
            runOnIdle { model.open(Screen.Settings) }
            onNodeWithTag(LANGUAGE_ROW_TAG).performClick()
        }

    /** The whole window in English, chosen in the settings. */
    @Test
    fun englishLight() =
        capture(
            "Settings_english_light",
            SettingsStore.inMemory(AppSettings.Language to "en"),
            dark = false,
        ) {
            awaitText("Search your notes")
        }

    /** A label hidden from home, in the management of the labels. */
    @Test
    fun labelHiddenLight() =
        capture(
            "Labels_hidden_light",
            SettingsStore.inMemory(
                AppSettings.LabelsHiddenInNavigation to setOf(SampleData.LABEL_TRAVEL)
            ),
            dark = false,
        ) { model ->
            runOnIdle { model.open(Screen.Labels) }
        }

    private fun capture(
        name: String,
        settings: SettingsStore,
        /**
         * The theme; `null`: the one of the [settings] (never "system": it depends on the host).
         */
        dark: Boolean? = null,
        then: ComposeUiTest.(MainModel) -> Unit,
    ) =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data, darkTheme = dark, settings = settings)
            then(model)
            waitForIdle()
            onNodeWithTag(APP_ROOT_TAG).captureRoboImage("$name.png")
        }

    private fun captureSettings(name: String, dark: Boolean) {
        val sync = SyncService(syncDir, SyncOptions(port = 0, discovery = false))
        try {
            sync.start()
            runDesktopComposeUiTest(WINDOW_WIDTH, TALL_WINDOW_HEIGHT) {
                val model = showMainWindow(data, darkTheme = dark, sync = sync)
                runOnIdle { model.open(Screen.Settings) }
                awaitText("Aucun appareil appairé")
                waitForIdle()
                onNodeWithTag(APP_ROOT_TAG).captureRoboImage("$name.png")
            }
        } finally {
            sync.close()
        }
    }

    private companion object {
        const val WINDOW_HEIGHT = 680
        /** The whole screen of the settings at once. */
        const val TALL_WINDOW_HEIGHT = 1000
    }
}
