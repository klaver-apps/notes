package com.klaver.notes.desktop.settings

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.klaver.notes.desktop.APP_ROOT_TAG
import com.klaver.notes.desktop.ardoise.ACCENT_SWATCH_TAG
import com.klaver.notes.desktop.ardoise.ArdoiseAccent
import com.klaver.notes.desktop.ardoise.ArdoiseThemeMode
import com.klaver.notes.desktop.data.NoteSortBy
import com.klaver.notes.desktop.data.SampleData
import com.klaver.notes.desktop.editor.FakeFilePicker
import com.klaver.notes.desktop.main.LABEL_ROW_TAG
import com.klaver.notes.desktop.main.MainModel
import com.klaver.notes.desktop.main.MainTestData
import com.klaver.notes.desktop.main.NavigationTags
import com.klaver.notes.desktop.main.NotesView
import com.klaver.notes.desktop.main.SHOWN_DATA_DIR
import com.klaver.notes.desktop.main.Screen
import com.klaver.notes.desktop.main.TIMEOUT
import com.klaver.notes.desktop.main.WINDOW_HEIGHT
import com.klaver.notes.desktop.main.WINDOW_WIDTH
import com.klaver.notes.desktop.main.awaitText
import com.klaver.notes.desktop.main.showMainWindow
import java.io.File
import java.nio.file.Files
import java.util.Locale
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The screen of the settings with the mouse and the keyboard, rendered off screen: sections,
 * appearance (theme, accent), language, devices, export, import and reset, labels hidden from home.
 */
@OptIn(ExperimentalTestApi::class)
class SettingsScreenTest {
    private lateinit var defaultLocale: Locale
    private lateinit var data: MainTestData
    private val files: File = Files.createTempDirectory("notes-settings-files").toFile()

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
        check(files.deleteRecursively())
    }

    private fun androidx.compose.ui.test.ComposeUiTest.openSettings(model: MainModel) {
        onNodeWithTag(NavigationTags.SETTINGS).performClick()
        waitUntil(timeoutMillis = TIMEOUT) { model.screen.value == Screen.Settings }
        onNodeWithTag(SETTINGS_SCREEN_TAG).assertIsDisplayed()
    }

    /**
     * Sous-étape 23 (avis de la revue 22 sur le choix 2 de la 21): the key of the data moved from
     * its file to the wallet of the desktop was only told in the log. The settings say where the
     * key is, and that the data can't be read without the wallet once it was moved there.
     */
    @Test
    fun theAdvancedSettingsSayWhereTheKeyOfTheDataIs() {
        val dir = java.nio.file.Files.createTempDirectory("notes-settings-key").toFile()
        try {
            fun shown(descriptor: String, text: String) {
                java.io.File(dir, "key.json").writeText(descriptor)
                runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
                    val model = showMainWindow(data, dataDir = dir)
                    openSettings(model)
                    waitUntil(timeoutMillis = TIMEOUT) {
                        onAllNodesWithTag(DATA_KEY_ROW_TAG).fetchSemanticsNodes().isNotEmpty()
                    }
                    onNodeWithTag(DATA_KEY_ROW_TAG).performScrollTo().assertIsDisplayed()
                    onNodeWithText(text, substring = true).assertIsDisplayed()
                }
            }
            shown("""{"version":1,"store":"file"}""", "Gardée dans un fichier du dossier")
            shown(
                """{"version":1,"store":"kwallet","entry":"master-key-1"}""",
                "Gardée par le portefeuille du bureau",
            )
            shown(
                """{"version":1,"store":"kwallet","entry":"master-key-1","movedFromFile":true}""",
                "sans ce portefeuille, les données de cet ordinateur ne peuvent plus être lues",
            )
        } finally {
            check(dir.deleteRecursively())
        }
    }

    @Test
    fun theSectionsOfThePcInTheOrderOfAndroid() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            openSettings(model)
            onNodeWithText("Aspect et comportement", ignoreCase = true).assertIsDisplayed()
            onNodeWithTag(APPEARANCE_ROW_TAG).assertIsDisplayed()
            onNodeWithTag(LANGUAGE_ROW_TAG).assertIsDisplayed()
            onNodeWithText("Langue de la session").assertIsDisplayed()
            // No synchronisation (--no-sync): no "Devices"
            assertTrue(onAllNodesWithTag(DEVICES_ROW_TAG).fetchSemanticsNodes().isEmpty())
            onNodeWithText("Sécurité", ignoreCase = true).performScrollTo().assertIsDisplayed()
            onNodeWithTag(DATA_FOLDER_ROW_TAG).performScrollTo().assertIsDisplayed()
            onNodeWithText(SHOWN_DATA_DIR.path).assertIsDisplayed()
            onNodeWithTag(RESET_SETTINGS_TAG).performScrollTo().assertIsDisplayed()
            // The desktop (16), between the security and the advanced settings
            onNodeWithText("Bureau", ignoreCase = true).performScrollTo().assertIsDisplayed()
            // The backups (15) are shown with the backups of the app (BackupSettingsScreenTest)
            onAllNodesWithText("Sauvegardes", ignoreCase = true).fetchSemanticsNodes().let {
                assertTrue(it.isEmpty())
            }
            // Échap: back to the notes
            onNodeWithTag(APP_ROOT_TAG).performKeyInput { pressKey(Key.Escape) }
            waitUntil(timeoutMillis = TIMEOUT) { model.screen.value == Screen.Overview }
        }

    /** B2 of 21f, as Android (A3): the synchronisation before the backups. */
    @Test
    fun theSynchronisationComesBeforeTheBackups() {
        val sections = SettingsSections.all.sortedBy { it.slot }
        assertTrue(
            sections.map { it.slot }.toString(),
            sections.indexOf(SyncSettingsSection) < sections.indexOf(BackupSettingsSection),
        )
    }

    @Test
    fun theThemeAndTheAccentOfTheAppearance() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val settings = SettingsStore.inMemory()
            val model = showMainWindow(data, darkTheme = null, settings = settings)
            openSettings(model)
            onNodeWithTag(APPEARANCE_ROW_TAG).performClick()
            waitUntil(timeoutMillis = TIMEOUT) {
                model.screen.value == Screen.SettingsPage(AppearanceSettingsSection.APPEARANCE_PAGE)
            }
            onNodeWithText("Thème", ignoreCase = true).assertIsDisplayed()
            onNodeWithText("Sombre").performClick()
            waitUntil(timeoutMillis = TIMEOUT) {
                settings[AppSettings.ThemeMode] == ArdoiseThemeMode.Dark
            }
            onNodeWithTag(ACCENT_SWATCH_TAG + ArdoiseAccent.Coral.name).performClick()
            waitUntil(timeoutMillis = TIMEOUT) {
                settings[AppSettings.Accent] == ArdoiseAccent.Coral
            }
            onNodeWithText("Corail").assertIsDisplayed()
            onNodeWithText("Automatique").performClick()
            waitUntil(timeoutMillis = TIMEOUT) {
                settings[AppSettings.ThemeMode] == ArdoiseThemeMode.System
            }
            onNodeWithContentDescription("Retour").performClick()
            waitUntil(timeoutMillis = TIMEOUT) { model.screen.value == Screen.Settings }
        }

    @Test
    fun theLanguageChangesTheTextsAtOnce() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val settings = SettingsStore.inMemory()
            val model = showMainWindow(data, settings = settings)
            openSettings(model)
            onNodeWithTag(LANGUAGE_ROW_TAG).performClick()
            onNodeWithTag(LANGUAGE_OPTION_TAG + "en").performScrollTo().performClick()
            waitUntil(timeoutMillis = TIMEOUT) { settings[AppSettings.Language] == "en" }
            awaitText("Settings")
            onNodeWithText("English").assertIsDisplayed()
            onNodeWithText("Appearance").assertIsDisplayed()
            // The screen stays the same
            assertEquals(Screen.Settings, model.screen.value)
            onNodeWithTag(LANGUAGE_ROW_TAG).performClick()
            onNodeWithTag(LANGUAGE_OPTION_TAG).performScrollTo().performClick()
            waitUntil(timeoutMillis = TIMEOUT) { settings[AppSettings.Language] == "" }
            awaitText("Réglages")
            assertEquals(Locale.FRANCE, Locale.getDefault())
        }

    @Test
    fun exportThenImportTheSettings() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val settings = SettingsStore.inMemory(AppSettings.SortBy to NoteSortBy.TITLE)
            val picker = FakeFilePicker()
            val model = showMainWindow(data, settings = settings, filePicker = picker)
            openSettings(model)

            val exported = File(files, ManageSettingsSection.FILE_NAME)
            picker.save += exported
            onNodeWithTag(EXPORT_SETTINGS_TAG).performScrollTo().performClick()
            onNodeWithText("Exporter").performClick()
            awaitText("Paramètres exportés avec succès")
            assertEquals(ManageSettingsSection.FILE_NAME, picker.asked.single().first)
            val json = Json.parseToJsonElement(exported.readText()).jsonObject
            assertEquals(JsonPrimitive("autoSortByTitle"), json["notesSorting"])
            assertEquals(JsonPrimitive("grid"), json["view"])

            // A file of the phone
            val android = File(files, "android.json")
            android.writeText("""{"view": "list", "themeMode": 1, "preferencesSchemaId": 4}""")
            picker.open += listOf(android)
            onNodeWithTag(IMPORT_SETTINGS_TAG).performScrollTo().performClick()
            onNodeWithText("Importer").performClick()
            awaitText("Paramètres importés avec succès")
            waitUntil(timeoutMillis = TIMEOUT) { model.display.value.view == NotesView.LIST }
            assertEquals(ArdoiseThemeMode.Dark, settings[AppSettings.ThemeMode])
            // The other settings are kept
            assertEquals(NoteSortBy.TITLE, settings[AppSettings.SortBy])

            // Not settings: nothing changes
            val other = File(files, "other.json")
            other.writeText("""{"name": "not settings"}""")
            picker.open += listOf(other)
            onNodeWithTag(IMPORT_SETTINGS_TAG).performScrollTo().performClick()
            onNodeWithText("Importer").performClick()
            awaitText("Échec de l'importation des paramètres", substring = true)
            assertEquals(NotesView.LIST, settings[AppSettings.View])

            // Cancelled dialog: nothing
            onNodeWithTag(IMPORT_SETTINGS_TAG).performScrollTo().performClick()
            onNodeWithText("Annuler").performClick()
            assertEquals(3, picker.asked.size)
        }

    @Test
    fun resetPutsBackTheDefaultsAfterTheQuestion() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val settings =
                SettingsStore.inMemory(
                    AppSettings.View to NotesView.LIST,
                    AppSettings.Accent to ArdoiseAccent.Amber,
                )
            val model = showMainWindow(data, settings = settings)
            openSettings(model)
            onNodeWithTag(RESET_SETTINGS_TAG).performScrollTo().performClick()
            onNodeWithText("Tous les paramètres seront réinitialisés", substring = true)
                .assertIsDisplayed()
            // The button (the title of the question says the same)
            onNode(hasText("Réinitialiser les paramètres") and hasClickAction()).performClick()
            awaitText("Tous les paramètres ont été réinitialisés avec succès")
            assertEquals(NotesView.GRID, settings[AppSettings.View])
            assertEquals(ArdoiseAccent.Mint, settings[AppSettings.Accent])
            waitUntil(timeoutMillis = TIMEOUT) { model.display.value.view == NotesView.GRID }
        }

    @Test
    fun aLabelHiddenFromHomeByItsMenu() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val settings = SettingsStore.inMemory()
            val model = showMainWindow(data, settings = settings)
            onNodeWithTag(NavigationTags.LABEL_PREFIX + SampleData.LABEL_TRAVEL).assertIsDisplayed()
            // The management of the labels, from the menu
            onNodeWithTag(NavigationTags.EDIT_LABELS).performClick()
            waitUntil(timeoutMillis = TIMEOUT) { model.screen.value == Screen.Labels }
            onNode(
                    hasContentDescription("Plus d’options") and
                        hasAnyAncestor(hasTestTag(LABEL_ROW_TAG + SampleData.LABEL_TRAVEL))
                )
                .performClick()
            onNodeWithText("Masquer de l'accueil").performClick()
            waitUntil(timeoutMillis = TIMEOUT) {
                settings[AppSettings.LabelsHiddenInNavigation] == setOf(SampleData.LABEL_TRAVEL)
            }
            awaitText("masqué de l'accueil", substring = true)
            // No longer in the menu, whatever the screen; the others stay
            waitUntil(timeoutMillis = TIMEOUT) {
                onAllNodesWithTag(NavigationTags.LABEL_PREFIX + SampleData.LABEL_TRAVEL)
                    .fetchSemanticsNodes()
                    .isEmpty()
            }
            onNodeWithTag(NavigationTags.LABEL_PREFIX + SampleData.LABEL_WORK).assertIsDisplayed()
            onNodeWithContentDescription("Retour").performClick()
            waitUntil(timeoutMillis = TIMEOUT) { model.screen.value == Screen.Overview }
            assertTrue(
                onAllNodesWithTag(NavigationTags.LABEL_PREFIX + SampleData.LABEL_TRAVEL)
                    .fetchSemanticsNodes()
                    .isEmpty()
            )
        }
}
