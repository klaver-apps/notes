package com.klaver.notes.scancore.pdf

import org.assertj.core.api.Assertions.assertThat
import org.fairscan.imageprocessing.ImageRect
import org.fairscan.imageprocessing.OcrTextBox
import org.junit.Test

/**
 * The text layer of a page of the PDF of a document (sous-étape 14): the words where the phone read
 * them, or the text without places (D25). Searched and placed in a real PDF by the tests of the
 * writer (`DocumentPdfWriterContract`).
 */
class PdfTextLayerTest {

    private val page = PdfPageSize(600f, 800f)

    @Test
    fun eachWordIsWrittenInvisibleAtItsPlaceInUtf16() {
        val words =
            listOf(
                OcrTextBox("Été", ImageRect(100, 200, 160, 230), lineHeight = 40, lineBottom = 235),
                OcrTextBox("😀", ImageRect(300, 200, 330, 230), 0, 0),
            )
        val operators = PdfTextLayer.placed(words, 1200, 1600, page)
        assertThat(operators.lines())
            .containsSubsequence(
                "BT",
                "/F1 16.000 Tf",
                "3 Tr",
                // Left side 100 / 2, baseline from the bottom: 800 - 235 / 2 + 16 × 0.2
                "50.000 685.700 Td",
                "<00C9007400E90020> Tj",
                "ET",
            )
        // A word without its line: its own box; a character beyond 16 bits in two codes
        assertThat(operators).contains("<D83DDE000020> Tj")
        assertThat(operators).contains("150.000 687.400 Td")
    }

    @Test
    fun withoutWordsOrImageThereIsNoLayer() {
        val word = OcrTextBox("a", ImageRect(0, 0, 1, 1), 1, 1)
        assertThat(PdfTextLayer.placed(emptyList(), 100, 100, page)).isEmpty()
        assertThat(PdfTextLayer.placed(listOf(word), 0, 100, page)).isEmpty()
        assertThat(PdfTextLayer.unplaced(" \n\n ", page)).isEmpty()
    }

    @Test
    fun aTextWithoutPlacesGoesLineAfterLineFromTheTopAcrossThePage() {
        val operators = PdfTextLayer.unplaced("Quittance\n\nMandragore", page)
        // Margin: 5 % of the smaller side; lines of 14 points at most, the empty one kept
        assertThat(operators)
            .contains("30.000 758.240 Td", "<005100750069007400740061006E006300650020> Tj")
        assertThat(operators).contains("30.000 730.240 Td")
        assertThat(operators.split("BT").size - 1).isEqualTo(2)
    }

    @Test
    fun theFontMapsEveryCodeToItsOnlyGlyph() {
        assertThat(GlyphLessFont.bytes.size).isEqualTo(572)
        assertThat(GlyphLessFont.cidToGidMap.size).isEqualTo(131072)
        assertThat(GlyphLessFont.cidToGidMap.take(4)).containsExactly(0, 1, 0, 1)
        assertThat(GlyphLessFont.toUnicodeCMap).contains("<0000> <FFFF> <0000>")
    }
}
