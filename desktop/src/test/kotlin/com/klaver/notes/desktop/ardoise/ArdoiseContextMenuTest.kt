package com.klaver.notes.desktop.ardoise

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.NativeClipboard
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import io.github.takahirom.roborazzi.captureRoboImage
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/**
 * The menu of a right click in a text (cut, copy, paste, select all): the menu of the design, in
 * the language of the app, and not the bare grey menu of Compose (always in English).
 */
@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
class ArdoiseContextMenuTest {
    private lateinit var defaultLocale: Locale

    @Before
    fun setLocale() {
        defaultLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
    }

    @After fun restoreLocale() = Locale.setDefault(defaultLocale)

    @Test
    fun rightClickInATextOpensTheMenuOfArdoiseAndPastes() = runDesktopComposeUiTest {
        val clipboard = AwtFakeClipboard(" collé")
        val state = TextFieldState("Bonjour", initialSelection = TextRange(7))
        setContent { Field(state, clipboard, darkTheme = false) }

        onNodeWithTag(FIELD).performMouseInput { rightClick(Offset(width - 4f, centerY)) }
        waitForIdle()
        onAllNodesWithTag(ARDOISE_CONTEXT_MENU_TAG).assertCountEquals(1)

        onNodeWithText("Coller").performClick()
        waitForIdle()
        assertEquals("Bonjour collé", state.text.toString())
        onAllNodesWithTag(ARDOISE_CONTEXT_MENU_TAG).assertCountEquals(0)
    }

    @Test fun light() = capture(darkTheme = false)

    @Test fun dark() = capture(darkTheme = true)

    /** The four items (a selected word, something to paste), the mouse over "Copier". */
    private fun capture(darkTheme: Boolean) =
        runDesktopComposeUiTest(width = 360, height = 300) {
            val clipboard = AwtFakeClipboard("collé")
            val state = TextFieldState("Bonjour", initialSelection = TextRange(0, 7))
            setContent { Field(state, clipboard, darkTheme) }
            onNodeWithTag(FIELD).performMouseInput { rightClick(Offset(20f, centerY)) }
            waitForIdle()
            onNodeWithText("Copier").performMouseInput { moveTo(center) }
            waitForIdle()
            val theme = if (darkTheme) "dark" else "light"
            onNodeWithTag(ROOT).captureRoboImage("ArdoiseContextMenu_$theme.png")
        }

    @androidx.compose.runtime.Composable
    private fun Field(state: TextFieldState, clipboard: AwtFakeClipboard, darkTheme: Boolean) {
        ArdoiseTheme(darkTheme = darkTheme) {
            CompositionLocalProvider(LocalClipboard provides remember { clipboard }) {
                Box(
                    Modifier.testTag(ROOT)
                        .size(360.dp, 300.dp)
                        .background(ArdoiseTheme.colors.bg)
                        .padding(ArdoiseDimens.space6)
                ) {
                    BasicTextField(
                        state = state,
                        textStyle =
                            ArdoiseTheme.textStyles.body.copy(color = ArdoiseTheme.colors.ink),
                        cursorBrush = SolidColor(ArdoiseTheme.colors.accent),
                        modifier = Modifier.testTag(FIELD).width(200.dp),
                    )
                }
            }
        }
    }

    /**
     * A clipboard of its own (never the one of the session), with the AWT clipboard that the text
     * fields of Compose read to know whether something can be pasted.
     */
    private class AwtFakeClipboard(text: String) : Clipboard {
        private val awt =
            java.awt.datatransfer.Clipboard("test").apply {
                setContents(StringSelection(text), null)
            }

        override val nativeClipboard: NativeClipboard
            get() = awt

        override suspend fun getClipEntry(): ClipEntry? =
            awt.getContents(null)?.let { ClipEntry(it) }

        override suspend fun setClipEntry(clipEntry: ClipEntry?) {
            awt.setContents(
                clipEntry?.nativeClipEntry as? java.awt.datatransfer.Transferable
                    ?: StringSelection(""),
                null,
            )
        }

        val text: String?
            get() = awt.getContents(null)?.getTransferData(DataFlavor.stringFlavor) as? String
    }

    private companion object {
        const val ROOT = "root"
        const val FIELD = "field"
    }
}
