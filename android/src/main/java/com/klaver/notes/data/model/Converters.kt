package com.klaver.notes.data.model

import androidx.room.TypeConverter
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.sync.SyncFormat
import java.util.Calendar
import java.util.Date
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonArray
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

class ConverterException(message: String, cause: Throwable) : RuntimeException(message, cause)

object Converters {

    @TypeConverter
    fun labelsToJson(labels: List<String>) =
        try {
            // Each label as the notes of a label are looked for in the column (BaseNoteDao)
            labels.joinToString(",", "[", "]") { label -> "\"${label.jsonEscaped()}\"" }
        } catch (e: Exception) {
            ConverterErrorReporter.reportError(
                ConverterException("Failed to convert Labels to JSON", e)
            )
            "[]"
        }

    @TypeConverter
    fun jsonToLabels(json: String) =
        try {
            jsonToLabels(JSONArray(json))
        } catch (e: Exception) {
            ConverterErrorReporter.reportError(
                ConverterException("Failed to convert JSON to Labels", e)
            )
            emptyList()
        }

    fun jsonToLabels(jsonArray: JSONArray): List<String> =
        jsonArray.mapReadable("Labels") { index -> jsonArray.opt(index) as? String }

    @TypeConverter
    fun filesToJson(files: List<FileAttachment>): String {
        return try {
            val objects = files.map { file ->
                val jsonObject = JSONObject()
                jsonObject.put("localName", file.localName)
                jsonObject.put("originalName", file.originalName)
                jsonObject.put("mimeType", file.mimeType)
            }
            JSONArray(objects).toString().escapeLoneSurrogates()
        } catch (e: Exception) {
            ConverterErrorReporter.reportError(
                ConverterException("Failed to convert Files attachments to JSON", e)
            )
            "[]"
        }
    }

    @TypeConverter
    fun jsonToFiles(json: String) =
        try {
            jsonToFiles(JSONArray(json))
        } catch (e: Exception) {
            ConverterErrorReporter.reportError(
                ConverterException("Failed to convert JSON to Files attachments", e)
            )
            emptyList()
        }

    fun jsonToFiles(jsonArray: JSONArray): List<FileAttachment> {
        return jsonArray.mapReadableObjects("Files attachments") { jsonObject ->
            val localName = getSafeLocalName(jsonObject)
            val originalName = getSafeOriginalName(jsonObject)
            val mimeType = jsonObject.getString("mimeType")
            FileAttachment(localName, originalName, mimeType)
        }
    }

    @TypeConverter
    fun audiosToJson(audios: List<Audio>): String {
        return try {
            val objects = audios.map { audio ->
                val jsonObject = JSONObject()
                jsonObject.put("name", audio.name)
                jsonObject.put("duration", audio.duration)
                jsonObject.put("timestamp", audio.timestamp)
            }
            JSONArray(objects).toString()
        } catch (e: Exception) {
            ConverterErrorReporter.reportError(
                ConverterException("Failed to convert Audios attachments to JSON", e)
            )
            "[]"
        }
    }

    @TypeConverter
    fun jsonToAudios(json: String) =
        try {
            jsonToAudios(JSONArray(json))
        } catch (e: Exception) {
            ConverterErrorReporter.reportError(
                ConverterException("Failed to convert JSON to Audios attachments", e)
            )
            emptyList()
        }

    fun jsonToAudios(json: JSONArray): List<Audio> {
        return json.mapReadableObjects("Audios attachments") { jsonObject ->
            val name = jsonObject.getString("name")
            val duration = jsonObject.getSafeLong("duration")
            val timestamp = jsonObject.getLong("timestamp")
            Audio(name, duration, timestamp)
        }
    }

    @TypeConverter
    fun jsonToSpans(json: String) =
        try {
            jsonToSpans(JSONArray(json))
        } catch (e: Exception) {
            ConverterErrorReporter.reportError(
                ConverterException("Failed to convert JSON to Spans", e)
            )
            emptyList()
        }

    fun jsonToSpans(jsonArray: JSONArray): List<SpanRepresentation> {
        return jsonArray.mapReadableObjects("Spans") { jsonObject ->
            SpanRepresentation(
                jsonObject.getInt("start"),
                jsonObject.getInt("end"),
                jsonObject.getSafeBoolean("bold"),
                jsonObject.getSafeBoolean("link"),
                jsonObject.getSafeString("linkData"),
                jsonObject.getSafeBoolean("italic"),
                jsonObject.getSafeBoolean("monospace"),
                jsonObject.getSafeBoolean("strikethrough"),
            )
        }
    }

    @TypeConverter
    fun spansToJson(list: List<SpanRepresentation>) =
        try {
            spansToJSONArray(list).toString().escapeLoneSurrogates()
        } catch (e: Exception) {
            ConverterErrorReporter.reportError(
                ConverterException("Failed to convert Spans to JSON", e)
            )
            "[]"
        }

    fun spansToJSONArray(list: List<SpanRepresentation>): JSONArray {
        val objects = list.map { representation ->
            val jsonObject = JSONObject()
            jsonObject.put("bold", representation.bold)
            jsonObject.put("link", representation.link)
            jsonObject.put("linkData", representation.linkData)
            jsonObject.put("italic", representation.italic)
            jsonObject.put("monospace", representation.monospace)
            jsonObject.put("strikethrough", representation.strikethrough)
            jsonObject.put("start", representation.start)
            jsonObject.put("end", representation.end)
        }
        return JSONArray(objects)
    }

    @TypeConverter
    fun jsonToItems(json: String) =
        try {
            jsonToItems(JSONArray(json))
        } catch (e: Exception) {
            ConverterErrorReporter.reportError(
                ConverterException("Failed to convert JSON to List Items", e)
            )
            emptyList()
        }

    fun jsonToItems(json: JSONArray): List<ListItem> {
        return json.mapReadableObjects("List Items") { jsonObject ->
            val body = jsonObject.getSafeString("body") ?: ""
            val checked = jsonObject.getSafeBoolean("checked")
            val isChild = jsonObject.getSafeBoolean("isChild")
            val order = jsonObject.getSafeInt("order")
            val checkedTimestamp = jsonObject.getSafeLong("checkedTimestamp")
            ListItem(
                body,
                checked,
                isChild,
                order,
                mutableListOf(),
                checkedTimestamp = checkedTimestamp,
                collapsed = jsonObject.getSafeBoolean("collapsed"),
                startedTimestamp = jsonObject.getSafeLong("startedTimestamp"),
            )
        }
    }

    @TypeConverter
    fun itemsToJson(list: List<ListItem>) =
        try {
            itemsToJSONArray(list).toString().escapeLoneSurrogates()
        } catch (e: Exception) {
            ConverterErrorReporter.reportError(
                ConverterException("Failed to convert List Items to JSON", e)
            )
            "[]"
        }

    fun itemsToJSONArray(list: List<ListItem>): JSONArray {
        val objects = list.map { item ->
            val jsonObject = JSONObject()
            jsonObject.put("body", item.body)
            jsonObject.put("checked", item.checked)
            jsonObject.put("isChild", item.isChild)
            jsonObject.put("order", item.order)
            jsonObject.put("checkedTimestamp", item.checkedTimestamp)
            // Only when folded: the items of the other notes stay as they were
            if (item.collapsed) jsonObject.put("collapsed", true)
            item.startedTimestamp?.let { jsonObject.put("startedTimestamp", it) }
            jsonObject
        }
        return JSONArray(objects)
    }

    /**
     * The pages of a document, as the module shared writes them ([SyncFormat.json]): the same JSON
     * on the computer, in the notes it keeps and in the backups it writes.
     */
    @TypeConverter
    fun pagesToJson(pages: List<NotePage>): String =
        try {
            if (pages.isEmpty()) "[]"
            else SyncFormat.json.encodeToString(PAGES, pages).escapeLoneSurrogates()
        } catch (e: Exception) {
            ConverterErrorReporter.reportError(
                ConverterException("Failed to convert Pages to JSON", e)
            )
            "[]"
        }

    /** A page that can't be read is skipped and reported: it doesn't make the others lost. */
    @TypeConverter
    fun jsonToPages(json: String): List<NotePage> {
        if (json == "[]" || json.isEmpty()) return emptyList()
        return try {
            val elements = SyncFormat.json.parseToJsonElement(json) as JsonArray
            var unreadable: Exception? = null
            val pages = elements.mapNotNull { element ->
                try {
                    SyncFormat.json.decodeFromJsonElement(NotePage.serializer(), element).takeIf {
                        it.id.isNotEmpty()
                    }
                } catch (e: IllegalArgumentException) {
                    unreadable = e
                    null
                }
            }
            if (pages.size != elements.size) {
                ConverterErrorReporter.reportError(
                    ConverterException(
                        "Skipped ${elements.size - pages.size} unreadable element(s) of Pages",
                        unreadable ?: JSONException("Not a valid element"),
                    )
                )
            }
            pages
        } catch (e: Exception) {
            ConverterErrorReporter.reportError(
                ConverterException("Failed to convert JSON to Pages", e)
            )
            emptyList()
        }
    }

    private val PAGES = ListSerializer(NotePage.serializer())

    @TypeConverter
    fun remindersToJson(reminders: List<Reminder>) =
        try {
            remindersToJSONArray(reminders).toString()
        } catch (e: Exception) {
            ConverterErrorReporter.reportError(
                ConverterException("Failed to convert Reminders to JSON", e)
            )
            "[]"
        }

    fun remindersToJSONArray(reminders: List<Reminder>): JSONArray {
        val objects = reminders.map { reminder ->
            JSONObject().apply {
                put("id", reminder.id) // Store date as long timestamp
                put("dateTime", reminder.dateTime.time) // Store date as long timestamp
                put("repetition", reminder.repetition?.let { repetitionToJsonObject(it) })
                put("isNotificationVisible", reminder.isNotificationVisible)
            }
        }
        return JSONArray(objects)
    }

    @TypeConverter
    fun jsonToReminders(json: String) =
        try {
            jsonToReminders(JSONArray(json))
        } catch (e: Exception) {
            ConverterErrorReporter.reportError(
                ConverterException("Failed to convert JSON to Reminders", e)
            )
            emptyList()
        }

    fun jsonToReminders(jsonArray: JSONArray): List<Reminder> {
        return jsonArray.mapReadableObjects("Reminders") { jsonObject ->
            val id = jsonObject.getLong("id")
            val dateTime = Date(jsonObject.getLong("dateTime"))
            val repetition = jsonObject.getSafeString("repetition")?.let { jsonToRepetition(it) }
            val isNotificationVisible = jsonObject.getSafeBoolean("isNotificationVisible")
            Reminder(id, dateTime, repetition, isNotificationVisible)
        }
    }

    @TypeConverter
    fun repetitionToJson(repetition: Repetition): String {
        return try {
            repetitionToJsonObject(repetition).toString()
        } catch (e: Exception) {
            ConverterErrorReporter.reportError(
                ConverterException("Failed to convert Reminder Repetition to JSON", e)
            )
            ""
        }
    }

    fun repetitionToJsonObject(repetition: Repetition): JSONObject {
        val jsonObject = JSONObject()
        jsonObject.put("value", repetition.value)
        jsonObject.put("unit", repetition.unit.name) // Store the TimeUnit as a string
        repetition.occurrence?.let { jsonObject.put("occurrence", it) }
        repetition.dayOfWeek?.let { jsonObject.put("dayOfWeek", it) }
        return jsonObject
    }

    @TypeConverter
    fun jsonToRepetition(json: String): Repetition {
        return try {
            val jsonObject = JSONObject(json)
            val value = jsonObject.getInt("value").coerceAtLeast(1)
            val unit = RepetitionTimeUnit.valueOf(jsonObject.getString("unit"))
            val (occurrence, dayOfWeek) = getSafeRepetitionCustomization(jsonObject)
            Repetition(value, unit, occurrence, dayOfWeek)
        } catch (e: Exception) {
            ConverterErrorReporter.reportError(
                ConverterException("Failed to convert JSON to Reminder Repetition", e)
            )
            Repetition(1, RepetitionTimeUnit.DAYS)
        }
    }

    private fun getSafeRepetitionCustomization(jsonObject: JSONObject): Pair<Int?, Int?> {
        if (jsonObject.has("occurrence") && jsonObject.has("dayOfWeek")) {
            val occurrence = jsonObject.getInt("occurrence")
            val dayOfWeek = jsonObject.getInt("dayOfWeek")
            if (
                occurrence in setOf(-1, 1, 2, 3, 4) &&
                    dayOfWeek in Calendar.SUNDAY..Calendar.SATURDAY
            ) {
                return Pair(occurrence, dayOfWeek)
            }
        }
        return Pair(null, null)
    }

    private fun getSafeLocalName(jsonObject: JSONObject): String {
        return try {
            jsonObject.getString("localName")
        } catch (e: JSONException) {
            jsonObject.getString("name")
        }
    }

    private fun getSafeOriginalName(jsonObject: JSONObject): String {
        return try {
            jsonObject.getString("originalName")
        } catch (e: JSONException) {
            getSafeLocalName(jsonObject).substringAfterLast("/")
        }
    }

    private fun JSONObject.getSafeBoolean(name: String): Boolean {
        return try {
            getBoolean(name)
        } catch (exception: JSONException) {
            false
        }
    }

    private fun JSONObject.getSafeInt(name: String): Int? {
        return try {
            getInt(name)
        } catch (exception: JSONException) {
            null
        }
    }

    /**
     * The elements of this array that [read] can read, by index. An unreadable element (wrong type,
     * missing key) is skipped and reported: it doesn't make the valid ones lost.
     */
    private fun <T : Any> JSONArray.mapReadable(what: String, read: (index: Int) -> T?): List<T> {
        var unreadable = 0
        var cause: Exception? = null
        val result =
            (0 until length()).mapNotNull { index ->
                try {
                    read(index)
                } catch (e: JSONException) {
                    cause = e
                    null
                }
                    ?: run {
                        unreadable++
                        null
                    }
            }
        if (unreadable > 0) {
            ConverterErrorReporter.reportError(
                ConverterException(
                    "Skipped $unreadable unreadable element(s) of $what",
                    cause ?: JSONException("Not a valid element"),
                )
            )
        }
        return result
    }

    private fun <T : Any> JSONArray.mapReadableObjects(
        what: String,
        read: (JSONObject) -> T,
    ): List<T> = mapReadable(what) { index -> optJSONObject(index)?.let(read) }
}

fun JSONObject.getSafeString(name: String): String? {
    return try {
        getString(name)
    } catch (exception: JSONException) {
        null
    }
}

fun JSONObject.getSafeLong(name: String): Long? {
    return try {
        getLong(name)
    } catch (exception: JSONException) {
        null
    }
}

/**
 * This text as the JSON of the notes writes it inside a string, without its quotes: the escapes of
 * JSON ('/' as '\/', '"' as '\"'...) and each lone surrogate as an escape ([escapeLoneSurrogates]).
 * One form for both: the labels are written so ([Converters.labelsToJson]), and a LIKE on a JSON
 * column (the notes of a label, BaseNoteDao) looks for this form, else a label with such a
 * character finds no note.
 */
fun String.jsonEscaped(): String =
    JSONObject.quote(this).let { it.substring(1, it.length - 1) }.escapeLoneSurrogates()

/**
 * Writes each lone surrogate of this JSON (half of a pair, from an unusual paste) as a JSON escape
 * ("\ud83d"). SQLite keeps the text in UTF-8, where a lone surrogate can't be encoded: the JSON
 * read back was no longer valid, and the whole column was lost (every item of a list, every label).
 * A lone surrogate can only be in a string of the JSON, where an escape is read back as it was.
 */
internal fun String.escapeLoneSurrogates(): String {
    if (none { it.isSurrogate() }) return this
    val text = this
    return buildString(length + 16) {
        var index = 0
        while (index < text.length) {
            val char = text[index]
            val pair =
                char.isHighSurrogate() &&
                    index + 1 < text.length &&
                    text[index + 1].isLowSurrogate()
            when {
                pair -> {
                    append(char).append(text[index + 1])
                    index += 2
                    continue
                }
                char.isSurrogate() -> append("\\u%04x".format(char.code))
                else -> append(char)
            }
            index++
        }
    }
}
