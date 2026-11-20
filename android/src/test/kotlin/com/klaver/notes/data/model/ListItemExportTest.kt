package com.klaver.notes.data.model

import com.klaver.notes.data.imports.google.GoogleKeepImporterTest.Companion.createBaseNote
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The items in progress in the exports: "[/]", as Obsidian writes them. */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36])
class ListItemExportTest {

    private val items =
        listOf(
            ListItem("Market", false, false, 0, mutableListOf()),
            ListItem("Milk", false, true, 1, mutableListOf(), startedTimestamp = 500),
            ListItem("Call the bank", true, false, 2, mutableListOf(), 900, startedTimestamp = 400),
            ListItem("Fix the bike", false, false, 3, mutableListOf(), startedTimestamp = 0),
        )

    @Test
    fun `text export`() {
        assertEquals(
            "[ ] Market\n    [/] Milk\n[✓] Call the bank\n[/] Fix the bike\n",
            items.toText(),
        )
    }

    @Test
    fun `markdown export`() {
        assertEquals(
            "- [ ] Market\n    - [/] Milk\n- [x] Call the bank\n- [/] Fix the bike\n",
            createBaseNote(type = Type.LIST, items = items).toMarkdown(),
        )
    }
}
