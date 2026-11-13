package com.klaver.notes.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.Popup
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Sous-étape 24b : le contenu agrandi par [UiScale] l'est partout, dialogues et menus (fenêtres
 * surgissantes de Compose) compris, et pas deux fois.
 */
@OptIn(ExperimentalTestApi::class)
class UiScaleTest {
    private fun widthOf(tag: String, factor: Float): Int {
        var width = 0
        runDesktopComposeUiTest(width = 600, height = 400) {
            setContent {
                UiScale(factor) {
                    Box(Modifier.size(100.dp).testTag("window"))
                    Dialog(onDismissRequest = {}) { Box(Modifier.size(100.dp).testTag("dialog")) }
                    Popup { Box(Modifier.size(100.dp).testTag("popup")) }
                }
            }
            waitForIdle()
            width = onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().size.width
        }
        return width
    }

    @Test
    fun theWindowTheDialogsAndThePopupsAreEnlarged() {
        for (tag in listOf("window", "dialog", "popup")) {
            assertEquals(tag, 100, widthOf(tag, 1f))
            assertEquals(tag, 150, widthOf(tag, 1.5f))
        }
    }
}
