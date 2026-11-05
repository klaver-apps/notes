package com.klaver.notes.data

import com.klaver.notes.data.model.Audio
import com.klaver.notes.data.model.Converters
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.Reminder
import com.klaver.notes.data.model.Repetition
import com.klaver.notes.data.model.RepetitionTimeUnit
import com.klaver.notes.data.model.SpanRepresentation
import java.util.Date
import kotlin.random.Random
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Ignore
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Fuzzing of the JSON [Converters] the notes are stored with (in the database and the backups):
 * random content goes there and back unchanged, and a broken or truncated JSON never throws nor
 * loses the valid elements next to a broken one.
 *
 * Robolectric: the JSON implementation is Android's, as on the phone.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36])
class ConvertersFuzzTest {

    companion object {
        private const val SEEDS = 300

        private val SPECIALS =
            listOf(
                "",
                " ",
                "\"",
                "\\",
                "\\\"",
                "/",
                "\n",
                "\r\n",
                "\t",
                "\u0000",
                "\u0001",
                "\u001f",
                "\u007f",
                " ",
                " ",
                "é",
                "中文",
                "👍",
                "👨‍👩‍👧",
                "🏳️‍🌈",
                "null",
                "[]",
                "{}",
                "</script>",
                "\${x}",
                "%s",
                "'",
            )

        /** A random string: plain, special characters, emoji, empty, long. */
        fun randomString(random: Random, maxLength: Int = 40): String = buildString {
            if (random.nextInt(10) == 0) return@buildString
            val parts = 1 + random.nextInt(maxLength)
            repeat(parts) {
                when (random.nextInt(4)) {
                    0 -> append(SPECIALS.random(random))
                    1 -> append(Char(random.nextInt(0x20, 0xD800)))
                    2 -> append(('a'..'z').random(random))
                    else -> append(Character.toChars(random.nextInt(0x1F300, 0x1FAFF)))
                }
            }
            if (random.nextInt(50) == 0) append("x".repeat(20_000))
        }

        fun randomItem(random: Random) =
            ListItem(
                randomString(random),
                random.nextBoolean(),
                random.nextBoolean(),
                if (random.nextInt(5) == 0) null else random.nextInt(-1, 10_000),
                mutableListOf(),
                checkedTimestamp = if (random.nextBoolean()) null else random.nextLong(),
            )

        fun randomSpan(random: Random) =
            SpanRepresentation(
                random.nextInt(0, 1000),
                random.nextInt(0, 1000),
                random.nextBoolean(),
                random.nextBoolean(),
                if (random.nextBoolean()) null else randomString(random),
                random.nextBoolean(),
                random.nextBoolean(),
                random.nextBoolean(),
            )

        fun randomFile(random: Random) =
            FileAttachment(randomString(random), randomString(random), randomString(random))

        fun randomAudio(random: Random) =
            Audio(
                randomString(random),
                if (random.nextBoolean()) null else random.nextLong(),
                random.nextLong(),
            )

        fun randomRepetition(random: Random): Repetition {
            val unit = RepetitionTimeUnit.entries.random(random)
            return if (unit == RepetitionTimeUnit.MONTHS && random.nextBoolean()) {
                Repetition(
                    1 + random.nextInt(100),
                    unit,
                    listOf(-1, 1, 2, 3, 4).random(random),
                    random.nextInt(1, 8),
                )
            } else Repetition(1 + random.nextInt(100), unit)
        }

        fun randomReminder(random: Random) =
            Reminder(
                random.nextLong(),
                Date(random.nextLong(0, 4_102_444_800_000)),
                if (random.nextBoolean()) null else randomRepetition(random),
                random.nextBoolean(),
            )
    }

    private fun <T> roundTrip(
        name: String,
        create: (Random) -> T,
        toJson: (List<T>) -> String,
        fromJson: (String) -> List<T>,
    ) {
        for (seed in 0 until SEEDS) {
            val random = Random(seed)
            val list = List(random.nextInt(8)) { create(random) }
            val json = toJson(list)
            assertEquals("$name seed $seed: $json", list, fromJson(json))
        }
    }

    @Test
    fun `labels go there and back unchanged`() =
        roundTrip(
            "labels",
            { randomString(it) },
            Converters::labelsToJson,
            Converters::jsonToLabels,
        )

    @Test
    fun `list items go there and back unchanged`() =
        roundTrip("items", ::randomItem, Converters::itemsToJson, Converters::jsonToItems)

    @Test
    fun `spans go there and back unchanged`() =
        roundTrip("spans", ::randomSpan, Converters::spansToJson, Converters::jsonToSpans)

    @Test
    fun `files go there and back unchanged`() =
        roundTrip("files", ::randomFile, Converters::filesToJson, Converters::jsonToFiles)

    @Test
    fun `audios go there and back unchanged`() =
        roundTrip("audios", ::randomAudio, Converters::audiosToJson, Converters::jsonToAudios)

    @Test
    fun `reminders go there and back unchanged`() =
        roundTrip(
            "reminders",
            ::randomReminder,
            Converters::remindersToJson,
            Converters::jsonToReminders,
        )

    @Test
    fun `repetitions go there and back unchanged`() {
        for (seed in 0 until SEEDS) {
            val repetition = randomRepetition(Random(seed))
            assertEquals(
                repetition,
                Converters.jsonToRepetition(Converters.repetitionToJson(repetition)),
            )
        }
    }

    /** Random garbage: truncated or mutated JSON, or random text. */
    private fun garbage(random: Random, valid: String): String =
        when (random.nextInt(4)) {
            0 -> valid.take(random.nextInt(valid.length + 1))
            1 ->
                valid
                    .toCharArray()
                    .also { chars ->
                        repeat(1 + random.nextInt(3)) {
                            if (chars.isNotEmpty()) {
                                chars[random.nextInt(chars.size)] = "[]{},:\"\\0an-".random(random)
                            }
                        }
                    }
                    .concatToString()
            2 -> randomString(random)
            else -> valid + randomString(random)
        }

    @Test
    fun `broken JSON never throws`() {
        for (seed in 0 until SEEDS) {
            val random = Random(seed)
            val inputs =
                listOf(
                    Converters.labelsToJson(List(3) { randomString(random) }),
                    Converters.itemsToJson(List(3) { randomItem(random) }),
                    Converters.spansToJson(List(3) { randomSpan(random) }),
                    Converters.filesToJson(List(3) { randomFile(random) }),
                    Converters.audiosToJson(List(3) { randomAudio(random) }),
                    Converters.remindersToJson(List(3) { randomReminder(random) }),
                )
            inputs.forEach { valid ->
                val broken = garbage(random, valid)
                Converters.jsonToLabels(broken)
                Converters.jsonToItems(broken)
                Converters.jsonToSpans(broken)
                Converters.jsonToFiles(broken)
                Converters.jsonToAudios(broken)
                Converters.jsonToReminders(broken)
                Converters.jsonToRepetition(broken)
            }
        }
    }

    // A single broken element (an older or other version, a bad import) next to valid ones

    private fun withBrokenElement(validJson: String, index: Int, broken: Any?): String {
        val array = JSONArray(validJson)
        val result = JSONArray()
        for (i in 0 until array.length()) {
            if (i == index) result.put(broken ?: JSONObject.NULL)
            result.put(array.get(i))
        }
        return result.toString()
    }

    @Ignore("BUG-1-04: un seul item de liste illisible fait perdre tous les items")
    @Test
    fun `a broken list item does not lose the other items`() {
        val items = listOf(ListItem("A", false, false, 0, mutableListOf()))
        val json = withBrokenElement(Converters.itemsToJson(items), 0, "not an item")

        assertEquals(items, Converters.jsonToItems(json))
    }

    @Ignore("BUG-1-04: une seule pièce jointe illisible fait perdre toutes les autres")
    @Test
    fun `a broken file attachment does not lose the other files`() {
        val files = listOf(FileAttachment("a.pdf", "a.pdf", "application/pdf"))
        val json =
            withBrokenElement(Converters.filesToJson(files), 0, JSONObject().put("localName", "b"))

        assertEquals(files, Converters.jsonToFiles(json))
    }

    @Ignore("BUG-1-04: un seul audio illisible fait perdre tous les audios")
    @Test
    fun `a broken audio does not lose the other audios`() {
        val audios = listOf(Audio("a.m4a", 1000L, 1L))
        val json =
            withBrokenElement(Converters.audiosToJson(audios), 0, JSONObject().put("name", "b"))

        assertEquals(audios, Converters.jsonToAudios(json))
    }

    @Ignore("BUG-1-04: un seul rappel illisible fait perdre tous les rappels")
    @Test
    fun `a broken reminder does not lose the other reminders`() {
        val reminders = listOf(Reminder(1L, Date(1000L), null, false))
        val json =
            withBrokenElement(
                Converters.remindersToJson(reminders),
                0,
                JSONObject().put("dateTime", 5L),
            )

        assertEquals(reminders, Converters.jsonToReminders(json))
    }

    @Ignore("BUG-1-04: un libellé non texte est gardé et fera planter plus loin")
    @Test
    fun `a broken label does not lose the other labels`() {
        val json = withBrokenElement(Converters.labelsToJson(listOf("Work")), 0, 42)

        assertEquals(listOf("Work"), Converters.jsonToLabels(json))
    }

    @Test
    fun `a broken span does not lose the other spans`() {
        val spans = listOf(SpanRepresentation(0, 3, bold = true))
        val json =
            withBrokenElement(Converters.spansToJson(spans), 0, JSONObject().put("bold", true))

        assertEquals(spans, Converters.jsonToSpans(json))
    }
}
