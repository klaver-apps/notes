package com.klaver.notes.presentation.view.misc

import android.app.Application
import android.graphics.Typeface
import android.text.Spanned
import android.text.style.CharacterStyle
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.text.style.URLSpan
import android.view.ContextThemeWrapper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.R
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.presentation.clone
import com.klaver.notes.presentation.createBoldSpan
import com.klaver.notes.presentation.view.misc.StylableEditTextWithHistory.TextStyleType
import com.klaver.notes.presentation.view.misc.highlightableview.HighlightSpan
import com.klaver.notes.presentation.viewmodel.edit.EditActivityViewModel
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.utils.changehistory.ChangeHistory
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Ignore
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Fuzzing of the styles of a text note from its editor to the database and back: random styles
 * applied, taken off, overlapping and nested (bold, italic, monospace, strikethrough, links), text
 * typed and deleted over them, undone and redone, then the note saved and reopened. The text
 * reopened is the one shown, styles included, character by character; an undo gives back exactly
 * what was shown before the change, also for a text big enough to be kept compressed in the
 * history.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class TextFormattingSaveFuzzTest {

    private lateinit var application: Application
    private lateinit var database: NotesDatabase

    @Before
    fun setUp() {
        FakeAndroidKeyStore.setup
        application = ApplicationProvider.getApplicationContext()
        NotesPreferences.clearInstance()
        NotesDatabase.clearInstance()
        database =
            Room.inMemoryDatabaseBuilder(application, NotesDatabase::class.java)
                .allowMainThreadQueries()
                .build()
                .also { NotesDatabase.postInstance(it) }
    }

    @After
    fun tearDown() {
        NotesDatabase.clearInstance()
        NotesPreferences.clearInstance()
    }

    private val styles =
        listOf(
            TextStyleType.BOLD,
            TextStyleType.ITALIC,
            TextStyleType.MONOSPACE,
            TextStyleType.STRIKETHROUGH,
            TextStyleType.LINK,
        )

    private fun span(type: TextStyleType, random: Random): CharacterStyle =
        when (type) {
            TextStyleType.BOLD -> createBoldSpan()
            TextStyleType.ITALIC -> StyleSpan(Typeface.ITALIC)
            TextStyleType.MONOSPACE -> TypefaceSpan("monospace")
            TextStyleType.STRIKETHROUGH -> StrikethroughSpan()
            TextStyleType.LINK -> URLSpan(listOf("https://a.fr", "https://b.org/x").random(random))
        }

    /** One view for all the cases: a view per case keeps too much memory over the fuzz. */
    private val view by lazy {
        StylableEditTextWithHistory(
            ContextThemeWrapper(application, R.style.AppTheme),
            Robolectric.buildAttributeSet().build(),
        )
    }

    /**
     * What a text shows: each character with its styles (B, I, M, S, and the address of a link),
     * whatever the spans that make them.
     */
    private fun Spanned.shown(): List<String> =
        (0 until length).map { index ->
            val spans = getSpans(index, index + 1, CharacterStyle::class.java)
            buildList {
                if (spans.any { it is StyleSpan && it.style and Typeface.BOLD != 0 }) add("B")
                if (spans.any { it is StyleSpan && it.style and Typeface.ITALIC != 0 }) add("I")
                if (spans.any { it is TypefaceSpan && it.family == "monospace" }) add("M")
                if (spans.any { it is StrikethroughSpan }) add("S")
                spans
                    .filterIsInstance<URLSpan>()
                    .map { it.url }
                    .distinct()
                    .sorted()
                    .forEach { add("L:$it") }
            }
                .let { "${this[index]}$it" }
        }

    @Suppress("DEPRECATION") private fun text() = view.text!!

    private val words = listOf("chat", " ", "é", "😀", "\n", "ab", "x", "  ", "https://c.net ")

    /** The note shown by the view, saved, then reopened as a new editor would. */
    private fun saveAndReopen(): Spanned {
        val model = EditActivityViewModel(application, NotesPreferences.getInstance(application))
        runBlocking { model.setState(0L) }
        model.body = text().clone()
        runBlocking { model.saveNote(checkBackupOnSave = false) }
        val reopened = EditActivityViewModel(application, NotesPreferences.getInstance(application))
        runBlocking { reopened.setState(model.id) }
        return reopened.body
    }

    private fun fuzz(seeds: IntRange, base: String, maxSteps: Int): List<String> {
        val failures = mutableListOf<String>()
        for (seed in seeds) {
            val random = Random(seed)
            val history = ChangeHistory()
            view.setText(base)
            view.initHistory(history) {}
            // What was shown at each position of the history, to compare an undo or a redo with
            val shownAt = mutableMapOf(-1 to text().shown())
            val steps = mutableListOf<String>()
            // Never inside an emoji (a pair of surrogates): the cursor and the selection can't be
            fun Int.outOfPair() =
                if (this in 1 until text().length && text()[this].isLowSurrogate()) this + 1
                else this
            fun range(): Pair<Int, Int> {
                val length = text().length
                if (length == 0) return 0 to 0
                val start = random.nextInt(length).outOfPair()
                if (start >= length) return length to length
                val end = random.nextInt(start + 1, minOf(length, start + 40) + 1).outOfPair()
                return start to end
            }
            for (step in 0 until random.nextInt(1, maxSteps + 1)) {
                val (start, end) = range()
                val op = random.nextInt(10)
                when {
                    text().isEmpty() && op < 7 -> {
                        text().insert(0, "chat")
                        steps += "type chat at 0"
                    }
                    start == end -> continue
                    op < 3 -> {
                        val type = styles.random(random)
                        // A link over a link: the panel edits it instead of adding one
                        if (
                            type == TextStyleType.LINK &&
                                text().getSpans(start, end, URLSpan::class.java).isNotEmpty()
                        ) {
                            continue
                        }
                        view.setSelection(start, end)
                        view.applySpan(span(type, random), start, end)
                        steps += "apply $type $start-$end"
                    }
                    op == 3 -> {
                        val type = styles.random(random)
                        view.setSelection(start, end)
                        view.clearFormatting(start, end, type)
                        steps += "take off $type $start-$end"
                    }
                    op == 4 -> {
                        view.setSelection(start, end)
                        view.clearFormatting(start, end)
                        steps += "clear $start-$end"
                    }
                    op == 5 -> {
                        val word = words.random(random)
                        view.setSelection(start)
                        text().insert(start, word)
                        steps += "type '${word.replace("\n", "\\n")}' at $start"
                    }
                    op == 6 -> {
                        view.setSelection(start)
                        text().delete(start, end)
                        steps += "delete $start-$end"
                    }
                    op == 7 && history.canUndo.value -> {
                        history.undo()
                        steps += "undo"
                        val expected = shownAt[history.stackPointer.value]
                        if (expected != null && expected != text().shown()) {
                            failures +=
                                "seed $seed undo $steps\n  expected ${expected.joinToString("")}\n" +
                                    "  shown    ${text().shown().joinToString("")}"
                            break
                        }
                        continue
                    }
                    op == 8 && history.canRedo.value -> {
                        history.redo()
                        steps += "redo"
                        val expected = shownAt[history.stackPointer.value]
                        if (expected != null && expected != text().shown()) {
                            failures +=
                                "seed $seed redo $steps\n  expected ${expected.joinToString("")}\n" +
                                    "  shown    ${text().shown().joinToString("")}"
                            break
                        }
                        continue
                    }
                    else -> {
                        val shown = text().shown()
                        val reopened = saveAndReopen()
                        steps += "save"
                        if (reopened.toString() != text().toString() || reopened.shown() != shown) {
                            failures +=
                                "seed $seed save $steps\n  shown    ${shown.joinToString("")}\n" +
                                    "  reopened ${reopened.shown().joinToString("")}"
                            break
                        }
                        continue
                    }
                }
                shownAt[history.stackPointer.value] = text().shown()
            }
            if (failures.lastOrNull()?.startsWith("seed $seed ") == true) continue
            // At the end, always saved and reopened
            val shown = text().shown()
            val reopened = saveAndReopen()
            if (reopened.toString() != text().toString() || reopened.shown() != shown) {
                failures +=
                    "seed $seed end $steps\n  shown    ${shown.joinToString("")}\n" +
                        "  reopened ${reopened.shown().joinToString("")}"
            }
        }
        return failures
    }

    @Test
    fun `random styles typed, undone and saved are reopened as shown`() {
        val failures = fuzz(0 until 200, "Le chat dort sur le tapis rouge", maxSteps = 14)
        assertEquals(
            "${failures.size} failures:\n" + failures.take(3).joinToString("\n"),
            0,
            failures.size,
        )
    }

    /** Beyond 10 000 characters, the history keeps each state compressed, its spans as saved. */
    @Test
    fun `random styles on a big text are undone and saved as shown`() {
        val base = "Le chat dort sur le tapis rouge. ".repeat(320)
        val failures = fuzz(1_000 until 1_025, base, maxSteps = 10)
        assertEquals(
            "${failures.size} failures:\n" + failures.take(3).joinToString("\n"),
            0,
            failures.size,
        )
    }

    // BUG-6-03

    /**
     * "Effacer la mise en forme" on a selection inside a result of a search in the note: the part
     * of the highlight after the selection stays highlighted once the search is closed.
     */
    @Ignore("BUG-6-03: le surlignage d'une recherche coupé par « Effacer la mise en forme » reste")
    @Test
    fun `clearing the formatting inside a search result leaves no highlight once closed`() {
        view.setText("Bonjour le monde")
        view.initHistory(ChangeHistory()) {}
        view.highlight(listOf(0 to 16), -1)

        view.setSelection(3, 6)
        view.clearFormatting(3, 6)
        view.clearHighlights()

        val highlights =
            text().getSpans(0, text().length, HighlightSpan::class.java).map {
                "${text().getSpanStart(it)}-${text().getSpanEnd(it)}"
            }
        assertEquals(listOf<String>(), highlights)
    }
}
