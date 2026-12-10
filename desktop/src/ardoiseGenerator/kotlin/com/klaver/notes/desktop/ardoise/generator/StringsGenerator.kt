package com.klaver.notes.desktop.ardoise.generator

import java.io.File
import org.w3c.dom.Element

/**
 * Strings and translations of Notes (and those of Commons that Notes uses) to the Compose resources
 * (`composeResources/values…/strings.xml`), read by `stringResource(Res.string.…)`.
 *
 * - All the strings of Notes (`android/src/main/res/values…/`), in all its languages.
 * - The strings of Commons cited by the code or the resources of Notes Android, or by the code of
 *   the computer (`R.string.x`, `@string/x`, `Res.string.x`…), in the languages of Notes. As on
 *   Android, a string of Notes wins over the one of Commons with the same name.
 * - The text is the one Android shows (quotes, `\'` escapes, spaces); the unnumbered formats (`%s`)
 *   become numbered (`%1$s`), the only form Compose replaces.
 */
class StringsGenerator(
    private val notesResDir: File,
    private val commonsResDir: File,
    private val scanDirs: List<File>,
    /** Resource folders of other Commons modules (`:credits`), read as part of Commons. */
    private val extraResDirs: List<File> = emptyList(),
) {
    private class Entry(val type: String, val name: String, val element: Element)

    /** Languages of Notes whose translations Commons has under another folder name. */
    private val commonsAliases =
        mapOf(
            "id" to listOf("in"),
            "he" to listOf("iw"),
            "tl" to listOf("fil"),
            "nb" to listOf("nb-rNO"),
            "yi" to listOf("ji"),
        )

    private val stringTypes = setOf("string", "plurals", "string-array")

    /** Number of strings written per qualifier, for the report. */
    val counts = sortedMapOf<String, Int>()

    /** Strings of Notes that hide a string of Commons with the same name (as on Android). */
    val overridden = sortedSetOf<String>()

    fun generate(outputDir: File) {
        val notes = readStrings(notesResDir, requireLanguageQualifiers = true)
        // The Commons module wins over the other modules for a string they both have
        val commons = mutableMapOf<String, MutableMap<String, Entry>>()
        (extraResDirs + commonsResDir).forEach { dir ->
            readStrings(dir, requireLanguageQualifiers = false).forEach { (qualifier, entries) ->
                commons.getOrPut(qualifier) { mutableMapOf() }.putAll(entries)
            }
        }
        val notesDefault =
            notes["values"] ?: throw GenerationException("Notes n'a pas de chaînes par défaut")
        val commonsDefault = commons.getValue("values")

        // "type/name" keys (string/x, plurals/x, string-array/x): as on Android, R.string.x and
        // R.plurals.x are two distinct resources
        val referenced = scanReferences()
        overridden += referenced.filter { it in notesDefault && it in commonsDefault }
        val fromCommons = mutableSetOf<String>()
        val queue = ArrayDeque(referenced.filter { it !in notesDefault && it in commonsDefault })
        while (queue.isNotEmpty()) {
            val key = queue.removeFirst()
            if (!fromCommons.add(key)) continue
            // A string of Commons can cite another one (`@string/…`)
            REFERENCE.findAll(commonsDefault.getValue(key).element.textContent).forEach { match ->
                val target = key(match.groupValues[1], match.groupValues[2])
                if (target !in notesDefault && target in commonsDefault) queue += target
            }
        }

        notes.forEach { (qualifier, notesEntries) ->
            val commonsEntries = mutableMapOf<String, Entry>()
            commonsDirsFor(qualifier).forEach { dir ->
                commons[dir]?.let { commonsEntries.putAll(it) }
            }
            val merged = linkedMapOf<String, Entry>()
            fromCommons.sorted().forEach { key -> commonsEntries[key]?.let { merged[key] = it } }
            merged.putAll(notesEntries)

            fun lookup(key: String): Entry? =
                merged[key]
                    ?: notesDefault[key]
                    ?: commonsDefault[key]?.takeIf { key in fromCommons }

            val xml = StringBuilder("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n")
            xml.append(
                "<!-- Généré par :desktop:generateArdoise depuis les chaînes de Notes et de Commons : ne pas modifier à la main. -->\n"
            )
            xml.append("<resources>\n")
            merged.values.sortedWith(compareBy({ it.name }, { it.type })).forEach { entry ->
                when (entry.type) {
                    "string" ->
                        xml.append(
                            "    <string name=\"${entry.name}\">${encode(text(entry.element, qualifier, ::lookup))}</string>\n"
                        )
                    "plurals" -> {
                        xml.append("    <plurals name=\"${entry.name}\">\n")
                        entry.element.childElements().forEach { item ->
                            if (item.tagName != "item")
                                throw GenerationException(
                                    "Élément inattendu dans plurals/${entry.name}"
                                )
                            xml.append(
                                "        <item quantity=\"${item.getAttribute("quantity")}\">${encode(text(item, qualifier, ::lookup))}</item>\n"
                            )
                        }
                        xml.append("    </plurals>\n")
                    }
                    "string-array" -> {
                        xml.append("    <string-array name=\"${entry.name}\">\n")
                        entry.element.childElements().forEach { item ->
                            xml.append(
                                "        <item>${encode(text(item, qualifier, ::lookup))}</item>\n"
                            )
                        }
                        xml.append("    </string-array>\n")
                    }
                }
            }
            xml.append("</resources>\n")
            val target = File(outputDir, "$qualifier/strings.xml")
            target.parentFile.mkdirs()
            target.writeText(xml.toString())
            counts[qualifier] = merged.size
        }
    }

    /**
     * The languages of the translations of Notes (`NotesLanguages.tags`), as BCP 47 tags (`fr`,
     * `pt-BR`): the language choice of the settings of the computer (sous-étape 14). The default
     * strings (`values`) are in English. To be called after [generate].
     */
    fun languagesFile(packageName: String): KotlinFile {
        val tags =
            listOf("en") +
                counts.keys
                    .filter { it != "values" }
                    .map { it.removePrefix("values-").replace("-r", "-") }
        return KotlinFile(packageName, "NotesLanguages.kt", listOf("android/src/main/res/values*"))
            .apply {
                line(
                    "/** Les langues des chaînes de Notes, en balises BCP 47 (`en` : par défaut). */"
                )
                line("object NotesLanguages {")
                line("    val tags: List<String> =")
                line("        listOf(")
                tags.forEach { line("            \"$it\",") }
                line("        )")
                line("}")
            }
    }

    /** The strings ("type/name") cited by the code and the resources scanned. */
    private fun scanReferences(): Set<String> {
        val keys = mutableSetOf<String>()
        scanDirs.forEach { dir ->
            dir.walkTopDown()
                .filter { it.isFile && it.extension in setOf("kt", "java", "xml") }
                .forEach { file ->
                    SOURCE_REFERENCE.findAll(file.readText()).forEach {
                        keys += key(it.groupValues[1], it.groupValues[2])
                    }
                }
        }
        return keys
    }

    /** The strings of each `values*` folder of a resource folder. */
    private fun readStrings(
        resDir: File,
        requireLanguageQualifiers: Boolean,
    ): Map<String, Map<String, Entry>> =
        resDir
            .listFiles { file ->
                file.isDirectory && (file.name == "values" || file.name.startsWith("values-"))
            }
            .orEmpty()
            .sortedBy { it.name }
            .mapNotNull { dir ->
                val entries =
                    dir.listFiles { file -> file.extension == "xml" }
                        .orEmpty()
                        .sortedBy { it.name }
                        .filter { file ->
                            file.readText().let { text -> stringTypes.any { "<$it " in text } }
                        }
                        .flatMap { readValues(it) }
                        .filter { it.type in stringTypes }
                        .associate {
                            "${it.type}/${it.name}" to Entry(it.type, it.name, it.element)
                        }
                when {
                    entries.isEmpty() -> null
                    dir.name != "values" && !LANGUAGE_QUALIFIER.matches(dir.name) ->
                        if (requireLanguageQualifiers)
                            throw GenerationException(
                                "Chaînes de Notes sous un qualificatif non géré : ${dir.name}"
                            )
                        else null
                    else -> dir.name to entries
                }
            }
            .toMap()

    /** Commons folders for a language of Notes, from the most general to the most specific. */
    private fun commonsDirsFor(qualifier: String): List<String> {
        if (qualifier == "values") return listOf("values")
        val language = qualifier.removePrefix("values-").substringBefore("-r")
        val full = qualifier.removePrefix("values-")
        val languages = listOf(language) + commonsAliases[language].orEmpty()
        val specific =
            if (full != language) listOf(full) + commonsAliases[full].orEmpty() else emptyList()
        return (languages + specific).distinct().map { "values-$it" }
    }

    /** The text shown by Android for a string element, `@string/` references resolved. */
    private fun text(element: Element, qualifier: String, lookup: (String) -> Entry?): String {
        val raw = element.textContent.trim()
        if (raw.startsWith("@string/")) {
            val target =
                lookup("string/" + raw.removePrefix("@string/"))
                    ?: throw GenerationException("Chaîne citée introuvable : $raw ($qualifier)")
            return text(target.element, qualifier, lookup)
        }
        return numberFormats(androidText(raw))
    }

    companion object {
        private val LANGUAGE_QUALIFIER = Regex("""values-[a-z]{2,3}(-r[A-Z]{2})?""")
        private val SOURCE_REFERENCE =
            Regex("""(?:\bR\.|@|\bRes\.)(string|plurals|array)[./]([A-Za-z0-9_]+)""")

        /** Key of a string: `string/x`, `plurals/x`, `string-array/x` (`array` in the code). */
        private fun key(kind: String, name: String) =
            (if (kind == "array") "string-array" else kind) + "/" + name

        private val REFERENCE = Regex("""@(string|plurals|array)/([A-Za-z0-9_]+)""")
        private val UNNUMBERED_FORMAT = Regex("""%(?![0-9]+\$)([sd])""")

        /**
         * The text Android takes from a string (aapt2): quotes removed (and spaces kept between
         * quotes), spaces collapsed elsewhere, escapes `\n`, `\t`, `\uXXXX`, `\'`, `\"`, `\\`,
         * `\@`, `\?`.
         */
        fun androidText(raw: String): String {
            val result = StringBuilder()
            var quoted = false
            var lastSpace = false
            var index = 0
            while (index < raw.length) {
                val char = raw[index]
                when {
                    char == '\\' && index + 1 < raw.length -> {
                        val next = raw[index + 1]
                        index += 2
                        when (next) {
                            'n' -> result.append('\n')
                            't' -> result.append('\t')
                            'u' -> {
                                val hex = raw.substring(index, minOf(index + 4, raw.length))
                                val code = hex.toIntOrNull(16)
                                if (hex.length != 4 || code == null)
                                    throw GenerationException("Échappement \\u invalide : $raw")
                                result.append(code.toChar())
                                index += 4
                            }
                            else -> result.append(next)
                        }
                        lastSpace = false
                        continue
                    }
                    char == '"' -> quoted = !quoted
                    char.isWhitespace() && !quoted -> {
                        if (!lastSpace) result.append(' ')
                        lastSpace = true
                        index++
                        continue
                    }
                    else -> result.append(char)
                }
                lastSpace = false
                index++
            }
            return result.toString()
        }

        /** Unnumbered `%s` / `%d` → `%1$s`, `%2$d`… (Compose only replaces numbered formats). */
        fun numberFormats(text: String): String {
            if (!UNNUMBERED_FORMAT.containsMatchIn(text)) return text
            if (Regex("""%[0-9]+\$""").containsMatchIn(text))
                throw GenerationException("Formats numérotés et non numérotés mêlés : $text")
            var position = 0
            return UNNUMBERED_FORMAT.replace(text) { match ->
                "%${++position}\$${match.groupValues[1]}"
            }
        }

        /** Writes a text for Compose (which decodes `\n`, `\t`, `\\`, `\uXXXX`) in XML. */
        fun encode(text: String): String {
            if ('\\' in text)
                throw GenerationException(
                    "Barre oblique inverse non gérée par les ressources Compose : $text"
                )
            return text
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\n", "\\n")
                .replace("\t", "\\t")
        }
    }
}
