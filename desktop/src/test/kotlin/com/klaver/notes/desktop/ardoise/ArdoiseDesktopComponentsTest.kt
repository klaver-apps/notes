package com.klaver.notes.desktop.ardoise

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.clear_search
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Comportement des composants du PC (menu à gauche, onglets, barre d'outils, étiquettes) : clics,
 * états annoncés, défilement de la barre d'onglets. Leur rendu est dans les images de la galerie
 * (`ArdoiseGalleryScreenshotTest`).
 */
@OptIn(ExperimentalTestApi::class)
class ArdoiseDesktopComponentsTest {
    private fun SemanticsNodeInteraction.isSelectedState() =
        fetchSemanticsNode().config.getOrNull(SemanticsProperties.Selected)

    @Test
    fun navRowClicksAndAnnouncesSelection() = runDesktopComposeUiTest {
        var clicks = 0
        setContent {
            ArdoiseTheme(darkTheme = false) {
                ArdoiseNavRow(
                    "Notes",
                    ArdoiseIcons.StickyNote2,
                    { clicks++ },
                    selected = true,
                    count = "12",
                )
                ArdoiseNavRow(
                    "Listes",
                    ArdoiseIcons.Checklist,
                    { clicks += 10 },
                    modifier = Modifier.testTag("other"),
                )
            }
        }
        onNodeWithTag("other").assertIsNotSelected().performClick()
        assertEquals(10, clicks)
        // Texte et compteur forment un seul élément, annoncé comme sélectionné
        onNodeWithText("Notes").assertIsSelected()
        onNodeWithText("12").assertIsSelected()
    }

    @Test
    fun navRowHeightFollowsTheToken() = runDesktopComposeUiTest {
        setContent {
            ArdoiseTheme(darkTheme = false) {
                ArdoiseNavRow(
                    "Notes",
                    ArdoiseIcons.StickyNote2,
                    {},
                    modifier = Modifier.testTag("row"),
                )
            }
        }
        assertEquals(ArdoiseDimens.navRowHeight, onNodeWithTag("row").getBoundsInRoot().height)
    }

    @Test
    fun tabSelectsAndClosesSeparately() = runDesktopComposeUiTest {
        val log = mutableListOf<String>()
        setContent {
            ArdoiseTheme(darkTheme = false) {
                ArdoiseTabBar {
                    ArdoiseTab(
                        "Courses",
                        ArdoiseIcons.Checklist,
                        selected = true,
                        onSelect = { log += "select 0" },
                        onClose = { log += "close 0" },
                        closeLabel = "Fermer Courses",
                        modifier = Modifier.testTag("tab0"),
                    )
                    ArdoiseTab(
                        "Mémo",
                        ArdoiseIcons.StickyNote2,
                        selected = false,
                        onSelect = { log += "select 1" },
                        onClose = { log += "close 1" },
                        closeLabel = "Fermer Mémo",
                        modifier = Modifier.testTag("tab1"),
                    )
                }
            }
        }
        onNodeWithText("Courses").assertIsSelected()
        onNodeWithText("Mémo").assertIsNotSelected()
        onNodeWithContentDescription("Fermer Mémo").assertHasClickAction().performClick()
        onNodeWithContentDescription("Fermer Courses").performClick()
        assertEquals(listOf("close 1", "close 0"), log)
    }

    @Test
    fun tabTitleIsCutAtItsMaximumWidth() = runDesktopComposeUiTest {
        setContent {
            ArdoiseTheme(darkTheme = false) {
                ArdoiseTab(
                    "Un titre de note beaucoup trop long pour tenir dans un onglet de la barre " +
                        "des onglets, même sur un écran large",
                    ArdoiseIcons.StickyNote2,
                    selected = true,
                    onSelect = {},
                    onClose = {},
                    closeLabel = "Fermer",
                    modifier = Modifier.testTag("tab"),
                )
            }
        }
        val bounds = onNodeWithTag("tab").getBoundsInRoot()
        assertEquals(ArdoiseDimens.tabMaxWidth, bounds.width)
        assertEquals(ArdoiseDimens.tabHeight, bounds.height)
        // Le bouton de fermeture reste visible
        onNodeWithContentDescription("Fermer").assertHasClickAction()
    }

    @Test
    fun inactiveTabIsOneLineLowerButKeepsItsSlot() = runDesktopComposeUiTest {
        setContent {
            ArdoiseTheme(darkTheme = false) {
                ArdoiseTabBar {
                    ArdoiseTab(
                        "A",
                        ArdoiseIcons.StickyNote2,
                        true,
                        {},
                        {},
                        "x",
                        Modifier.testTag("on"),
                    )
                    ArdoiseTab(
                        "B",
                        ArdoiseIcons.StickyNote2,
                        false,
                        {},
                        {},
                        "y",
                        Modifier.testTag("off"),
                    )
                }
            }
        }
        val on = onNodeWithTag("on").getBoundsInRoot()
        val off = onNodeWithTag("off").getBoundsInRoot()
        assertEquals(ArdoiseDimens.tabHeight, on.height)
        // Même emplacement : activer un onglet ne décale rien
        assertEquals(on.bottom, off.bottom)
        assertEquals(on.height, off.height)
    }

    @Test
    fun tabBarScrollsWithTheWheelAndShowsTheActiveTab() = runDesktopComposeUiTest {
        var active by mutableIntStateOf(0)
        setContent {
            ArdoiseTheme(darkTheme = false) {
                ArdoiseTabBar(Modifier.width(300.dp).testTag("bar")) {
                    repeat(8) { index ->
                        ArdoiseTab(
                            "Note $index",
                            ArdoiseIcons.StickyNote2,
                            selected = active == index,
                            onSelect = { active = index },
                            onClose = {},
                            closeLabel = "Fermer $index",
                            modifier = Modifier.testTag("tab$index"),
                        )
                    }
                }
            }
        }
        fun left(tag: String) = onNodeWithTag(tag).fetchSemanticsNode().positionInRoot.x
        val before = left("tab0")
        onNodeWithTag("bar").performMouseInput { scroll(1f) }
        waitForIdle()
        val after = left("tab0")
        assertTrue("la molette fait défiler les onglets ($before -> $after)", after < before)
        // Un onglet activé hors de la vue vient se montrer
        active = 7
        waitForIdle()
        val node = onNodeWithTag("tab7").fetchSemanticsNode()
        val right = node.positionInRoot.x + node.size.width
        assertTrue("l'onglet actif est visible ($right)", right <= 300 * density.density)
    }

    @Test
    fun iconSegmentedSelectsOnlyAnotherSegment() = runDesktopComposeUiTest {
        val selected = mutableListOf<Int>()
        setContent {
            ArdoiseTheme(darkTheme = false) {
                ArdoiseIconSegmented(
                    segments =
                        listOf(
                            ArdoiseIconSegment(ArdoiseIcons.GridView, "Grille"),
                            ArdoiseIconSegment(ArdoiseIcons.ViewAgenda, "Liste"),
                        ),
                    selectedIndex = 0,
                    onSelect = { selected += it },
                    label = "Affichage",
                )
            }
        }
        onNodeWithContentDescription("Grille").performClick()
        assertTrue(selected.isEmpty())
        onNodeWithContentDescription("Liste").performClick()
        assertEquals(listOf(1), selected)
    }

    @Test
    fun toolButtonStatesAndDisabled() = runDesktopComposeUiTest {
        var bold by mutableStateOf(false)
        var redo = 0
        setContent {
            ArdoiseTheme(darkTheme = false) {
                ArdoiseToolbar {
                    ArdoiseToolButton(
                        ArdoiseIcons.FormatBold,
                        "Gras",
                        { bold = !bold },
                        shape = ArdoiseToolButtonShape.Format,
                        selected = bold,
                    )
                    ArdoiseToolButton(ArdoiseIcons.Redo, "Rétablir", { redo++ }, enabled = false)
                    ArdoiseToolButton(ArdoiseIcons.Undo, "Annuler", {})
                }
            }
        }
        onNodeWithContentDescription("Gras").assertIsNotSelected().performClick()
        waitForIdle()
        onNodeWithContentDescription("Gras").assertIsSelected()
        onNodeWithContentDescription("Rétablir").assertIsNotEnabled().performClick()
        assertEquals(0, redo)
        onNodeWithContentDescription("Annuler").assertIsEnabled()
        // Une action simple n'est ni sélectionnée ni désélectionnée
        assertEquals(null, onNodeWithContentDescription("Annuler").isSelectedState())
    }

    @Test
    fun toolbarAndTabBarHaveTheirTokenHeights() = runDesktopComposeUiTest {
        setContent {
            ArdoiseTheme(darkTheme = false) {
                ArdoiseToolbar(Modifier.testTag("toolbar")) {
                    ArdoiseToolButton(ArdoiseIcons.Undo, "Annuler", {})
                    ArdoiseToolbarSeparator()
                }
                ArdoiseTabBar(Modifier.testTag("tabs")) {}
            }
        }
        assertEquals(ArdoiseDimens.toolbarHeight, onNodeWithTag("toolbar").getBoundsInRoot().height)
        assertEquals(ArdoiseDimens.tabBarHeight, onNodeWithTag("tabs").getBoundsInRoot().height)
    }

    @Test
    fun addChipAndMiniButtonClick() = runDesktopComposeUiTest {
        val log = mutableListOf<String>()
        setContent {
            ArdoiseTheme(darkTheme = false) {
                Column {
                    ArdoiseAddChip("Étiquette", { log += "add" })
                    ArdoiseMiniButton(ArdoiseIcons.Add, "Nouvelle étiquette", { log += "mini" })
                    ArdoiseLabelChip("Travail", onClick = { log += "chip" })
                }
            }
        }
        onNodeWithContentDescription("Nouvelle étiquette").performClick()
        onNodeWithText("Étiquette").performClick()
        onNodeWithText("Travail").performClick()
        assertEquals(listOf("mini", "add", "chip"), log)
    }

    /**
     * `.search` : a pill of `controlMd` that types, clears, and keeps its cursor after the text.
     */
    @Test
    fun searchBoxTypesClearsAndHasTheHeightOfItsToken() = runDesktopComposeUiTest {
        var query by mutableStateOf("")
        setContent {
            ArdoiseTheme(darkTheme = false) {
                ArdoiseSearchBox(
                    query,
                    { query = it },
                    "Rechercher",
                    Modifier.testTag("search").width(300.dp),
                )
            }
        }
        onNodeWithText("Rechercher").assertExists()
        assertEquals(ArdoiseDimens.controlMd, onNodeWithTag("search").getBoundsInRoot().height)
        onNodeWithTag("search").performTextInput("jardin")
        assertEquals("jardin", query)
        onNodeWithText("Rechercher").assertDoesNotExist()
        // Set from outside (a search started elsewhere): shown, and the next key goes after it
        query = "plage"
        waitForIdle()
        onNodeWithTag("search").performTextInput("s")
        assertEquals("plages", query)
        onNodeWithContentDescription(runBlocking { getString(Res.string.clear_search) })
            .performClick()
        assertEquals("", query)
    }

    /** `.cap` : the title of a section, in capitals, announced as a heading. */
    @Test
    fun sectionCaptionIsInCapitalsAndAHeading() = runDesktopComposeUiTest {
        setContent {
            ArdoiseTheme(darkTheme = false) {
                ArdoiseSectionCaption("Autres · par titre", icon = ArdoiseIcons.Keep)
            }
        }
        onNode(isHeading()).assertExists()
        onNodeWithText("AUTRES · PAR TITRE").assertExists()
    }

    /** `.pill` : the text struck through (a past reminder) and the icon after it (a repetition). */
    @Test
    fun pillStrikesItsTextThroughAndHasAnIconAfterIt() = runDesktopComposeUiTest {
        setContent {
            ArdoiseTheme(darkTheme = false) {
                Column {
                    ArdoisePill("0:12", icon = ArdoiseIcons.PlayArrowFill)
                    ArdoisePill(
                        "12 nov. 10:00",
                        icon = ArdoiseIcons.Notifications,
                        trailingIcon = ArdoiseIcons.Repeat,
                        strikethrough = true,
                        modifier = Modifier.testTag("struck"),
                    )
                }
            }
        }
        val decoration =
            onNodeWithText("12 nov. 10:00")
                .fetchSemanticsNode()
                .config
                .getOrNull(SemanticsActions.GetTextLayoutResult)
                ?.action
                ?.let { read ->
                    val result = mutableListOf<TextLayoutResult>()
                    read(result)
                    result.firstOrNull()?.layoutInput?.style?.textDecoration
                }
        assertEquals(TextDecoration.LineThrough, decoration)
        assertEquals(ArdoiseDimens.controlXs, onNodeWithTag("struck").getBoundsInRoot().height)
    }
}
