package com.klaver.notes.desktop

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.klaver.notes.desktop.sync.SyncOptions
import com.klaver.notes.desktop.sync.SyncService
import io.github.takahirom.roborazzi.captureRoboImage
import java.nio.file.Files
import java.util.Locale
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests d'interface rendus hors écran (aucune fenêtre ouverte), comparés aux images de référence de
 * desktop/src/screenshots : `./gradlew :desktop:recordRoborazziJvm` pour les enregistrer,
 * `./gradlew :desktop:verifyRoborazziJvm` pour vérifier.
 */
@OptIn(ExperimentalTestApi::class)
class NotesAppScreenshotTest {
    @Test fun emptyWindowLight() = capture(darkTheme = false, name = "NotesApp_empty_light")

    @Test fun emptyWindowDark() = capture(darkTheme = true, name = "NotesApp_empty_dark")

    /** The only screen for now: the devices, behind a button, when the synchronisation runs. */
    @Test
    fun devicesScreenOpensThePairingWhileItIsShown() {
        val dataDir = Files.createTempDirectory("notes-app-test").toFile()
        val sync = SyncService(dataDir, SyncOptions(port = 0, discovery = false))
        val defaultLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        try {
            sync.start()
            runDesktopComposeUiTest(width = 720, height = 560) {
                setContent { NotesApp(darkTheme = false, sync = sync) }
                assertFalse(sync.state.value.pairingOpen)
                onNodeWithTag(OPEN_DEVICES_TAG).performClick()
                onNodeWithText("Appareils appairés", ignoreCase = true).assertIsDisplayed()
                onNodeWithText("Aucun appareil appairé").assertIsDisplayed()
                assertTrue(sync.state.value.pairingOpen)
                onNodeWithContentDescription("Retour").performClick()
                onNodeWithTag(OPEN_DEVICES_TAG).assertIsDisplayed()
                assertFalse(sync.state.value.pairingOpen)
            }
        } finally {
            Locale.setDefault(defaultLocale)
            sync.close()
            check(dataDir.deleteRecursively())
        }
    }

    private fun capture(darkTheme: Boolean, name: String) =
        runDesktopComposeUiTest(width = WIDTH, height = HEIGHT) {
            setContent { NotesApp(darkTheme = darkTheme) }
            onNodeWithTag(APP_ROOT_TAG).captureRoboImage("$name.png")
        }

    private companion object {
        const val WIDTH = 480
        const val HEIGHT = 320
    }
}
