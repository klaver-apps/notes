package com.klaver.notes.presentation.viewmodel.edit

import android.app.Application
import android.text.Editable
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.model.Converters
import com.klaver.notes.data.model.SpanRepresentation
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.applySpans
import com.klaver.notes.presentation.clone
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.utils.CompressUtility
import com.klaver.notes.utils.changehistory.EditTextState
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Fuzzing of the spans of a text note (bold, italic, monospace, strikethrough, links) through
 * random edits that insert, delete and replace text over them, then saving
 * ([NoteModel.getBaseNote], JSON) and reopening ([applySpans]): the spans saved are inside the
 * text, and a note reopened then saved again gives the same spans.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36])
class NoteModelSpansFuzzTest {

    private lateinit var model: NoteModel

    @Before
    fun setUp() {
        FakeAndroidKeyStore.setup
        val app = ApplicationProvider.getApplicationContext<Application>()
        model = NoteModel(app, NotesPreferences.getInstance(app))
        model.type = Type.NOTE
    }

    private fun randomText(random: Random, length: Int) = buildString {
        repeat(length) {
            when (random.nextInt(8)) {
                0 -> append('\n')
                1 -> append(' ')
                2 -> append("😀")
                3 -> append('é')
                else -> append(('a'..'z').random(random))
            }
        }
    }

    private fun randomSpan(random: Random, length: Int): SpanRepresentation {
        val start = random.nextInt(length)
        val end = random.nextInt(start + 1, length + 1)
        val link = random.nextInt(4) == 0
        return SpanRepresentation(
            start,
            end,
            bold = random.nextBoolean(),
            link = link,
            linkData = if (link) "https://example.com/${random.nextInt(5)}" else null,
            italic = random.nextBoolean(),
            monospace = random.nextInt(4) == 0,
            strikethrough = random.nextInt(4) == 0,
        )
    }

    /** What is saved: the spans of the note, through JSON. */
    private fun save(body: Editable): Pair<String, List<SpanRepresentation>> {
        model.body = body
        val note = model.getBaseNote()
        return note.body to Converters.jsonToSpans(Converters.spansToJson(note.spans))
    }

    /** The styles of each character, what the user sees. */
    private fun styles(body: String, spans: List<SpanRepresentation>): List<Set<String>> =
        body.indices.map { index ->
            spans
                .filter { index >= it.start && index < it.end }
                .flatMap { span ->
                    listOfNotNull(
                        "bold".takeIf { span.bold },
                        "italic".takeIf { span.italic },
                        "monospace".takeIf { span.monospace },
                        "strikethrough".takeIf { span.strikethrough },
                        span.linkData?.takeIf { span.link },
                    )
                }
                .toSet()
        }

    @Test
    fun `spans edited at random are saved inside the text and reopened the same`() {
        var edits = 0
        for (seed in 0 until 300) {
            val random = Random(seed)
            val length = 1 + random.nextInt(200)
            val text = randomText(random, length)
            val spans = List(random.nextInt(8)) { randomSpan(random, text.length) }
            val body = text.applySpans(spans)
            val history = mutableListOf<String>()
            repeat(random.nextInt(12)) {
                val start = random.nextInt(body.length + 1)
                val end = random.nextInt(start, minOf(body.length, start + 30) + 1)
                val inserted =
                    if (random.nextInt(3) == 0) "" else randomText(random, random.nextInt(10))
                history += "replace $start..$end by ${inserted.length}"
                body.replace(start, end, inserted)
                edits++
            }

            val (savedBody, saved) = save(body)
            saved.forEach { span ->
                assertTrue(
                    "seed $seed: $history: span $span outside the text of ${savedBody.length}",
                    span.start in 0..span.end && span.end <= savedBody.length,
                )
            }
            // Reopened, then saved again without change
            val (savedAgainBody, savedAgain) = save(savedBody.applySpans(saved))
            assertEquals("seed $seed: $history", savedBody, savedAgainBody)
            assertEquals(
                "seed $seed: $history: styles once reopened",
                styles(savedBody, saved),
                styles(savedAgainBody, savedAgain),
            )
        }
        assertTrue(edits > 1000)
    }

    /** Spans as representations, the styles of [StyleSpan] and others, for comparisons. */
    private fun representations(text: Editable): List<SpanRepresentation> {
        model.body = text
        return model.getBaseNote().spans
    }

    @Test
    fun `the states of the history of a text note give back their text and spans`() {
        var states = 0
        for (seed in 0 until 60) {
            val random = Random(seed)
            // Around the threshold above which a state is compressed
            val length =
                if (random.nextBoolean()) 1 + random.nextInt(500)
                else CompressUtility.COMPRESSION_THRESHOLD + random.nextInt(-5, 3_000)
            val text = randomText(random, length)
            val spans = List(random.nextInt(10)) { randomSpan(random, text.length) }
            val editable = text.applySpans(spans)
            val expected = representations(editable.clone())

            val restored = EditTextState(editable.clone(), random.nextInt(length)).getEditableText()

            assertEquals("seed $seed: text of $length", text, restored.toString())
            assertEquals(
                "seed $seed: spans of $length",
                styles(text, expected),
                styles(text, representations(restored)),
            )
            states++
        }
        assertEquals(60, states)
    }
}
