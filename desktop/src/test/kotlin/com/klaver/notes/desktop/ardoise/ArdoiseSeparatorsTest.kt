package com.klaver.notes.desktop.ardoise

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import org.junit.Test

/**
 * The separators of Ardoise reported from Commons (`c628f3c51`, "Ardoise separators", Q14 of 21e in
 * `archive/document-scanning`): the line under the top bar shows once the content scrolls under it,
 * as `TopAppBarScrollLine` of Commons (the menus and the lines of the groups: images of
 * `ArdoiseGallery_*`).
 */
@OptIn(ExperimentalTestApi::class, ExperimentalMaterial3Api::class)
class ArdoiseSeparatorsTest {
    @Test
    fun theLineUnderTheTopBarShowsOnceTheContentScrollsUnderIt() = runDesktopComposeUiTest {
        setContent {
            ArdoiseTheme(darkTheme = false) {
                // As the settings and the devices of the PC
                val scroll = rememberScrollState()
                Column(Modifier.size(400.dp, 300.dp)) {
                    ArdoiseTopAppBar("Réglages", scrolled = scroll.canScrollBackward)
                    Column(Modifier.weight(1f).verticalScroll(scroll)) {
                        repeat(LINES) { Text("Ligne $it") }
                    }
                }
            }
        }
        onNodeWithTag(TOP_BAR_LINE_TAG).assert(lineShown(false))
        onNodeWithText("Ligne ${LINES - 1}").performScrollTo()
        waitForIdle()
        onNodeWithTag(TOP_BAR_LINE_TAG).assert(lineShown(true))
        onNodeWithText("Ligne 0").performScrollTo()
        waitForIdle()
        onNodeWithTag(TOP_BAR_LINE_TAG).assert(lineShown(false))
    }

    /** A bar over a content that doesn't scroll: never a line. */
    @Test
    fun aTopBarWithoutScrollHasNoLine() = runDesktopComposeUiTest {
        setContent { ArdoiseTheme(darkTheme = true) { ArdoiseTopAppBar("Appareils") } }
        onNodeWithTag(TOP_BAR_LINE_TAG).assert(lineShown(false))
    }

    private fun lineShown(shown: Boolean) = SemanticsMatcher.expectValue(TopBarLineShownKey, shown)

    private companion object {
        const val LINES = 60
    }
}
