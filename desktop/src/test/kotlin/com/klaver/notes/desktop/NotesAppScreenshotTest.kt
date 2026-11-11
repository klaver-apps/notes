package com.klaver.notes.desktop

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import io.github.takahirom.roborazzi.captureRoboImage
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
