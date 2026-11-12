package com.klaver.notes.desktop.settings

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.klaver.notes.desktop.integration.Autostart
import com.klaver.notes.desktop.main.MainModel
import com.klaver.notes.desktop.main.MainTestData
import com.klaver.notes.desktop.main.Screen
import com.klaver.notes.desktop.main.TIMEOUT
import com.klaver.notes.desktop.main.WINDOW_HEIGHT
import com.klaver.notes.desktop.main.WINDOW_WIDTH
import com.klaver.notes.desktop.main.showMainWindow
import java.io.File
import java.nio.file.Files
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The section "Desktop" of the settings (sous-étape 16): keep running in the system tray, start
 * with the session (in a configuration folder of the test, never `~/.config/autostart`).
 */
@OptIn(ExperimentalTestApi::class)
class DesktopIntegrationSettingsTest {
    private lateinit var defaultLocale: Locale
    private lateinit var data: MainTestData
    private val dir: File = Files.createTempDirectory("notes-desktop-settings").toFile()
    private val template =
        File(dir, "package/com.klaver.notes-autostart.desktop").apply {
            parentFile.mkdirs()
            writeText(
                "[Desktop Entry]\nType=Application\nExec=/usr/bin/notes-desktop --background\n"
            )
        }
    private val configHome = File(dir, "config")

    @Before
    fun setUp() {
        defaultLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        data = MainTestData()
    }

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        data.close()
        check(dir.deleteRecursively())
    }

    private fun androidx.compose.ui.test.ComposeUiTest.openSettings(model: MainModel) {
        onNodeWithContentDescription("Plus d’options").performClick()
        onNodeWithText("Paramètres").performClick()
        waitUntil(timeoutMillis = TIMEOUT) { model.screen.value == Screen.Settings }
    }

    @Test
    fun keepRunningInTheSystemTray() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val settings = SettingsStore.inMemory()
            val tray = MutableStateFlow(true)
            val desktop = DesktopIntegration(Autostart(configHome, template), tray)
            val model = showMainWindow(data, settings = settings, desktop = desktop)
            openSettings(model)
            onNodeWithTag(RUN_IN_BACKGROUND_TAG).performScrollTo().assertIsOn().assertIsEnabled()
            onNodeWithText("Notes reste dans la barre système et continue de synchroniser")
                .assertExists()
            onNodeWithTag(RUN_IN_BACKGROUND_TAG).performClick()
            waitUntil(timeoutMillis = TIMEOUT) { !settings[DesktopSettings.RunInBackground] }
            onNodeWithTag(RUN_IN_BACKGROUND_TAG).assertIsOff()
            // Exported, imported and reset with the other settings
            assertTrue(DesktopSettings.RunInBackground in SettingsContext(settings, model).keys)

            // The panel gone: closing the window quits, the switch says why
            tray.value = false
            waitForIdle()
            onNodeWithTag(RUN_IN_BACKGROUND_TAG).assertIsNotEnabled()
            onNodeWithText(
                    "Pas de barre système dans cette session : fermer la fenêtre quitte Notes"
                )
                .assertExists()
        }

    @Test
    fun startWithTheSession() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val autostart = Autostart(configHome, template)
            val desktop = DesktopIntegration(autostart, MutableStateFlow(true))
            val model = showMainWindow(data, desktop = desktop)
            openSettings(model)
            onNodeWithTag(AUTOSTART_TAG).performScrollTo().assertIsOff().assertIsEnabled()
            onNodeWithTag(AUTOSTART_TAG).performClick()
            waitUntil(timeoutMillis = TIMEOUT) { autostart.isEnabled }
            onNodeWithTag(AUTOSTART_TAG).assertIsOn()
            val entry = File(configHome, "autostart/com.klaver.notes.desktop")
            assertEquals(template.readText(), entry.readText())

            onNodeWithTag(AUTOSTART_TAG).performClick()
            waitUntil(timeoutMillis = TIMEOUT) { !entry.exists() }
            onNodeWithTag(AUTOSTART_TAG).assertIsOff()
        }

    @Test
    fun notInstalledTheStartWithTheSessionWaits() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val autostart = Autostart(configHome, template = null)
            val model =
                showMainWindow(
                    data,
                    desktop = DesktopIntegration(autostart, MutableStateFlow(true)),
                )
            openSettings(model)
            onNodeWithTag(AUTOSTART_TAG).performScrollTo().assertIsOff().assertIsNotEnabled()
            onNodeWithText("Disponible une fois Notes installée par son paquet").assertExists()
            assertFalse(File(configHome, "autostart").exists())
        }
}
