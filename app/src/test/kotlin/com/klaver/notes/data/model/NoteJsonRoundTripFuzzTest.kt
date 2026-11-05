package com.klaver.notes.data.model

import java.util.Date
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A note exported alone as JSON ([toJson], Partager / Exporter › JSON) then read back as the JSON
 * importer reads it ([toBaseNote]), random notes with fixed seeds: what the export writes comes
 * back as it was (type, color, title, pin, dates, labels, text with its formatting, list items,
 * reminders, view mode). The folder and the attachments are not exported.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36])
class NoteJsonRoundTripFuzzTest {

    private val texts =
        listOf(
            "",
            "Plain",
            "Accents éèàù ÇŒ",
            "Emoji 😀👍🏽",
            "Quotes \" ' and \\ backslash",
            "Slash / and </script>",
            "Line\nbreaks\r\nand\ttabs",
            "NUL \u0000 char",
            "日本語のテキスト",
            "{\"json\": [1, 2]}",
        )

    private fun Random.text() = List(1 + nextInt(3)) { texts.random(this) }.joinToString(" ")

    private fun Random.spans(body: String): List<SpanRepresentation> =
        if (body.isEmpty()) listOf()
        else
            List(nextInt(4)) {
                val start = nextInt(body.length)
                val end = nextInt(start + 1, body.length + 1)
                val link = nextInt(4) == 0
                SpanRepresentation(
                    start,
                    end,
                    bold = nextBoolean(),
                    link = link,
                    linkData = if (link) "https://example.org/${nextInt(100)}?a=b&c=d" else null,
                    italic = nextBoolean(),
                    monospace = nextBoolean(),
                    strikethrough = nextBoolean(),
                )
            }

    private fun Random.items(): List<ListItem> {
        val items = ArrayList<ListItem>()
        repeat(nextInt(6)) { index ->
            val child = index > 0 && nextBoolean()
            items +=
                ListItem(
                    text(),
                    nextBoolean(),
                    child,
                    index,
                    mutableListOf(),
                    index,
                    if (nextBoolean()) nextLong(1, 2_000_000_000_000) else null,
                )
        }
        return items
    }

    private fun Random.reminders(): List<Reminder> =
        List(nextInt(3)) {
            Reminder(
                it.toLong(),
                Date(nextLong(0, 2_000_000_000_000)),
                if (nextBoolean()) null
                else Repetition(1 + nextInt(5), RepetitionTimeUnit.entries.random(this)),
                nextBoolean(),
            )
        }

    private fun Random.note(): BaseNote {
        val type = if (nextBoolean()) Type.NOTE else Type.LIST
        val body = if (type == Type.NOTE) text() else ""
        val created = nextLong(0, 2_000_000_000_000)
        return BaseNote(
            0,
            type,
            Folder.NOTES,
            listOf(BaseNote.COLOR_DEFAULT, "#FFE57373", "#81C784", "#FF2196F3").random(this),
            text(),
            nextBoolean(),
            created,
            created + nextLong(0, 1_000_000),
            List(nextInt(3)) { texts.random(this) }.filter { it.isNotEmpty() }.distinct(),
            body,
            spans(body),
            if (type == Type.LIST) items() else listOf(),
            listOf(),
            listOf(),
            listOf(),
            reminders(),
            NoteViewMode.entries.random(this),
            false,
        )
    }

    @Test
    fun `a note exported as JSON is read back as it was`() {
        var checked = 0
        for (seed in 0 until 300) {
            val note = Random(seed).note()
            val read = note.toJson().toBaseNote()
            val case = "seed $seed"
            assertEquals(case, note.type, read.type)
            assertEquals(case, note.color, read.color)
            assertEquals(case, note.title, read.title)
            assertEquals(case, note.pinned, read.pinned)
            assertEquals(case, note.timestamp, read.timestamp)
            assertEquals(case, note.modifiedTimestamp, read.modifiedTimestamp)
            assertEquals(case, note.labels, read.labels)
            assertEquals(case, note.body, read.body)
            assertEquals(case, note.spans, read.spans)
            assertEquals(case, note.items, read.items)
            assertEquals(case, note.reminders, read.reminders)
            assertEquals(case, note.viewMode, read.viewMode)
            checked++
        }
        assertTrue(checked == 300)
    }
}
