package com.klaver.notes.desktop.main

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.klaver.notes.desktop.data.StoredNote
import com.klaver.notes.desktop.editor.follow
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteColor
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NoteItem
import com.klaver.notes.shared.model.NoteSpan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The pure rules of the main screen: sections, search snippets, colours, formatting kept. */
class NoteSectionsTest {
    private fun stored(id: String, note: Note) = StoredNote(id, note, 0, null)

    @Test
    fun sectionsAsAndroid() {
        val pinned = stored("a", Note(pinned = true))
        val other = stored("b", Note())
        val archived = stored("c", Note(folder = NoteFolder.ARCHIVED, pinned = true))
        assertEquals(
            listOf(
                ListEntry.Header(NoteSection.PINNED),
                ListEntry.Card(pinned),
                ListEntry.Header(NoteSection.OTHERS),
                ListEntry.Card(other),
                ListEntry.Header(NoteSection.ARCHIVED),
                ListEntry.Card(archived),
            ),
            sectioned(listOf(pinned, other, archived)),
        )
        // Without pinned notes, no header "Others"
        assertEquals(listOf(ListEntry.Card(other)), sectioned(listOf(other)))
        assertEquals(emptyList<ListEntry>(), sectioned(emptyList()))
    }

    @Test
    fun searchSnippets() {
        assertNull(searchSnippet("Bonjour", "x"))
        assertEquals(Snippet("Un Jardin fleuri", 3, 6), searchSnippet("Un Jardin fleuri", "jardin"))
        val long = "a".repeat(300) + "mot" + "b".repeat(300)
        val snippet = searchSnippet(long, "MOT")!!
        assertTrue(snippet.text.startsWith("...a"))
        assertTrue(snippet.text.endsWith("b..."))
        assertEquals("mot", snippet.text.substring(snippet.start, snippet.start + snippet.length))
        assertEquals(3 + 100 + 3 + 100 + 3, snippet.text.length)
    }

    @Test
    fun checkedTasksGoToTheBottomOfTheCardWithTheirSubtasks() {
        val note =
            Note(
                items =
                    listOf(
                        NoteItem("Fait", checked = true),
                        NoteItem("Sous-tâche", isChild = true),
                        NoteItem("À faire"),
                    )
            )
        assertEquals(listOf("À faire", "Fait", "Sous-tâche"), note.cardItems().map { it.body })
    }

    @Test
    fun colours() {
        val default = Color.White
        assertEquals(default, noteColor(Note.COLOR_DEFAULT, dark = true, default))
        assertEquals(
            parseColor(NoteColor.CORAL.light),
            noteColor(NoteColor.CORAL.light, false, default),
        )
        assertEquals(
            parseColor(NoteColor.CORAL.dark),
            noteColor(NoteColor.CORAL.light, true, default),
        )
        // A colour of its own: darker in the dark theme, same hue family
        val own = noteColor("#8FD3F4", dark = true, default)
        assertTrue(own.luminance() < 0.1f)
        assertTrue(own.blue > own.red)
        assertEquals(Color(0x80112233), parseColor("#80112233"))
        assertNull(parseColor("bleu"))
        assertTrue(needsLightInk(parseColor(NoteColor.STORM.dark)!!))
        assertTrue(!needsLightInk(parseColor(NoteColor.STORM.light)!!))
    }

    @Test
    fun theFormattingFollowsTheTextTyped() {
        val bold = NoteSpan(6, 11, bold = true)
        val spans = listOf(bold)
        // Typed before: moved; inside: longer; after: unchanged
        assertEquals(
            listOf(bold.copy(start = 8, end = 13)),
            spans.follow("Hello world", "A Hello world"),
        )
        assertEquals(listOf(bold.copy(end = 13)), spans.follow("Hello world", "Hello wo--rld"))
        assertEquals(spans, spans.follow("Hello world", "Hello world !"))
        // Its text removed: gone
        assertEquals(emptyList<NoteSpan>(), spans.follow("Hello world", "Hello "))
        // Cut by the change: shorter
        assertEquals(listOf(bold.copy(end = 8)), spans.follow("Hello world", "Hello wo"))
    }
}
