package com.klaver.notes.desktop.backup

import com.klaver.notes.desktop.integration.SystemFormats
import com.klaver.notes.shared.model.DocumentExportText
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteSpan
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.text.createMarkdownFromBodyAndSpans
import java.io.File
import java.io.IOException
import java.text.DateFormat
import java.util.Base64
import java.util.Date
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * The formats a note is exported to, as Notes Android ("Export…" of a note or of a selection).
 * Android also prints a note to PDF with the WebView of the phone; the PC has no such engine: the
 * HTML export, opened in a browser, prints the same page to PDF.
 */
enum class ExportFormat(val extension: String) {
    TXT("txt"),
    MD("md"),
    HTML("html"),
    JSON("json"),
}

/**
 * A note as a text file, in the formats and with the content of Notes Android (`BaseNote.toTxt`,
 * `toMarkdown`, `toHtml`, `toJson`): a file exported by one app reads as one exported by the other,
 * and the JSON of a note is imported back by both ([ImportSource.JSON]).
 */
object NoteExport {
    private val prettyJson = Json {
        prettyPrint = true
        prettyPrintIndent = "  "
    }

    /**
     * [note] in [format].
     *
     * @param image the content of the file of an image of the note, `null` if this computer doesn't
     *   have it (HTML: the images are part of the page)
     * @param pageTexts the text read from each page of a document (`textsByPage`), added after its
     *   text (D29); ignored for the other types
     */
    fun export(
        note: Note,
        format: ExportFormat,
        image: (String) -> ByteArray? = { null },
        pageTexts: List<String> = emptyList(),
    ): String =
        when (format) {
            ExportFormat.TXT -> toTxt(note, pageTexts)
            ExportFormat.MD -> toMarkdown(note, pageTexts)
            ExportFormat.HTML -> toHtml(note, pageTexts, image)
            ExportFormat.JSON -> toJson(note, pageTexts)
        }

    /**
     * The text alone: the text of a note, the items of a list with their boxes, the text of a
     * document followed by the text of its pages ([DocumentExportText]).
     */
    fun toTxt(note: Note, pageTexts: List<String> = emptyList()): String =
        when (note.type) {
            NoteType.NOTE -> note.body
            NoteType.DOCUMENT -> DocumentExportText.txt(note.body, pageTexts)
            NoteType.LIST ->
                buildString {
                    for (item in note.items) {
                        val check =
                            when {
                                item.checked -> "[✓]"
                                item.inProgress -> "[/]"
                                else -> "[ ]"
                            }
                        val indent = if (item.isChild) "    " else ""
                        appendLine("$indent$check ${item.body}")
                    }
                }
        }

    fun toMarkdown(note: Note, pageTexts: List<String> = emptyList()): String =
        when (note.type) {
            NoteType.NOTE -> createMarkdownFromBodyAndSpans(note.body, note.spans)
            NoteType.DOCUMENT ->
                DocumentExportText.markdown(
                    createMarkdownFromBodyAndSpans(note.body, note.spans),
                    pageTexts,
                )
            NoteType.LIST ->
                buildString {
                    for (item in note.items) {
                        val check =
                            when {
                                item.checked -> "[x]"
                                item.inProgress -> "[/]"
                                else -> "[ ]"
                            }
                        val indent = if (item.isChild) "    " else ""
                        appendLine("$indent- $check ${item.body}")
                    }
                }
        }

    /**
     * The properties of the JSON of Android, in its order. A document also gives the text of each
     * of its pages ([DocumentExportText.JSON_PAGE_TEXTS]), not its pages: their files are not in a
     * JSON file.
     */
    fun toJson(note: Note, pageTexts: List<String> = emptyList()): String {
        val json = buildJsonObject {
            put("type", note.type.name)
            put("color", note.color)
            put("title", note.title)
            put("pinned", note.pinned)
            put("timestamp", note.timestamp)
            put("modifiedTimestamp", note.modifiedTimestamp)
            put("labels", buildJsonArray { note.labels.forEach { add(it) } })
            when (note.type) {
                NoteType.NOTE -> {
                    put("body", note.body)
                    put("spans", parsed(AndroidJson.spansToJson(note.spans)))
                }
                NoteType.DOCUMENT -> {
                    put("body", note.body)
                    put("spans", parsed(AndroidJson.spansToJson(note.spans)))
                    put(
                        DocumentExportText.JSON_PAGE_TEXTS,
                        buildJsonArray { pageTexts.forEach { add(it) } },
                    )
                }
                NoteType.LIST -> put("items", parsed(AndroidJson.itemsToJson(note.items)))
            }
            put("reminders", parsed(AndroidJson.remindersToJson(note.reminders)))
            put("viewMode", note.viewMode.name)
            // Only when hidden: the JSON of the notes not hidden stays as before
            if (note.hidden) put("hidden", true)
        }
        return prettyJson.encodeToString(JsonObject.serializer(), json)
    }

    private fun parsed(json: String): JsonElement = Json.parseToJsonElement(json)

    /**
     * A page with the title, the date of creation, the text or the items (a document: its text then
     * the text of its pages), then the images.
     */
    fun toHtml(
        note: Note,
        pageTexts: List<String> = emptyList(),
        image: (String) -> ByteArray? = { null },
    ): String = buildString {
        val date = SystemFormats.dateFormat(DateFormat.FULL).format(Date(note.timestamp))
        val title = escape(note.title)
        append("<!DOCTYPE html>")
        append("<html><head>")
        append("<meta charset=\"UTF-8\"><title>$title</title>")
        append(HTML_STYLE)
        append("</head><body>")
        append("<h2>$title</h2>")
        append("<p>$date</p>")
        when (note.type) {
            NoteType.NOTE -> append(bodyToHtml(note.body, note.spans))
            NoteType.DOCUMENT -> {
                append(bodyToHtml(note.body, note.spans))
                append(DocumentExportText.html(pageTexts, ::escape))
            }
            NoteType.LIST -> {
                append("<ol style=\"list-style: none; padding: 0;\">")
                for (item in note.items) {
                    val checked = if (item.checked) "checked" else ""
                    val child = if (item.isChild) "style=\"margin-left: 20px\"" else ""
                    val inProgress = if (item.inProgress) " (in progress)" else ""
                    append(
                        "<li><input type=\"checkbox\" $child $checked>${escape(item.body)}$inProgress</li>"
                    )
                }
                append("</ol>")
            }
        }
        val images = note.images.mapNotNull { file -> image(file.localName)?.let { file to it } }
        if (images.isNotEmpty()) {
            append("<h3>Attached Images</h3>")
            for ((file, bytes) in images) {
                val type = file.mimeType.takeIf { it.startsWith("image/") } ?: "image/jpeg"
                val data = Base64.getEncoder().encodeToString(bytes)
                append(
                    "<img src=\"data:$type;base64,$data\" alt=\"${escape(file.originalName)}\" />"
                )
            }
        }
        append("</body></html>")
    }

    /**
     * The text with its formatting as HTML: each run of characters of the same styles in its tags,
     * the lines of a paragraph separated by `<br>`, an empty line between two paragraphs.
     */
    private fun bodyToHtml(body: String, spans: List<NoteSpan>): String = buildString {
        val length = body.length
        // The style of each character, then one run per change
        val bold = BooleanArray(length)
        val italic = BooleanArray(length)
        val monospace = BooleanArray(length)
        val strike = BooleanArray(length)
        val links = arrayOfNulls<String>(length)
        for (span in spans) {
            for (index in span.start.coerceIn(0, length) until span.end.coerceIn(0, length)) {
                if (span.bold) bold[index] = true
                if (span.italic) italic[index] = true
                if (span.monospace) monospace[index] = true
                if (span.strikethrough) strike[index] = true
                if (span.link) links[index] = span.linkData ?: ""
            }
        }
        fun sameStyle(a: Int, b: Int) =
            bold[a] == bold[b] &&
                italic[a] == italic[b] &&
                monospace[a] == monospace[b] &&
                strike[a] == strike[b] &&
                links[a] == links[b]
        append("<p>")
        var start = 0
        while (start < length) {
            var end = start + 1
            while (end < length && sameStyle(start, end)) end++
            val text = escape(body.substring(start, end)).replace("\n", "<br>\n")
            val tags = ArrayList<Pair<String, String>>()
            links[start]?.let { url ->
                val target = url.ifEmpty { body.substring(start, end) }
                tags.add("<a href=\"${escape(target)}\">" to "</a>")
            }
            if (bold[start]) tags.add("<b>" to "</b>")
            if (italic[start]) tags.add("<i>" to "</i>")
            if (monospace[start]) tags.add("<tt>" to "</tt>")
            if (strike[start]) {
                tags.add("<span style=\"text-decoration:line-through;\">" to "</span>")
            }
            tags.forEach { append(it.first) }
            append(text)
            tags.asReversed().forEach { append(it.second) }
            start = end
        }
        append("</p>")
    }

    private fun escape(text: String): String = buildString {
        for (char in text) {
            when (char) {
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '&' -> append("&amp;")
                '"' -> append("&quot;")
                else -> append(char)
            }
        }
    }

    /**
     * Writes [notes] to [folder], one file per note named after its title ([untitled] for a note
     * without one), a name already taken getting " (1)", " (2)"… as Android.
     *
     * @param pageTexts the text read from each page of a document (see [export])
     * @param besideDocument called for each document once its file is written: where the PDF of the
     *   document goes beside it (D29, sous-étape 18); nothing until then
     * @return the files written
     */
    fun exportToFolder(
        notes: List<Note>,
        format: ExportFormat,
        folder: File,
        untitled: String,
        image: (String) -> ByteArray? = { null },
        pageTexts: (Note) -> List<String> = { emptyList() },
        besideDocument: (Note, File) -> Unit = { _, _ -> },
    ): List<File> {
        val taken = folder.list().orEmpty().toHashSet()
        return notes.map { note ->
            val base = fileBaseName(note, untitled)
            var name = "$base.${format.extension}"
            var index = 0
            while (name in taken) name = "$base (${++index}).${format.extension}"
            taken.add(name)
            val texts = if (note.type == NoteType.DOCUMENT) pageTexts(note) else emptyList()
            File(folder, name).also {
                it.writeText(export(note, format, image, texts))
                if (note.type == NoteType.DOCUMENT) besideDocument(note, it)
            }
        }
    }

    /** The name proposed for the file of [note]: its title, without what a file name can't hold. */
    fun fileName(note: Note, format: ExportFormat, untitled: String): String =
        "${fileBaseName(note, untitled)}.${format.extension}"

    private fun fileBaseName(note: Note, untitled: String): String {
        val clean =
            note.title
                .map {
                    if (it == '/' || it == '\u0000' || it.code < CONTROL_CHARACTERS) ' ' else it
                }
                .joinToString("")
                .trim()
                .trimStart('.')
                .take(MAX_NAME_LENGTH)
                .trim()
        return clean.ifEmpty { untitled }
    }

    /** Writes [text] to [target]; `false` if it can't be written. */
    fun write(target: File, text: String): Boolean =
        try {
            target.writeText(text)
            true
        } catch (_: IOException) {
            false
        }

    private const val CONTROL_CHARACTERS = 0x20
    private const val MAX_NAME_LENGTH = 100

    private val HTML_STYLE =
        """
        <style>
            @page {
                margin: 1in;
            }

            body {
                font-family: sans-serif;
                line-height: 1.5;
                word-wrap: break-word;
            }

            img {
                max-width: 100%;
                height: auto;
                margin-top: 12px;
                margin-bottom: 12px;
            }

            h2, h3 {
                margin-bottom: 12px;
            }

            p {
                margin-bottom: 10px;
            }
        </style>
        """
            .trimIndent()
}
