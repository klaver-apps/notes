package com.klaver.notes.desktop.backup

import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteItem
import com.klaver.notes.shared.model.NoteType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The items in progress (`design/listes-en-cours-plan.md`) in the files of the computer: the
 * backups in the format of Android, the exports ("[/]", as Obsidian), the text imported.
 */
class InProgressDataTest {
    private val items =
        listOf(
            NoteItem("Marché"),
            NoteItem("Lait", isChild = true, startedTimestamp = 500),
            NoteItem("Banque", checked = true, checkedTimestamp = 900, startedTimestamp = 400),
            NoteItem("Vélo", startedTimestamp = 0),
        )
    private val list = Note(type = NoteType.LIST, title = "Courses", items = items)

    @Test
    fun theBackupKeepsWhenAnItemWasStartedOnlyWhenItWas() {
        val json = AndroidJson.itemsToJson(items)
        val read = AndroidJson.items(json).associate { it.body to it.startedTimestamp }
        assertEquals(items.associate { it.body to it.startedTimestamp }, read)
        // An item never started: no field, as Android writes it
        val unstarted = AndroidJson.itemsToJson(listOf(NoteItem("Marché")))
        assertFalse("startedTimestamp" in unstarted)
        // A backup of a version without the field: no item in progress
        val old = """[{"body":"Marché","checked":false,"isChild":false,"order":0}]"""
        assertFalse(AndroidJson.items(old).single().inProgress)
    }

    @Test
    fun exports() {
        assertEquals(
            "[ ] Marché\n    [/] Lait\n[✓] Banque\n[/] Vélo\n",
            NoteExport.toTxt(list),
        )
        assertEquals(
            "- [ ] Marché\n    - [/] Lait\n- [x] Banque\n- [/] Vélo\n",
            NoteExport.toMarkdown(list),
        )
        val html = NoteExport.toHtml(list)
        assertTrue(html, "Lait (in progress)" in html)
        assertFalse(html, "Banque (in progress)" in html)
    }

    @Test
    fun theTextImportedReadsInProgressItems() {
        val text = "- [/] Peindre\n- [~] Réparer\n- [ ] Arroser\n- [x] Payer"
        val read = text.extractListItems(text.findListSyntaxRegex()!!)
        assertEquals(listOf(0L, 0L, null, null), read.map { it.startedTimestamp })
        assertEquals(listOf(true, true, false, false), read.map { it.inProgress })
    }
}
