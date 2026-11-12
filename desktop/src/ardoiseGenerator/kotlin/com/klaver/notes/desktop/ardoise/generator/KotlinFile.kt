package com.klaver.notes.desktop.ardoise.generator

import java.io.File

/** Un fichier Kotlin généré : en-tête, imports triés, corps. */
class KotlinFile(
    private val packageName: String,
    val fileName: String,
    /** Les sources (chemins relatifs à `../commons` ou au dépôt) dont le fichier est tiré. */
    private val sources: List<String>,
) {
    private val imports = sortedSetOf<String>()
    private val body = StringBuilder()

    fun import(vararg names: String) {
        imports += names
    }

    fun line(text: String = "") {
        body.append(text).append('\n')
    }

    fun render(): String = buildString {
        append(
            "// Généré par la tâche Gradle :desktop:generateArdoise : ne pas modifier à la main.\n"
        )
        append("// Sources : ${sources.joinToString(", ")}\n")
        append("@file:Suppress(\"ktlint\", \"MagicNumber\", \"MaxLineLength\", \"unused\")\n\n")
        append("package $packageName\n\n")
        imports.forEach { append("import $it\n") }
        if (imports.isNotEmpty()) append('\n')
        append(body.toString().trimEnd()).append('\n')
    }

    fun writeTo(directory: File) {
        val target = File(directory, packageName.replace('.', '/') + "/" + fileName)
        target.parentFile.mkdirs()
        target.writeText(render())
    }
}

/**
 * Un commentaire KDoc sur une ligne (ou plusieurs), sans `*` + `/` qui fermerait le commentaire.
 */
fun kdoc(text: String, indent: String = "    "): String {
    val lines =
        text
            .replace("*/", "* /")
            .replace("/*", "/ *")
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    return if (lines.size == 1) "$indent/** ${lines[0]} */"
    else
        lines.joinToString("\n", prefix = "$indent/**\n", postfix = "\n$indent */") {
            "$indent * $it"
        }
}
