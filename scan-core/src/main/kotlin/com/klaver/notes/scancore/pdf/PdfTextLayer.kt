/*
 * Copyright 2025-2026 The FairScan authors
 *
 * This program is free software: you can redistribute it and/or modify it
 * under the terms of the GNU General Public License as published by the Free
 * Software Foundation, either version 3 of the License, or (at your option)
 * any later version.
 * This program is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or
 * FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License for
 * more details.
 * You should have received a copy of the GNU General Public License along with
 * this program. If not, see <https://www.gnu.org/licenses/>.
 */
package com.klaver.notes.scancore.pdf

// Adapted by Notes from FairScan v2.4.0 (commit 1f0fce5): `OcrDocument` of
// `app/…/platform/AndroidPdfWriter.kt` (itself adapted from `pdfrenderer.cpp` of Tesseract, see
// https://github.com/tesseract-ocr/tesseract/blob/main/src/api/pdfrenderer.cpp): the text layer
// as the operators of a content stream and the font it is written with, without PDFBox (the writer
// of each app puts them in its document); the text without places (D25) is added by Notes.

import java.util.Locale
import org.fairscan.imageprocessing.OcrTextBox

/**
 * The invisible text over the image of a page (rendering mode 3: neither filled nor stroked), in
 * [GlyphLessFont] named `/F1` in the resources of the page: what makes a scanned page searchable
 * and its text selectable.
 */
object PdfTextLayer {

    /** The name of the font in the resources of a page. */
    const val FONT_NAME = "F1"

    /**
     * Each word at the place it was read: [words] are boxes on an image of [imageWidth] ×
     * [imageHeight] pixels (the image the text was read on, maybe smaller than the file), the page
     * is [page]. Empty if there is no word.
     */
    fun placed(
        words: List<OcrTextBox>,
        imageWidth: Int,
        imageHeight: Int,
        page: PdfPageSize,
    ): String {
        if (words.isEmpty() || imageWidth <= 0 || imageHeight <= 0) return ""
        val scaleX = page.width / imageWidth
        val scaleY = page.height / imageHeight
        val sb = StringBuilder()
        for (textBox in words) {
            if (textBox.text.isEmpty()) continue
            val x = textBox.box.left * scaleX
            val wordWidth = textBox.box.width * scaleX
            val lineHeight = if (textBox.lineHeight > 0) textBox.lineHeight else textBox.box.height
            val lineBottom = if (textBox.lineHeight > 0) textBox.lineBottom else textBox.box.bottom
            val fontSize = lineHeight * scaleY * 0.8f
            if (fontSize <= 0f) continue
            val baselineY = page.height - (lineBottom * scaleY) + fontSize * 0.2f
            sb.appendWord(textBox.text, x, baselineY, fontSize, wordWidth)
        }
        return sb.toString()
    }

    /**
     * [text] without places, line after line from the top of the page down, each line across the
     * width of the page: for a page whose text was read on another image (worked again since, D25).
     * The PDF can still be searched; the selection is not on the words. Empty if [text] is blank.
     */
    fun unplaced(text: String, page: PdfPageSize): String {
        val lines = text.lines().map { it.trim() }
        if (lines.all { it.isEmpty() }) return ""
        val margin = minOf(page.width, page.height) * 0.05f
        val lineHeight = minOf((page.height - 2 * margin) / lines.size, MAX_UNPLACED_LINE_HEIGHT)
        val fontSize = lineHeight * 0.8f
        val sb = StringBuilder()
        for ((index, line) in lines.withIndex()) {
            if (line.isEmpty()) continue
            val baselineY = page.height - margin - (index + 1) * lineHeight + fontSize * 0.2f
            sb.appendWord(line, margin, baselineY, fontSize, page.width - 2 * margin)
        }
        return sb.toString()
    }

    private fun StringBuilder.appendWord(
        text: String,
        x: Float,
        baselineY: Float,
        fontSize: Float,
        width: Float,
    ) {
        // nominal width: fontSize / kCharWidth (Tesseract convention)
        val nominalWidth = text.codePointCount(0, text.length) * fontSize / 2f
        val hScale = if (nominalWidth > 0f && width > 0f) (width / nominalWidth) * 100f else 100f
        val utf16hex = buildString {
            text.codePoints().forEach { cp -> append(codepointToUtf16beHex(cp)) }
        }
        append("BT\n")
        append(String.format(Locale.US, "/%s %.3f Tf\n", FONT_NAME, fontSize))
        append(String.format(Locale.US, "%.3f Tz\n", hScale))
        append("3 Tr\n")
        append(String.format(Locale.US, "%.3f %.3f Td\n", x, baselineY))
        append("<${utf16hex}0020> Tj\n")
        append("ET\n")
    }

    private fun codepointToUtf16beHex(cp: Int): String {
        return if (cp < 0x10000) {
            "%04X".format(cp)
        } else {
            val a = cp - 0x10000
            val high = (a shr 10) + 0xD800
            val low = (a and 0x3FF) + 0xDC00
            "%04X%04X".format(high, low)
        }
    }

    /** At most a line of 14 points for a text without places, as a page of a letter. */
    private const val MAX_UNPLACED_LINE_HEIGHT = 14f
}

/**
 * The font of the text layer: the glyphless font of Tesseract (one empty glyph, every character
 * maps to it, `TesseractGlyphLessFont.ttf`, as FairScan), a CID font of encoding `Identity-H` whose
 * codes are the UTF-16 of the text.
 */
object GlyphLessFont {

    /** The name of the font in the PDF. */
    const val NAME = "GlyphLessFont"

    /** The TrueType font. */
    val bytes: ByteArray by lazy {
        checkNotNull(GlyphLessFont::class.java.getResourceAsStream("TesseractGlyphLessFont.ttf")) {
                "TesseractGlyphLessFont.ttf is missing"
            }
            .use { it.readBytes() }
    }

    /** Every code to the glyph 1 (`CIDToGIDMap`). */
    val cidToGidMap: ByteArray by lazy {
        ByteArray(65536 * 2) { i -> if (i % 2 == 0) 0x00.toByte() else 0x01.toByte() }
    }

    /** Each code to the same UTF-16 code (`ToUnicode`). */
    val toUnicodeCMap: String = buildString {
        append("/CIDInit /ProcSet findresource begin\n")
        append("12 dict begin\n")
        append("begincmap\n")
        append("/CIDSystemInfo << /Registry (Adobe) /Ordering (UCS) /Supplement 0 >> def\n")
        append("/CMapName /Adobe-Identify-UCS def\n")
        append("/CMapType 2 def\n")
        append("1 begincodespacerange\n")
        append("<0000> <FFFF>\n")
        append("endcodespacerange\n")
        append("1 beginbfrange\n")
        append("<0000> <FFFF> <0000>\n")
        append("endbfrange\n")
        append("endcmap\n")
        append("CMapName currentdict /CMap defineresource pop\n")
        append("end\nend\n")
    }
}
