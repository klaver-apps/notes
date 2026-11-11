package com.klaver.notes.data.imports.txt

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Type
import java.io.File
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Import of text and Markdown files ([PlainTextImporter]): a file whose lines are a list (each line
 * with a box or a bullet) becomes a list, any other file a text note, its text whole (empty lines,
 * Markdown read). Random files, from a document provider of test.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36])
class PlainTextImportListFuzzTest {

    /** Documents: the files of the folder "documents" of the cache, by their name. */
    class DocumentsProvider : ContentProvider() {
        override fun onCreate() = true

        private fun file(uri: Uri) =
            File(File(context!!.cacheDir, "documents"), uri.lastPathSegment!!)

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor =
            ParcelFileDescriptor.open(file(uri), ParcelFileDescriptor.MODE_READ_ONLY)

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?,
        ): Cursor {
            val columns = projection ?: arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            return MatrixCursor(columns).apply {
                addRow(
                    columns.map { column ->
                        when (column) {
                            DocumentsContract.Document.COLUMN_DISPLAY_NAME -> file(uri).name
                            DocumentsContract.Document.COLUMN_MIME_TYPE -> getType(uri)
                            DocumentsContract.Document.COLUMN_FLAGS -> 0
                            DocumentsContract.Document.COLUMN_SIZE -> file(uri).length()
                            else -> null
                        }
                    }
                )
            }
        }

        override fun getType(uri: Uri) =
            if (uri.lastPathSegment!!.endsWith(".md")) "text/markdown" else "text/plain"

        override fun insert(uri: Uri, values: ContentValues?): Uri? = null

        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0

        override fun update(
            uri: Uri,
            values: ContentValues?,
            selection: String?,
            selectionArgs: Array<out String>?,
        ) = 0
    }

    private fun import(name: String, content: String): BaseNote {
        Robolectric.setupContentProvider(DocumentsProvider::class.java, AUTHORITY)
        val app = ApplicationProvider.getApplicationContext<Application>()
        File(app.cacheDir, "documents").apply { mkdirs() }.resolve(name).writeText(content)
        val (notes, _) =
            PlainTextImporter()
                .import(app, Uri.parse("content://$AUTHORITY/$name"), app.cacheDir, null)
        return notes.single()
    }

    // BUG-6-09

    /**
     * A Markdown note that starts with a bold word (or with the front matter of Obsidian, "---"):
     * not a list, a text note, its Markdown read. Imported as a list of its lines, the stars left
     * in the text (and its empty lines lost).
     */
    @Test
    fun `a Markdown file starting with a bold word is imported as a text note`() {
        val note = import("rendez-vous.md", "**Important** : dentiste\nÀ 10 h, *sans faute*")

        assertEquals(
            Type.NOTE to "Important : dentiste\nÀ 10 h, sans faute",
            note.type to note.body,
        )
    }

    @Test
    fun `a text file starting with a dash is imported as a text note`() {
        val note = import("meteo.txt", "-5 °C ce matin\n\nIl neige.")

        assertEquals(Type.NOTE to "-5 °C ce matin\n\nIl neige.", note.type to note.body)
    }

    /** A file of markers without text has no item: imported as a text note, its text whole. */
    @Test
    fun `a file of empty boxes is imported as a text note, whole`() {
        val note = import("vide.txt", "- [ ]\n- [x]")

        assertEquals(Type.NOTE to "- [ ]\n- [x]", note.type to note.body)
    }

    /** A file of a list with a line of text without marker: a text note, its text whole. */
    @Test
    fun `a list with a line without marker is imported as a text note, whole`() {
        val note = import("courses.txt", "- Pain\n- Lait\nÀ acheter samedi")

        assertEquals(Type.NOTE to "- Pain\n- Lait\nÀ acheter samedi", note.type to note.body)
    }

    /** Control: a file written as a list is imported as a list. */
    @Test
    fun `a file written as a list is imported as a list`() {
        val note = import("courses.txt", "- [ ] Pain\n- [x] Lait\n    - [ ] Demi-écrémé")

        assertEquals(Type.LIST, note.type)
        assertEquals(
            listOf("Pain" to false, "Lait" to true, "Demi-écrémé" to false),
            note.items.map { it.body to it.checked },
        )
    }

    /**
     * Fuzz: texts of lines without list syntax at their start (words, Markdown characters inside
     * them, empty lines), each imported as a text note with its whole text.
     */
    @Test
    fun `random texts that are not lists are imported as text notes, whole`() {
        val failures = mutableListOf<String>()
        val words = listOf("Pain", "x2", "é", "😀", "a-b", "a*b", "[note]", "1.", "(c)", "中")
        for (seed in 0 until 60) {
            val random = Random(seed)
            val content =
                (0 until random.nextInt(1, 6)).joinToString(listOf("\n", "\n\n").random(random)) {
                    (0 until random.nextInt(1, 5)).joinToString(" ") { words.random(random) }
                }
            val note = import("texte$seed.txt", content)
            if (note.type != Type.NOTE || note.body != content) {
                failures +=
                    "seed $seed ${content.replace("\n", "\\n")} -> ${note.type} ${note.body}"
            }
        }
        assertEquals(
            "${failures.size} failures:\n" + failures.take(5).joinToString("\n"),
            0,
            failures.size,
        )
    }

    companion object {
        private const val AUTHORITY = "com.klaver.notes.test.documents"
    }
}
