package com.klaver.notes.data.model

import android.content.ContextWrapper
import android.content.Intent
import android.text.SpannableString
import android.text.SpannedString
import android.text.style.StyleSpan
import android.text.style.URLSpan
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.dao.BaseNoteDao.Companion.MAX_BODY_CHAR_LENGTH
import com.klaver.notes.test.FakeAndroidKeyStore
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Ignore
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Text and title shared to the app (Partager › Notes, [Intent.ACTION_SEND]): the note gets the text
 * as the other app sends it. [Intent.EXTRA_TEXT] is a CharSequence: an app that shares a styled
 * text (ShareCompat.setHtmlText, a selection of a web page or of a document) sends a Spanned.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class SharedIntentFuzzTest {

    private lateinit var context: ContextWrapper

    @Before
    fun setUp() {
        FakeAndroidKeyStore.setup
        context = ContextWrapper(ApplicationProvider.getApplicationContext())
    }

    private fun share(text: CharSequence?, subject: CharSequence? = null) =
        Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            text?.let { putExtra(Intent.EXTRA_TEXT, it) }
            subject?.let { putExtra(Intent.EXTRA_SUBJECT, it) }
        }

    @Test
    fun `a shared plain text and subject become the note`() {
        val note = share("Bonjour https://example.org", "Sujet").generateBaseNote(context)
        assertEquals("Bonjour https://example.org", note.text)
        assertEquals("Sujet", note.title)
    }

    @Test
    fun `random plain shared texts are kept whole, up to the limit of a note`() {
        for (seed in 0 until 200) {
            val random = Random(seed)
            val alphabet = "abcé😀\n\t\"\\/<>&%_ 漢"
            val length = if (seed % 50 == 0) MAX_BODY_CHAR_LENGTH + 10 else random.nextInt(0, 400)
            val text = buildString {
                repeat(length) { append(alphabet[random.nextInt(alphabet.length)]) }
            }
            val note = share(text).generateBaseNote(context)
            assertEquals("seed $seed", text.take(MAX_BODY_CHAR_LENGTH), note.text)
        }
    }

    // BUG-4-03

    @Ignore(
        "BUG-4-03: un texte partagé avec du style (Spanned, ex. ShareCompat.setHtmlText) est " +
            "perdu : la note s'ouvre vide (getStringExtra renvoie null pour un CharSequence)"
    )
    @Test
    fun `a styled shared text becomes the text of the note`() {
        val styled = SpannableString("Bonjour").apply { setSpan(StyleSpan(1), 0, 3, 0) }
        val note = share(styled).generateBaseNote(context)
        assertEquals("Bonjour", note.text)
    }

    @Ignore("BUG-4-03: voir le test ci-dessus")
    @Test
    fun `random styled shared texts and subjects are kept`() {
        val failures = mutableListOf<String>()
        for (seed in 0 until 60) {
            val random = Random(seed)
            val text = "Texte $seed " + "x".repeat(random.nextInt(0, 50))
            val spanned =
                when (random.nextInt(3)) {
                    0 -> SpannableString(text).apply { setSpan(StyleSpan(1), 0, 4, 0) }
                    1 ->
                        SpannedString(
                            SpannableString(text).apply { setSpan(URLSpan("u"), 0, 2, 0) }
                        )
                    else -> SpannableString(text)
                }
            val subject = if (random.nextBoolean()) SpannableString("Sujet $seed") else null
            val note = share(spanned, subject).generateBaseNote(context)
            if (note.text != text) failures += "seed $seed: text '${note.text}'"
            if (subject != null && note.title != subject.toString()) {
                failures += "seed $seed: title '${note.title}'"
            }
        }
        assertEquals(listOf<String>(), failures)
    }
}
