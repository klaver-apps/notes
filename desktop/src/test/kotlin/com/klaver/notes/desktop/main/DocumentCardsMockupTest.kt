package com.klaver.notes.desktop.main

import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.klaver.notes.desktop.editor.document.assertRedWithWhite
import com.klaver.notes.desktop.editor.document.layout
import com.klaver.notes.desktop.editor.document.mainColor
import com.klaver.notes.desktop.settings.DOCUMENT_QUALITY_TAG
import com.klaver.notes.shared.model.NoteType
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The cards and the rows of the documents and their settings against the design
 * (`design/maquette.html`, P1, P5 C): the gaps of the PC found by 21d (`21d-ecarts-pc.md`, MP4,
 * MP5, MP6, MP22), each one with the value of the design it asks for.
 */
@OptIn(ExperimentalTestApi::class)
class DocumentCardsMockupTest {
    private lateinit var defaultLocale: Locale
    private lateinit var data: MainTestData

    private val lease = MainTestData.id("Bail de l'appartement")
    private val insurance = MainTestData.id("Contrat d'assurance")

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

    private fun documents(
        dark: Boolean,
        view: NotesView = NotesView.GRID,
        then: ComposeUiTest.(MainModel) -> Unit,
    ) =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model =
                showMainWindow(
                    data,
                    darkTheme = dark,
                    setUp = {
                        it.showType(NoteType.DOCUMENT)
                        it.setView(view)
                    },
                )
            awaitCard(lease)
            awaitCard(insurance)
            waitForIdle()
            then(model)
        }

    /** MP4: the number of pages on a dark badge (`.cnt`, black at 64 %), in the light theme too. */
    @Test
    fun theNumberOfPagesIsOnADarkBadge() =
        documents(dark = false) {
            val badge = onAllNodesWithTag(DOCUMENT_PAGE_COUNT_TAG, useUnmergedTree = true)[0]
            val background = mainColor(badge)
            assertTrue("badge $background too light", background.luminance() < 0.2f)
        }

    /** MP5: "PDF" red with white words in the dark theme too (`.pdfb`, `#b3261e`). */
    @Test
    fun thePdfBadgeOfTheCardIsRedInTheDarkTheme() =
        documents(dark = true) {
            assertRedWithWhite(onNodeWithTag(DOCUMENT_PDF_BADGE_TAG, useUnmergedTree = true))
        }

    /** MP6: in a row, "PDF" is a grey tag, the text small and grey (`.crow`). */
    @Test
    fun theRowSaysPdfInAGreyTagUnderASmallText() {
        for (dark in listOf(false, true)) {
            documents(dark, NotesView.LIST) {
                val tag = mainColor(onNodeWithTag(DOCUMENT_PDF_BADGE_TAG, useUnmergedTree = true))
                val saturation =
                    max(tag.red, max(tag.green, tag.blue)) - min(tag.red, min(tag.green, tag.blue))
                assertTrue("tag « PDF » $tag in a colour (dark = $dark)", saturation < 0.1f)
                val text =
                    onNode(
                        hasTestTag(DOCUMENT_TEXT_TAG) and
                            hasAnyAncestor(hasTestTag(NOTE_CARD_TAG + insurance)),
                        useUnmergedTree = true,
                    )
                val size = text.layout().layoutInput.style.fontSize
                assertTrue("text of the row at $size", size.value <= 13f)
            }
        }
    }

    /**
     * 21c P4: in a row of the light theme, the white page of a PDF stands out from the white card
     * with the hairline of the design around it (`.pg`, a line of 1 px).
     */
    @Test
    fun theWhitePageOfARowHasAnEdgeInTheLightTheme() =
        documents(dark = false, NotesView.LIST) {
            val inRow = hasAnyAncestor(hasTestTag(NOTE_CARD_TAG + insurance))
            waitUntil(timeoutMillis = TIMEOUT) {
                onAllNodes(
                        hasTestTag(CARD_IMAGE_TAG) and
                            hasAnyAncestor(hasTestTag(DOCUMENT_PAGE_TAG) and inRow),
                        useUnmergedTree = true,
                    )
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            waitForIdle()
            val card =
                onNodeWithTag(NOTE_CARD_TAG + insurance, useUnmergedTree = true)
                    .captureToImage()
                    .toPixelMap()
            // The top of the row, above its page: the card itself
            val surface = card[card.width / 2, 2]
            val page =
                onNode(hasTestTag(DOCUMENT_PAGE_TAG) and inRow, useUnmergedTree = true)
                    .captureToImage()
                    .toPixelMap()
            val (w, h) = page.width to page.height
            // The middle of each side of the page (its corners are rounded)
            val edges =
                mapOf(
                    "left" to page[0, h / 2],
                    "right" to page[w - 1, h / 2],
                    "top" to page[w / 2, 0],
                    "bottom" to page[w / 2, h - 1],
                )
            for ((side, color) in edges) {
                val gap =
                    max(
                        abs(color.red - surface.red),
                        max(abs(color.green - surface.green), abs(color.blue - surface.blue)),
                    )
                assertTrue("$side edge $color as the card $surface", gap > 0.05f)
            }
        }

    /** MP22: the default quality of the settings on the line of its title, at its right. */
    @Test
    fun theDefaultQualityIsAtTheRightOfItsTitle() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            onNodeWithTag(NavigationTags.SETTINGS).performClick()
            waitUntil(timeoutMillis = TIMEOUT) { model.screen.value == Screen.Settings }
            onNodeWithTag(DOCUMENT_QUALITY_TAG).performScrollTo()
            waitForIdle()
            val title = onNodeWithText("Qualité d’export par défaut").getBoundsInRoot()
            val segments = onNodeWithTag(DOCUMENT_QUALITY_TAG).getBoundsInRoot()
            assertTrue("$segments not beside $title", segments.top < title.bottom)
            assertTrue("$segments not at the right of $title", segments.left > title.right)
            assertTrue("$segments as wide as the row", segments.right - segments.left <= 400.dp)
        }
}
