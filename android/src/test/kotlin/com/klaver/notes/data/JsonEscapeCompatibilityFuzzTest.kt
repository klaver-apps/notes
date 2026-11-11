package com.klaver.notes.data

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.UnicodeStorageFuzzTest.Companion.randomNote
import com.klaver.notes.data.UnicodeStorageFuzzTest.Companion.randomUnicode
import com.klaver.notes.data.UnicodeStorageFuzzTest.Companion.visible
import com.klaver.notes.data.model.Converters
import com.klaver.notes.data.model.escapeLoneSurrogates
import com.klaver.notes.data.model.jsonEscaped
import kotlin.random.Random
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode

/**
 * Fuzzing of the one escape of the labels, [jsonEscaped] (BUG-7-02): the JSON of the labels is
 * written by it since iteration 7, by `JSONArray(labels).toString()` before. The JSON written must
 * be the same, byte for byte, for every character (ASCII, common Unicode, lone surrogates), so that
 * the notes saved before are found by their labels as before; and the labels written by former
 * versions, without the escape of the lone surrogates, are still read.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36])
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class JsonEscapeCompatibilityFuzzTest {

    private lateinit var database: NotesDatabase

    @Before
    fun setUp() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        database =
            Room.inMemoryDatabaseBuilder(application, NotesDatabase::class.java)
                .openHelperFactory(BackupOpenHelperFactory(application))
                .allowMainThreadQueries()
                .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    /** The JSON of the labels as written before iteration 7 (BUG-6-11). */
    private fun formerLabelsToJson(labels: List<String>) =
        JSONArray(labels).toString().escapeLoneSurrogates()

    @Test
    fun `the JSON of the labels is the same as before for every character`() {
        val failures = mutableListOf<String>()
        // Every character of the BMP alone, then between letters
        for (code in 0 until 0x10000) {
            val c = code.toChar()
            for (labels in listOf(listOf("$c"), listOf("a${c}b", "$c$c", ""))) {
                val now = Converters.labelsToJson(labels)
                val before = formerLabelsToJson(labels)
                if (now != before) {
                    failures +=
                        "U+${"%04X".format(code)}: ${now.visible()} instead of ${before.visible()}"
                }
            }
            if (failures.size > 5) break
        }
        for (seed in 0 until 5_000) {
            val random = Random(seed)
            val labels = List(random.nextInt(6)) { randomUnicode(random, 8) }
            val now = Converters.labelsToJson(labels)
            if (now != formerLabelsToJson(labels)) {
                failures +=
                    "seed $seed: ${now.visible()} instead of ${formerLabelsToJson(labels).visible()}"
            }
            if (Converters.jsonToLabels(now) != labels) {
                failures += "seed $seed read back: ${Converters.jsonToLabels(now)}"
            }
            // The form looked for by LIKE is the one written in the column
            labels.forEach { label ->
                if (!now.contains("\"${label.jsonEscaped()}\"")) {
                    failures +=
                        "seed $seed: ${label.visible()} not found as ${label.jsonEscaped().visible()}"
                }
                val quoted = JSONObject.quote(label)
                if (
                    label.none { it.isSurrogate() } &&
                        label.jsonEscaped() != quoted.substring(1, quoted.length - 1)
                ) {
                    failures += "seed $seed: escape of ${label.visible()} changed"
                }
            }
            if (failures.size > 5) break
        }
        assertEquals(failures.joinToString("\n"), 0, failures.size)
    }

    /**
     * Labels written by former versions (JSON of Android without escaped lone surrogates, '/' as
     * '\/', or without '\/' as other JSON writers do): the notes of each label are found, and
     * renaming or deleting the label reaches them.
     */
    @Test
    fun `notes saved with the JSON of former versions are found by their labels`() {
        val dao = database.getBaseNoteDao()
        val sqlite = database.openHelper.writableDatabase
        val failures = mutableListOf<String>()
        for (seed in 0 until 300) {
            val random = Random(seed)
            val label =
                randomUnicode(random, 6)
                    .filterNot { it.isSurrogate() }
                    // Written without '\/' (another JSON writer): only '/' differs then
                    .let {
                        if (seed % 3 == 1)
                            it.filter { c ->
                                c >= ' ' && c != '"' && c != '\\' && c != '\u2028' && c != '\u2029'
                            }
                        else it
                    } + "/$seed"
            val id = runBlocking { dao.insert(randomNote(random).copy(labels = listOf())) }
            val json =
                when (seed % 3) {
                    0 -> JSONArray(listOf(label)).toString()
                    1 -> JSONArray(listOf(label)).toString().replace("\\/", "/")
                    else -> Converters.labelsToJson(listOf(label))
                }
            sqlite.execSQL("UPDATE BaseNote SET labels = ? WHERE id = ?", arrayOf<Any>(json, id))
            val case = "seed $seed (${seed % 3}) ${label.visible()}"
            if (runBlocking { dao.getByLabel(label).first() }.map { it.id } != listOf(id)) {
                failures += "$case: note not found"
            }
            if (runBlocking { dao.getListByLabel(label) }.map { it.id } != listOf(id)) {
                failures += "$case: note not found to rename"
            }
            runBlocking { database.getCommonDao().updateLabel(label, "$label+") }
            if (dao.get(id)!!.labels != listOf("$label+")) {
                failures += "$case: renamed ${dao.get(id)!!.labels.map { it.visible() }}"
            }
            database.clearAllTables()
            if (failures.size > 5) break
        }
        assertEquals(failures.joinToString("\n"), 0, failures.size)
    }
}
