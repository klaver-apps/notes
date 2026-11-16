package com.klaver.notes.desktop

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.klaver.notes.desktop.main.MainTestData
import com.klaver.notes.desktop.main.NEW_NOTE_TAG
import com.klaver.notes.desktop.main.NavigationTags
import com.klaver.notes.desktop.sync.SyncOptions
import com.klaver.notes.desktop.sync.SyncService
import io.github.takahirom.roborazzi.captureRoboImage
import java.nio.file.Files
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Tests d'interface rendus hors écran (aucune fenêtre ouverte), comparés aux images de référence de
 * desktop/src/screenshots : `./gradlew :desktop:recordRoborazziJvm` pour les enregistrer,
 * `./gradlew :desktop:verifyRoborazziJvm` pour vérifier. L'écran principal a ses propres tests
 * (`main/`).
 */
@OptIn(ExperimentalTestApi::class)
class NotesAppScreenshotTest {
    private lateinit var defaultLocale: Locale

    @Before
    fun setLocale() {
        defaultLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
    }

    @After fun restoreLocale() = Locale.setDefault(defaultLocale)

    /** Premier lancement : aucune note. */
    @Test fun emptyWindowLight() = capture(darkTheme = false, name = "NotesApp_empty_light")

    @Test fun emptyWindowDark() = capture(darkTheme = true, name = "NotesApp_empty_dark")

    /**
     * L'écran des appareils, ouvert depuis les réglages (section « Synchronisation ») quand la
     * synchro tourne, comme sur le téléphone.
     */
    @Test
    fun devicesScreenOpensThePairingWhileItIsShown() {
        val dataDir = Files.createTempDirectory("notes-app-test").toFile()
        val sync = SyncService(dataDir, SyncOptions(port = 0, discovery = false))
        MainTestData(empty = true).use { data ->
            try {
                sync.start()
                runDesktopComposeUiTest(width = 720, height = 560) {
                    setContent { NotesApp(darkTheme = false, storage = data.storage, sync = sync) }
                    assertFalse(sync.state.value.pairingOpen)
                    onNodeWithTag(NavigationTags.SETTINGS).performClick()
                    onNodeWithText("Aucun appareil appairé").assertIsDisplayed()
                    onNodeWithText("Appareils").performClick()
                    onNodeWithText("Appareils appairés", ignoreCase = true).assertIsDisplayed()
                    onNodeWithText("Aucun appareil appairé").assertIsDisplayed()
                    assertTrue(sync.state.value.pairingOpen)
                    onNodeWithContentDescription("Retour").performClick()
                    onNodeWithText("Synchronisation", ignoreCase = true).assertIsDisplayed()
                    assertFalse(sync.state.value.pairingOpen)
                    onNodeWithTag(NavigationTags.NOTES).performClick()
                    onNodeWithTag(NEW_NOTE_TAG).assertIsDisplayed()
                    assertFalse(sync.state.value.pairingOpen)
                    // The row of the menu while no device is paired opens the same screen
                    onNodeWithTag(NavigationTags.DEVICES).performClick()
                    onNodeWithText("Appareils appairés", ignoreCase = true).assertIsDisplayed()
                    assertTrue(sync.state.value.pairingOpen)
                }
            } finally {
                sync.close()
                check(dataDir.deleteRecursively())
            }
        }
    }

    private fun capture(darkTheme: Boolean, name: String) =
        MainTestData(empty = true).use { data ->
            runDesktopComposeUiTest(width = WIDTH, height = HEIGHT) {
                setContent { NotesApp(darkTheme = darkTheme, storage = data.storage) }
                waitUntil(timeoutMillis = TIMEOUT) {
                    onAllNodesWithText("Aucune note pour l'instant")
                        .fetchSemanticsNodes()
                        .isNotEmpty()
                }
                onNodeWithTag(APP_ROOT_TAG).captureRoboImage("$name.png")
            }
        }

    private companion object {
        const val WIDTH = 720
        const val HEIGHT = 560
        const val TIMEOUT = 10_000L
    }
}
