package com.klaver.notes.desktop.ardoise

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.always_show_search_bar_hint
import com.klaver.notes.desktop.resources.field_optional
import com.klaver.notes.desktop.resources.notes_selected
import com.klaver.notes.desktop.resources.undo
import java.util.Locale
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class ArdoiseThemeTest {
    private lateinit var defaultLocale: Locale

    @Before
    fun setLocale() {
        defaultLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
    }

    @After fun restoreLocale() = Locale.setDefault(defaultLocale)

    @Test
    fun colorsFollowThemeContrastAndAccent() {
        val light =
            ardoiseColors(isDark = false, isHighContrast = false, accent = ArdoiseAccent.Mint)
        val dark = ardoiseColors(isDark = true, isHighContrast = false, accent = ArdoiseAccent.Mint)
        val lightHc =
            ardoiseColors(isDark = false, isHighContrast = true, accent = ArdoiseAccent.Mint)
        val ocean =
            ardoiseColors(isDark = false, isHighContrast = false, accent = ArdoiseAccent.Ocean)
        assertNotEquals(light.bg, dark.bg)
        assertNotEquals(light.ink, lightHc.ink)
        assertNotEquals(light.accent, ocean.accent)
        assertEquals(light.bg, ocean.bg)
        assertEquals(ArdoiseAccent.Ocean.roles(false, false).accent, ocean.accent)
        // Alias : mêmes couleurs que leur cible
        assertEquals(light.inkSecondary, light.placeholder)
        assertEquals(light.accent, light.link)
        assertEquals(light.accentSoft, light.selection)
        // Le jeton surface-edge n'est visible qu'en contraste élevé
        assertEquals(0f, light.surfaceEdge.alpha)
        assertEquals(1f, lightHc.surfaceEdge.alpha)
    }

    @Test
    fun themeExposesTokensToMaterial() = runDesktopComposeUiTest {
        var primary = Color.Unspecified
        var background = Color.Unspecified
        var colors: ArdoiseColors? = null
        setContent {
            ArdoiseTheme(darkTheme = true, accent = ArdoiseAccent.Coral) {
                primary = MaterialTheme.colorScheme.primary
                background = MaterialTheme.colorScheme.background
                colors = ArdoiseTheme.colors
            }
        }
        waitForIdle()
        assertTrue(colors!!.isDark)
        assertEquals(
            ArdoiseAccent.Coral.roles(isDark = true, isHighContrast = false).accent,
            primary,
        )
        assertEquals(colors!!.bg, background)
    }

    @Test
    fun stringsComeTranslatedWithAndroidEscapesResolved() = runDesktopComposeUiTest {
        setContent {
            ArdoiseTheme(darkTheme = false) {
                androidx.compose.foundation.layout.Column {
                    // Chaîne de Commons dont Notes se sert
                    Text(stringResource(Res.string.undo))
                    // %s non numéroté de Commons, numéroté par le générateur
                    Text(stringResource(Res.string.field_optional, "Titre"))
                    // Pluriel de Notes
                    Text(pluralStringResource(Res.plurals.notes_selected, 3, 3))
                    // Apostrophe échappée (\') dans le fichier Android
                    Text(stringResource(Res.string.always_show_search_bar_hint))
                }
            }
        }
        onNodeWithText("Annuler").assertExists()
        onNodeWithText("Titre (facultatif)").assertExists()
        onNodeWithText("3 sélectionnées").assertExists()
        onNodeWithText("au lieu d'utiliser", substring = true).assertExists()
    }

    @Test
    fun englishIsTheDefault() {
        Locale.setDefault(Locale.ENGLISH)
        runDesktopComposeUiTest {
            setContent { ArdoiseTheme(darkTheme = false) { Text(stringResource(Res.string.undo)) } }
            onNodeWithText("Undo").assertExists()
        }
    }

    @Test
    fun switchRowTogglesWithTheWholeRow() = runDesktopComposeUiTest {
        var checked = false
        setContent {
            ArdoiseTheme(darkTheme = false) {
                val state = remember { androidx.compose.runtime.mutableStateOf(false) }
                ArdoiseSwitchRow(
                    "Sauvegarde",
                    state.value,
                    {
                        state.value = it
                        checked = it
                    },
                )
            }
        }
        onNodeWithText("Sauvegarde").assertIsOff().performClick()
        onNodeWithText("Sauvegarde").assertIsOn()
        assertTrue(checked)
    }

    @Test
    fun undoSnackbarCallsUndo() = runDesktopComposeUiTest {
        var undone = false
        setContent {
            ArdoiseTheme(darkTheme = false) {
                val state = remember { SnackbarHostState() }
                ArdoiseSnackbarHost(state)
                LaunchedEffect(Unit) {
                    state.showUndoSnackbar("Note supprimée", onUndo = { undone = true })
                }
            }
        }
        waitUntil {
            onAllNodes(androidx.compose.ui.test.hasText("Annuler"))
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        onNodeWithText("Note supprimée").assertExists()
        onNodeWithText("Annuler").performClick()
        waitForIdle()
        assertTrue(undone)
    }
}
