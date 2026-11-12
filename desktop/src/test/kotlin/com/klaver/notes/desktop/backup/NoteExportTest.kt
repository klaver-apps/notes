package com.klaver.notes.desktop.backup

import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NoteItem
import com.klaver.notes.shared.model.NoteSpan
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.text.parseBodyAndSpansFromMarkdown
import java.io.File
import java.nio.file.Files
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A note exported to a file, in the formats of Notes Android. */
class NoteExportTest {
    private val dir: File = Files.createTempDirectory("notes-export-test").toFile()

    @After fun delete() = check(dir.deleteRecursively())

    private val body = "Du gras, un lien\net <balise> & co"
    private val note =
        Note(
            title = "Titre <1>",
            body = body,
            timestamp = 1_790_000_000_000,
            modifiedTimestamp = 1_790_000_100_000,
            labels = listOf("Travail"),
            spans =
                listOf(
                    NoteSpan(3, 7, bold = true),
                    NoteSpan(9, 16, link = true, linkData = "https://example.org"),
                ),
        )
    private val list =
        Note(
            type = NoteType.LIST,
            title = "Courses",
            items =
                listOf(
                    NoteItem("Pain"),
                    NoteItem("Lait", checked = true, checkedTimestamp = 9),
                    NoteItem("Demi-écrémé", isChild = true),
                ),
        )

    @Test
    fun text() {
        assertEquals(body, NoteExport.toTxt(note))
        assertEquals("[ ] Pain\n[✓] Lait\n    [ ] Demi-écrémé\n", NoteExport.toTxt(list))
    }

    @Test
    fun markdownIsReadBackTheSame() {
        val markdown = NoteExport.toMarkdown(note)
        assertTrue("**gras**" in markdown && "[un lien](https://example.org)" in markdown)
        assertEquals(body to note.spans, parseBodyAndSpansFromMarkdown(markdown))
        assertEquals("- [ ] Pain\n- [x] Lait\n    - [ ] Demi-écrémé\n", NoteExport.toMarkdown(list))
    }

    @Test
    fun jsonHasThePropertiesOfAndroid() {
        val json = Json.parseToJsonElement(NoteExport.toJson(note)).jsonObject
        assertEquals(
            listOf(
                "type",
                "color",
                "title",
                "pinned",
                "timestamp",
                "modifiedTimestamp",
                "labels",
                "body",
                "spans",
                "reminders",
                "viewMode",
            ),
            json.keys.toList(),
        )
        val listJson =
            Json.parseToJsonElement(NoteExport.toJson(list.copy(hidden = true))).jsonObject
        assertTrue("items" in listJson && "body" !in listJson)
        assertEquals("true", listJson.getValue("hidden").toString())
    }

    @Test
    fun htmlEscapesTheTextAndHoldsTheImages() {
        val html =
            NoteExport.toHtml(
                note.copy(images = listOf(NoteFile("a.png", "Plage \"été\".png", "image/png")))
            ) { name ->
                if (name == "a.png") byteArrayOf(1, 2, 3) else null
            }
        assertTrue("<title>Titre &lt;1&gt;</title>" in html)
        assertTrue("<b>gras</b>" in html)
        assertTrue("<a href=\"https://example.org\">un lien</a>" in html)
        assertTrue("&lt;balise&gt; &amp; co" in html)
        assertTrue("<br>" in html)
        assertTrue("data:image/png;base64,AQID" in html)
        assertFalse("<balise>" in html)
        val listHtml = NoteExport.toHtml(list)
        assertTrue("<input type=\"checkbox\"  checked>Lait" in listHtml)
        assertTrue("style=\"margin-left: 20px\" >Demi-écrémé" in listHtml)
    }

    @Test
    fun severalNotesToAFolderEachInItsFile() {
        val same = note.copy(title = "Même titre")
        val files =
            NoteExport.exportToFolder(
                listOf(
                    same,
                    same.copy(body = "autre"),
                    note.copy(title = ""),
                    note.copy(title = "a/b"),
                ),
                ExportFormat.TXT,
                dir,
                untitled = "Note",
            )
        assertEquals(
            listOf("Même titre.txt", "Même titre (1).txt", "Note.txt", "a b.txt"),
            files.map { it.name },
        )
        assertEquals("autre", files[1].readText())
        assertTrue(files.all { it.parentFile == dir })
    }
}
