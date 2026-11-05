package com.klaver.notes.utils

import com.klaver.notes.data.dao.BaseNoteDao.Companion.MAX_BODY_CHAR_LENGTH
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.ColorString
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.SpanRepresentation
import com.klaver.notes.data.model.Type
import com.klaver.notes.test.mockAndroidLog
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Ignore
import org.junit.Test

/**
 * Fuzzing of the splitting of oversized notes ([NoteSplitUtils], import and migration) and of the
 * compression of large texts ([CompressUtility], undo history): no text nor formatting lost.
 */
class NoteSplitFuzzTest {

    @Before
    fun setUp() {
        mockAndroidLog()
    }

    private fun note(body: String, spans: List<SpanRepresentation>) =
        BaseNote(
            id = 0,
            type = Type.NOTE,
            folder = Folder.NOTES,
            color = "DEFAULT" as ColorString,
            title = "Title",
            pinned = false,
            timestamp = 0L,
            modifiedTimestamp = 0L,
            labels = emptyList(),
            body = body,
            spans = spans,
            items = emptyList(),
            images = emptyList(),
            files = emptyList(),
            audios = emptyList(),
            reminders = emptyList(),
            viewMode = NoteViewMode.EDIT,
            isPinnedToStatus = false,
        )

    private val pieces = listOf("a", "bc", "é", "中", "\n", " ", "👍", "👨‍👩‍👧")

    private fun randomBody(random: Random, length: Int): String {
        val builder = StringBuilder(length + 16)
        // Repeated blocks: fast to build for bodies of several hundred thousand characters
        val block = buildString { repeat(64) { append(pieces.random(random)) } }
        while (builder.length < length) builder.append(block)
        return builder.substring(0, length).let {
            // Not ending in the middle of an emoji
            if (it.last().isHighSurrogate()) it.dropLast(1) else it
        }
    }

    private fun randomSpans(random: Random, length: Int) =
        List(random.nextInt(20)) {
            val start = random.nextInt(length)
            val end = (start + 1 + random.nextInt(MAX_BODY_CHAR_LENGTH)).coerceAtMost(length)
            SpanRepresentation(
                start,
                end,
                bold = random.nextBoolean(),
                italic = random.nextBoolean(),
                link = random.nextBoolean(),
                linkData = "https://example.com/$it",
            )
        }

    /**
     * The ranges of each formatting, overlapping or touching ranges merged: spans cut in pieces
     * give the same ones as the original spans.
     */
    private fun formatting(spans: List<SpanRepresentation>): Map<String, List<IntRange>> =
        spans
            .filter { it.end > it.start }
            .groupBy { "${it.bold}${it.italic}${it.link}${it.linkData}" }
            .mapValues { (_, group) ->
                val merged = mutableListOf<IntRange>()
                group
                    .sortedBy { it.start }
                    .forEach { span ->
                        val last = merged.lastOrNull()
                        if (last != null && span.start <= last.last + 1) {
                            merged[merged.lastIndex] = last.first..maxOf(last.last, span.end - 1)
                        } else merged += span.start until span.end
                    }
                merged
            }

    @Test
    fun `split notes keep all their text and formatting`() {
        val linkLength = NoteSplitUtils.LINK_TEXT.length
        for (seed in 0 until 8) {
            val random = Random(seed)
            val length =
                MAX_BODY_CHAR_LENGTH +
                    when (random.nextInt(3)) {
                        0 -> random.nextInt(1, 100)
                        1 -> random.nextInt(MAX_BODY_CHAR_LENGTH)
                        else -> MAX_BODY_CHAR_LENGTH + random.nextInt(1000)
                    }
            val body = randomBody(random, length)
            val spans = randomSpans(random, body.length)

            val chunks = NoteSplitUtils.sliceIntoChunks(note(body, spans), linkLength)

            assertEquals("seed $seed", body, chunks.joinToString("") { it.first })
            chunks.forEachIndexed { index, (chunk, _) ->
                val limit =
                    if (index == chunks.lastIndex) MAX_BODY_CHAR_LENGTH
                    else MAX_BODY_CHAR_LENGTH - linkLength
                assertTrue("seed $seed chunk $index", chunk.length <= limit)
            }
            var offset = 0
            val rebuilt = chunks.flatMap { (chunk, chunkSpans) ->
                chunkSpans
                    .map { it.copy(start = it.start + offset, end = it.end + offset) }
                    .also { offset += chunk.length }
            }
            assertEquals("seed $seed", formatting(spans), formatting(rebuilt))
        }
    }

    @Ignore("BUG-1-05: le découpage d'une note trop longue coupe un emoji en deux")
    @Test
    fun `splitting a note does not cut an emoji in two`() {
        val linkLength = NoteSplitUtils.LINK_TEXT.length
        // The first part ends right in the middle of the emoji
        val body = "x".repeat(MAX_BODY_CHAR_LENGTH - linkLength - 1) + "👍" + "y".repeat(100)

        val chunks = NoteSplitUtils.sliceIntoChunks(note(body, listOf()), linkLength)

        chunks.forEach { (chunk, _) ->
            assertFalse("a part ends with half an emoji", chunk.last().isHighSurrogate())
            assertFalse("a part starts with half an emoji", chunk.first().isLowSurrogate())
        }
    }

    @Test
    fun `compressed texts and spans come back unchanged`() {
        for (seed in 0 until 200) {
            val random = Random(seed)
            val text = randomBody(random, 1 + random.nextInt(30_000))
            val spans = randomSpans(random, text.length)

            val (decompressedText, decompressedSpans) =
                CompressUtility.decompressTextAndSpans(
                    CompressUtility.compressTextAndSpans(text, spans)
                )

            assertEquals("seed $seed", text, decompressedText)
            assertEquals("seed $seed", spans, decompressedSpans)
        }
    }
}
