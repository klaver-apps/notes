package com.klaver.notes.desktop.editor

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.klaver.notes.desktop.ardoise.DefaultArdoiseAccent
import com.klaver.notes.desktop.ardoise.ardoiseColors
import com.klaver.notes.desktop.ardoise.inactiveTabColor
import com.klaver.notes.desktop.data.SampleData
import com.klaver.notes.desktop.data.StoredNote
import com.klaver.notes.desktop.main.MainTestData
import com.klaver.notes.desktop.main.TIMEOUT
import com.klaver.notes.desktop.main.WINDOW_HEIGHT
import com.klaver.notes.desktop.main.WINDOW_WIDTH
import com.klaver.notes.desktop.main.noteColor
import com.klaver.notes.shared.model.NoteColor
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * P11 of 21c (`archive/document-scanning`, asked by the user): the tab of a note of a colour keeps
 * that colour when it is not the tab shown, darker; its title stays readable.
 */
@OptIn(ExperimentalTestApi::class)
class EditorTabColorTest {
    private lateinit var defaultLocale: Locale
    private lateinit var data: MainTestData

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
    }

    private fun note(title: String): StoredNote =
        runBlocking {
            data.database.note(SampleData.notes().first { it.second.title == title }.first)
        }!!

    /** "Réunion d'équipe" (STORM) opened, then a note without colour: its tab is not shown. */
    private fun ComposeUiTest.inactiveTabOfAColouredNote(dark: Boolean): Color {
        val meeting = note("Réunion d'équipe")
        val plain =
            SampleData.notes().first { (_, it) -> it.color == "#FFFFFF" || it.color == "DEFAULT" }
        val model =
            showEditorWindow(data, darkTheme = dark) { model ->
                model.openNote(meeting)
                model.openNote(runBlocking { data.database.note(plain.first) }!!)
            }
        waitUntil(timeoutMillis = TIMEOUT) { model.editors.tabs.value.size == 2 }
        waitForIdle()
        val tab = onNodeWithTag(EDITOR_TAB_TAG).captureToImage().toPixelMap()
        // Beside the icon, away from the line of its edge
        return tab[TAB_INSET, tab.height / 2]
    }

    private fun assertClose(expected: Color, actual: Color, what: String) {
        val close =
            listOf(
                    expected.red - actual.red,
                    expected.green - actual.green,
                    expected.blue - actual.blue,
                )
                .all { abs(it) <= 2f / 255 }
        assertTrue("$what: $actual instead of $expected", close)
    }

    @Test
    fun anInactiveTabKeepsTheColourOfItsNoteDarker() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val colors = ardoiseColors(isDark = false, isHighContrast = false, DefaultArdoiseAccent)
            val shown = noteColor(NoteColor.STORM.light, dark = false, colors.surface)
            val expected = inactiveTabColor(shown, colors)

            assertClose(expected, inactiveTabOfAColouredNote(dark = false), "light theme")
            assertTrue(expected.luminance() < shown.luminance())
        }

    @Test
    fun anInactiveTabKeepsTheColourOfItsNoteDarkerInTheDarkTheme() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val colors = ardoiseColors(isDark = true, isHighContrast = false, DefaultArdoiseAccent)
            val shown = noteColor(NoteColor.STORM.light, dark = true, colors.surface)
            val expected = inactiveTabColor(shown, colors)

            assertClose(expected, inactiveTabOfAColouredNote(dark = true), "dark theme")
            assertTrue(expected.luminance() < shown.luminance())
        }

    /** Its title (ink) reads on every colour of the palette, in both themes, hovered or not. */
    @Test
    fun theTitleOfAnInactiveColouredTabStaysReadable() {
        for (dark in listOf(false, true)) {
            for (highContrast in listOf(false, true)) {
                val colors = ardoiseColors(dark, highContrast, DefaultArdoiseAccent)
                for (color in NoteColor.entries.drop(1)) {
                    val shown = noteColor(color.light, dark, colors.surface)
                    for (shade in listOf(1f, 0.5f)) {
                        val background = inactiveTabColor(shown, colors, shade)
                        val contrast = contrast(colors.ink, background)
                        assertTrue(
                            "$color, dark $dark, high contrast $highContrast, shade $shade: $contrast",
                            contrast >= 4.5,
                        )
                    }
                }
            }
        }
    }

    private fun contrast(a: Color, b: Color): Double {
        val x = a.luminance() + 0.05
        val y = b.luminance() + 0.05
        return (maxOf(x, y) / minOf(x, y)).toDouble()
    }

    private companion object {
        const val TAB_INSET = 6
    }
}
