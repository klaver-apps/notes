package com.klaver.notes.desktop.editor.document

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import kotlin.math.max
import org.junit.Assert.assertTrue

// What the tests of the gaps to the maquette (21d) read on the images of the nodes.

/** The colour most of the pixels of [node] have (the background of a badge). */
internal fun mainColor(node: SemanticsNodeInteraction): Color =
    node.captureToImage().toPixelMap().let { pixels ->
        (0 until pixels.height)
            .flatMap { y -> (0 until pixels.width).map { x -> pixels[x, y] } }
            .groupingBy { it }
            .eachCount()
            .maxBy { it.value }
            .key
    }

/** A badge red (`#b3261e` of the design) with white words, whatever the theme. */
internal fun assertRedWithWhite(node: SemanticsNodeInteraction) {
    val background = mainColor(node)
    assertTrue(
        "badge $background not red",
        background.red > 0.6f && background.green < 0.3f && background.blue < 0.3f,
    )
    val pixels = node.captureToImage().toPixelMap()
    var lightest = 0f
    for (y in 0 until pixels.height) for (x in 0 until pixels.width) {
        lightest = max(lightest, pixels[x, y].luminance())
    }
    assertTrue("words of the badge not white: $lightest", lightest > 0.85f)
}

/** The text of [node]'s layout, for its size. */
internal fun SemanticsNodeInteraction.layout(): TextLayoutResult {
    val results = mutableListOf<TextLayoutResult>()
    performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
    return results.single()
}
