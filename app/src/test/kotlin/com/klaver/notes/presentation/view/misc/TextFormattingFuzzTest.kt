package com.klaver.notes.presentation.view.misc

import android.graphics.Typeface
import android.text.style.CharacterStyle
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.text.style.URLSpan
import android.view.ContextThemeWrapper
import com.klaver.notes.R
import com.klaver.notes.presentation.createBoldSpan
import com.klaver.notes.presentation.view.misc.StylableEditTextWithHistory.TextStyleType
import com.klaver.notes.test.context
import com.klaver.notes.utils.changehistory.ChangeHistory
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Fuzzing of the formatting of a text note in its editor ([StylableEditTextWithHistory]): bold,
 * italic, monospace and strikethrough applied to random selections, then taken off random
 * selections ("Aa" panel: a style applied is taken off the selection, "Clear formatting"). Compared
 * character by character with the styles expected: only the selection changes.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36])
class TextFormattingFuzzTest {

    private val styles =
        listOf(
            TextStyleType.BOLD,
            TextStyleType.ITALIC,
            TextStyleType.MONOSPACE,
            TextStyleType.STRIKETHROUGH,
        )

    private fun span(type: TextStyleType): CharacterStyle =
        when (type) {
            TextStyleType.BOLD -> createBoldSpan()
            TextStyleType.ITALIC -> StyleSpan(Typeface.ITALIC)
            TextStyleType.MONOSPACE -> TypefaceSpan("monospace")
            TextStyleType.STRIKETHROUGH -> StrikethroughSpan()
            TextStyleType.LINK -> error("no link")
        }

    /** One view for all the cases: a view per case keeps too much memory over the fuzz. */
    private val view by lazy {
        StylableEditTextWithHistory(
            ContextThemeWrapper(context, R.style.AppTheme),
            Robolectric.buildAttributeSet().build(),
        )
    }

    private fun editText(text: String) = view.apply {
        setText(text)
        initHistory(ChangeHistory()) {}
    }

    /** The styles of each character, as shown. */
    private fun StylableEditTextWithHistory.shown(): List<Set<TextStyleType>> =
        (0 until text!!.length).map { index ->
            styles.filter { type -> getSpans(index, index + 1, type).isNotEmpty() }.toSet()
        }

    private fun List<Set<TextStyleType>>.describe(text: String) =
        text.indices.joinToString("") { index ->
            val set = this[index]
            if (set.isEmpty()) text[index].toString()
            else "${text[index]}[" + set.joinToString("") { it.name.take(1) } + "]"
        }

    // BUG-5-08

    @Test
    fun `taking bold off the middle of a bold text keeps it before and after`() {
        val editText = editText("Bonjour le monde")
        editText.applySpan(createBoldSpan(), 0, 16)

        editText.setSelection(8, 10)
        editText.clearFormatting(type = TextStyleType.BOLD)

        val expected =
            (0 until 16).map { if (it in 8 until 10) setOf() else setOf(TextStyleType.BOLD) }
        assertEquals(
            expected.describe("Bonjour le monde"),
            editText.shown().describe("Bonjour le monde"),
        )
    }

    /**
     * Fuzz: 1 to 12 random changes of the styles of random selections of a text, each one checked
     * against the styles expected for each character.
     */
    @Test
    fun `random formatting changes only change the selection`() {
        val failures = mutableListOf<String>()
        for (seed in 0 until 150) {
            val random = Random(seed)
            val text = "Le chat dort sur le tapis rouge"
            val editText = editText(text)
            val expected = MutableList(text.length) { mutableSetOf<TextStyleType>() }
            val steps = mutableListOf<String>()
            for (step in 0 until random.nextInt(1, 13)) {
                val start = random.nextInt(text.length)
                val end = random.nextInt(start + 1, text.length + 1)
                editText.setSelection(start, end)
                when (random.nextInt(3)) {
                    0 -> {
                        val type = styles.random(random)
                        editText.applySpan(span(type), start, end)
                        (start until end).forEach { expected[it] += type }
                        steps += "apply $type $start-$end"
                    }
                    1 -> {
                        val type = styles.random(random)
                        editText.clearFormatting(start, end, type)
                        (start until end).forEach { expected[it] -= type }
                        steps += "take off $type $start-$end"
                    }
                    else -> {
                        editText.clearFormatting(start, end)
                        (start until end).forEach { expected[it].clear() }
                        steps += "clear $start-$end"
                    }
                }
                val shown = editText.shown()
                if (shown != expected.map { it.toSet() }) {
                    failures +=
                        "seed $seed $steps\n  expected ${expected.describe(text)}\n  shown    ${shown.describe(text)}"
                    break
                }
            }
        }
        assertEquals(
            "${failures.size} failures:\n" + failures.take(5).joinToString("\n"),
            0,
            failures.size,
        )
    }

    @Test
    fun `taking bold off the start or the end of a bold text keeps the rest`() {
        val editText = editText("Bonjour le monde")
        editText.applySpan(createBoldSpan(), 0, 16)
        editText.clearFormatting(0, 3, TextStyleType.BOLD)
        editText.clearFormatting(13, 16, TextStyleType.BOLD)

        val expected =
            (0 until 16).map { if (it in 3 until 13) setOf(TextStyleType.BOLD) else setOf() }
        assertEquals(expected, editText.shown())
    }

    @Test
    fun `taking a link off the middle of a link keeps it before and after, with its address`() {
        val editText = editText("Bonjour le monde")
        editText.applySpan(URLSpan("https://example.org"), 0, 16)

        editText.clearFormatting(8, 10, TextStyleType.LINK)

        val links =
            editText.text!!.let { text ->
                text.getSpans(0, text.length, URLSpan::class.java).map {
                    "${text.getSpanStart(it)}-${text.getSpanEnd(it)} ${it.url}"
                }
            }
        assertEquals(
            listOf("0-8 https://example.org", "10-16 https://example.org"),
            links.sorted(),
        )
    }
}
