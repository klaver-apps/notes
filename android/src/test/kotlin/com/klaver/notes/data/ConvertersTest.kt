package com.klaver.notes.data

import com.klaver.notes.data.model.Converters
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.data.model.ListItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConvertersTest {

    @Test
    fun `jsonToFiles input with localName and originalName fields`() {
        val json =
            """
            [
                {
                    "localName": "content://some/random/path/123435",
                    "originalName": "file1.pdf",
                    "mimeType": "application/pdf"
                },
                 {
                    "localName": "content://some/other/random/path/123435",
                    "originalName": "random.jpeg",
                    "mimeType": "image/jpeg"
                }
            ]
            """
                .trimIndent()

        val files = Converters.jsonToFiles(json)

        assertEquals(2, files.size)
        assertEquals(
            FileAttachment("content://some/random/path/123435", "file1.pdf", "application/pdf"),
            files[0],
        )
        assertEquals(
            FileAttachment("content://some/other/random/path/123435", "random.jpeg", "image/jpeg"),
            files[1],
        )
    }

    @Test
    fun `jsonToFiles input with only name field`() {
        val json =
            """
            [
                {
                    "name": "content://some/random/path/123435",
                    "mimeType": "application/pdf"
                },
                 {
                    "name": "content://some/other/random/path/123435",
                    "mimeType": "image/jpeg"
                }
            ]
            """
                .trimIndent()

        val files = Converters.jsonToFiles(json)

        assertEquals(2, files.size)
        assertEquals(
            FileAttachment("content://some/random/path/123435", "123435", "application/pdf"),
            files[0],
        )
        assertEquals(
            FileAttachment("content://some/other/random/path/123435", "123435", "image/jpeg"),
            files[1],
        )
    }

    @Test
    fun `a folded task is saved folded, the other items without the field`() {
        val items =
            listOf(
                ListItem("Task", false, false, 0, mutableListOf(), collapsed = true),
                ListItem("Subtask", false, true, 1, mutableListOf()),
            )

        val json = Converters.itemsToJSONArray(items)
        val read = Converters.jsonToItems(json)

        assertTrue(json.getJSONObject(0).getBoolean("collapsed"))
        assertFalse(json.getJSONObject(1).has("collapsed"))
        assertTrue(read[0].collapsed)
        assertFalse(read[1].collapsed)
    }

    @Test
    fun `an item started is saved with its start, the other items without the field`() {
        val items =
            listOf(
                ListItem("Task", false, false, 0, mutableListOf(), startedTimestamp = 500),
                ListItem("Done", true, false, 1, mutableListOf(), 900, startedTimestamp = 400),
                ListItem("Imported", false, false, 2, mutableListOf(), startedTimestamp = 0),
                ListItem("Subtask", false, true, 3, mutableListOf()),
            )

        val json = Converters.itemsToJSONArray(items)
        val read = Converters.jsonToItems(json)

        assertEquals(500L, json.getJSONObject(0).getLong("startedTimestamp"))
        assertFalse(json.getJSONObject(3).has("startedTimestamp"))
        assertEquals(listOf(500L, 400L, 0L, null), read.map { it.startedTimestamp })
        assertEquals(listOf(true, false, true, false), read.map { it.inProgress })
        assertEquals(items, read)
    }

    @Test
    fun `a list never started is saved as before`() {
        val text =
            "[{\"body\":\"Task\",\"checked\":false,\"isChild\":false,\"order\":0}," +
                "{\"body\":\"Done\",\"checked\":true,\"isChild\":true,\"order\":1," +
                "\"checkedTimestamp\":5}]"
        val read = Converters.jsonToItems(org.json.JSONArray(text))

        assertEquals(listOf(null, null), read.map { it.startedTimestamp })
        assertFalse("startedTimestamp" in Converters.itemsToJson(read))
    }

    @Test
    fun `items saved before folding existed are unfolded`() {
        val read =
            Converters.jsonToItems(
                org.json.JSONArray(
                    """[{"body":"Task","checked":false,"isChild":false,"order":0}]"""
                )
            )

        assertFalse(read[0].collapsed)
    }
}
