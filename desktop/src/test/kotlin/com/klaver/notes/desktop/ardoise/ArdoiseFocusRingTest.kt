package com.klaver.notes.desktop.ardoise

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * L'anneau de focus ne s'affiche qu'après une navigation au clavier (principe de `:focus-visible`
 * du web), jamais après un clic de souris, et pareil pour tous les éléments qui ont l'anneau.
 */
@OptIn(ExperimentalTestApi::class)
class ArdoiseFocusRingTest {
    private fun SemanticsNodeInteraction.ringShown() =
        fetchSemanticsNode().config.getOrNull(FocusRingShownKey)

    private fun ComposeUiTest.content() = setContent {
        ArdoiseTheme(darkTheme = false) {
            Column {
                ArdoiseNavRow(
                    "Notes",
                    ArdoiseIcons.StickyNote2,
                    {},
                    modifier = Modifier.testTag("row"),
                )
                ArdoiseIconButton(
                    ArdoiseIcons.Close,
                    "Fermer",
                    {},
                    modifier = Modifier.testTag("icon"),
                )
                ArdoiseTab(
                    "Mémo",
                    ArdoiseIcons.StickyNote2,
                    selected = false,
                    onSelect = {},
                    onClose = {},
                    closeLabel = "Fermer Mémo",
                    modifier = Modifier.testTag("tab"),
                )
            }
        }
    }

    @Test
    fun noRingAfterAMouseClickOnAnyElement() = runDesktopComposeUiTest {
        content()
        for (tag in listOf("row", "icon", "tab")) {
            onNodeWithTag(tag).performMouseInput { click() }
            waitForIdle()
            assertEquals("après un clic sur $tag", false, onNodeWithTag(tag).ringShown())
        }
    }

    @Test
    fun ringAfterTabAndWhileTheKeyboardIsUsed() = runDesktopComposeUiTest {
        content()
        onNodeWithTag("row").performMouseInput { click() }
        waitForIdle()
        assertEquals(false, onNodeWithTag("row").ringShown())
        // Tab : le focus passe à l'élément suivant, et l'anneau s'y affiche
        onNodeWithTag("row").performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        assertEquals(true, onNodeWithTag("icon").ringShown())
        assertEquals(false, onNodeWithTag("row").ringShown())
    }

    @Test
    fun aClickAfterTabHidesTheRingAgain() = runDesktopComposeUiTest {
        content()
        onNodeWithTag("row").performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        onNodeWithTag("icon").performMouseInput { click() }
        waitForIdle()
        assertEquals(false, onNodeWithTag("icon").ringShown())
    }
}
