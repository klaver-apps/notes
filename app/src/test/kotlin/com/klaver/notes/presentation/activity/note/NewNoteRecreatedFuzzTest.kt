package com.klaver.notes.presentation.activity.note

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.EditText
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.klaver.notes.R
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.presentation.activity.main.fragment.DisplayLabelFragment.Companion.EXTRA_DISPLAYED_LABEL
import com.klaver.notes.presentation.view.misc.EditTextWithWatcher
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.context
import com.klaver.notes.test.database
import java.io.File
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.BeforeClass
import org.junit.Ignore
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowLooper

/**
 * A new note (shared to the app, opened from a file, created from the view of a label) whose editor
 * is recreated: rotation, change of theme, multi-window (the activity is recreated, its ViewModel
 * kept), or the process killed in the background (both recreated, the state of the activity kept).
 * What the user typed or changed must be shown again and saved, never the initial content of the
 * note.
 */
@RunWith(AndroidJUnit4::class)
@Config(
    manifest = Config.NONE,
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class NewNoteRecreatedFuzzTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }
    }

    @After
    fun tearDown() {
        runBlocking(Dispatchers.IO) { database.clearAllTables() }
    }

    private fun idle() {
        // The editor saves on Dispatchers.IO, then goes back to the main thread
        repeat(3) {
            ShadowLooper.idleMainLooper()
            Thread.sleep(100)
        }
        ShadowLooper.idleMainLooper()
    }

    private fun sharedText(text: String) =
        Intent(context, EditNoteActivity::class.java).apply {
            action = Intent.ACTION_SEND
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }

    private val EditNoteActivity.body
        get() = findViewById<EditText>(R.id.EnterBody)

    // BUG-4-01

    @Test
    fun `a shared note keeps what was typed when its editor is recreated`() {
        var id = 0L
        ActivityScenario.launch<EditNoteActivity>(sharedText("Bonjour")).use { scenario ->
            idle()
            scenario.onActivity {
                // Typed before the shared text, the cursor at the start (with the cursor after the
                // shared text, the restored selection is out of the text: IndexOutOfBounds)
                it.body.text.insert(0, "Salut. ")
                it.body.setSelection(0)
                id = it.noteModel.id
            }
            idle()
            scenario.recreate()
            idle()
            scenario.onActivity {
                assertEquals(
                    "shown after the recreation",
                    "Salut. Bonjour",
                    it.body.text.toString(),
                )
                it.finish()
            }
            idle()
        }
        val saved = runBlocking(Dispatchers.IO) { database.getBaseNoteDao().get(id) }
        assertEquals("saved", "Salut. Bonjour", saved?.body)
    }

    @Test
    fun `a note created from a label keeps the labels chosen when its editor is recreated`() {
        val intent =
            Intent(context, EditNoteActivity::class.java).apply {
                putExtra(EXTRA_DISPLAYED_LABEL, "Travail")
            }
        ActivityScenario.launch<EditNoteActivity>(intent).use { scenario ->
            idle()
            scenario.onActivity {
                assertEquals(listOf("Travail"), it.noteModel.labels)
                it.noteModel.setLabels(listOf("Perso"))
            }
            scenario.recreate()
            idle()
            scenario.onActivity { assertEquals(listOf("Perso"), it.noteModel.labels) }
        }
    }

    /**
     * Fuzz: random texts typed at random places of a shared text (cursor kept inside the shared
     * text), then 1 to 3 recreations. Each recreation must show what was typed.
     */
    @Test
    fun `random edits of a shared note survive the recreations of its editor`() {
        val failures = mutableListOf<String>()
        for (seed in 0 until 12) {
            val random = Random(seed)
            val shared = "Partagé ${random.nextInt(1000)}"
            ActivityScenario.launch<EditNoteActivity>(sharedText(shared)).use { scenario ->
                idle()
                var expected = shared
                repeat(random.nextInt(1, 4)) { round ->
                    scenario.onActivity {
                        val at = random.nextInt(0, it.body.text.length + 1)
                        val typed = "t$round${random.nextInt(100)} "
                        it.body.text.insert(at, typed)
                        it.body.setSelection(0)
                        expected = it.body.text.toString()
                    }
                    idle()
                    scenario.recreate()
                    idle()
                    var shown = ""
                    scenario.onActivity { shown = it.body.text.toString() }
                    if (shown != expected) {
                        failures +=
                            "seed $seed, recreation ${round + 1}: '$expected' shown '$shown'"
                        return@use
                    }
                }
            }
            runBlocking(Dispatchers.IO) { database.clearAllTables() }
        }
        assertEquals(listOf<String>(), failures)
    }

    // BUG-4-02

    @Ignore(
        "BUG-4-02: une note ouverte depuis un fichier (ACTION_VIEW) et modifiée, puis le " +
            "processus tué en arrière-plan : le fichier est relu dans une nouvelle note, la note " +
            "modifiée reste à part (doublon)"
    )
    @Test
    fun `a note opened from a file comes back as edited after the process is killed`() {
        val file = File(context.cacheDir, "shared.txt").apply { writeText("Contenu") }
        val intent =
            Intent(context, EditNoteActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                data = Uri.fromFile(file)
            }
        val first = Robolectric.buildActivity(EditNoteActivity::class.java, intent).setup()
        idle()
        first.get().body.text.insert(0, "Ajout ")
        first.get().body.setSelection(0)
        // In the background: the state is saved (and the note), then the process is killed
        val state = Bundle()
        first.pause().stop().saveInstanceState(state)
        idle()
        first.destroy()
        // A new process: new ViewModel, same intent and state
        val second = Robolectric.buildActivity(EditNoteActivity::class.java, intent).setup(state)
        idle()
        val notes = runBlocking(Dispatchers.IO) { database.getBaseNoteDao().getAll() }
        assertEquals("shown", "Ajout Contenu", second.get().body.text.toString())
        assertEquals("notes", listOf("Ajout Contenu"), notes.map { it.body })
    }

    @Test
    fun `a file edited in the plain text editor keeps what was typed when it is recreated`() {
        val file = File(context.cacheDir, "plain.txt").apply { writeText("Fichier") }
        val intent =
            Intent(context, EditTextPlainActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                data = Uri.fromFile(file)
            }
        ActivityScenario.launch<EditTextPlainActivity>(intent).use { scenario ->
            idle()
            scenario.onActivity {
                val body = it.findViewById<EditText>(R.id.EnterBody)
                body.text.append(" modifié")
                body.setSelection(body.text.length)
            }
            idle()
            scenario.recreate()
            idle()
            scenario.onActivity {
                assertEquals(
                    "Fichier modifié",
                    it.findViewById<EditText>(R.id.EnterBody).text.toString(),
                )
            }
        }
        // Edited in place: no note
        assertEquals(0, runBlocking(Dispatchers.IO) { database.getBaseNoteDao().getAll() }.size)
        assertEquals("Fichier", file.readText())
    }

    @Test
    fun `a selection restored beyond the text is moved to its end`() {
        ActivityScenario.launch<EditNoteActivity>(sharedText("Court")).use { scenario ->
            idle()
            scenario.onActivity {
                val body = it.body as EditTextWithWatcher
                body.focusAndSelect(13, 13)
                assertEquals(5, body.selectionStart)
                body.focusAndSelect(2, 40)
                assertEquals(2, body.selectionStart)
                assertEquals(5, body.selectionEnd)
            }
        }
    }
}
