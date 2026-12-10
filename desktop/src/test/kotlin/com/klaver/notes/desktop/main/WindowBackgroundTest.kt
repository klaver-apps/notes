package com.klaver.notes.desktop.main

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import com.klaver.notes.desktop.LocalWindowBackground
import com.klaver.notes.desktop.NotesWindow
import com.klaver.notes.desktop.ardoise.DefaultArdoiseAccent
import com.klaver.notes.desktop.ardoise.ardoiseColors
import com.klaver.notes.desktop.settings.SettingsStore
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The AWT window takes the background colour of the theme: what Compose has not drawn yet (first
 * display, window maximised or stretched) no longer shows in white.
 */
@OptIn(ExperimentalTestApi::class)
class WindowBackgroundTest {
    @Test
    fun theWindowTakesTheBackgroundOfTheTheme() = runComposeUiTest {
        MainTestData(empty = true).use { data ->
            val reported = mutableListOf<Color>()
            var dark by mutableStateOf(false)
            setContent {
                val scope = rememberCoroutineScope()
                val model = remember {
                    MainModel(
                        data.database,
                        scope,
                        clock = { data.now },
                        settings = SettingsStore.inMemory(),
                    )
                }
                CompositionLocalProvider(LocalWindowBackground provides { reported += it }) {
                    NotesWindow(dark, model, data.thumbnails())
                }
            }
            waitForIdle()
            assertEquals(
                ardoiseColors(false, false, DefaultArdoiseAccent).bg,
                reported.lastOrNull(),
            )
            dark = true
            waitForIdle()
            assertEquals(ardoiseColors(true, false, DefaultArdoiseAccent).bg, reported.lastOrNull())
        }
    }
}
