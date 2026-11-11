package com.klaver.notes.desktop.ardoise.generator

import java.io.File
import org.w3c.dom.Element

/**
 * Icônes d'Ardoise (vector drawables `ardoise_ic_*.xml` de Commons et de Notes) vers
 * `ArdoiseIcons.kt` (des `ImageVector`, blancs et teintés à l'usage comme sur Android), et alias
 * d'icônes de Notes (`values/ardoise_icon_aliases.xml` de Notes) vers `NotesIcons.kt`.
 */
class IconsGenerator(
    private val sources: ArdoiseSources,
    private val notesResDir: File,
    private val packageName: String,
) {
    private val prefix = "ardoise_ic_"

    private fun iconFiles(resDir: File): List<File> {
        resDir
            .listFiles { file ->
                file.isDirectory && file.name.startsWith("drawable") && file.name != "drawable"
            }
            .orEmpty()
            .firstOrNull { dir -> dir.listFiles().orEmpty().any { it.name.startsWith(prefix) } }
            ?.let {
                throw GenerationException("Icônes Ardoise sous un qualificatif non géré : $it")
            }
        return File(resDir, "drawable")
            .listFiles { file -> file.name.startsWith(prefix) && file.extension == "xml" }
            .orEmpty()
            .sortedBy { it.name }
    }

    fun generateIcons(): KotlinFile {
        val commons = iconFiles(sources.resDir)
        val notes = iconFiles(notesResDir)
        val duplicates = commons.map { it.name }.intersect(notes.map { it.name }.toSet())
        if (duplicates.isNotEmpty())
            throw GenerationException(
                "Icônes de Notes qui masquent celles de Commons : $duplicates"
            )
        val all = (commons + notes).sortedBy { it.name }

        val file =
            KotlinFile(
                packageName,
                "ArdoiseIcons.kt",
                listOf(
                    "commons/src/main/res/drawable/ardoise_ic_*.xml",
                    "android/src/main/res/drawable/ardoise_ic_*.xml",
                ),
            )
        file.import(
            "androidx.compose.ui.graphics.Color",
            "androidx.compose.ui.graphics.PathFillType",
            "androidx.compose.ui.graphics.SolidColor",
            "androidx.compose.ui.graphics.vector.ImageVector",
            "androidx.compose.ui.graphics.vector.addPathNodes",
            "androidx.compose.ui.graphics.vector.group",
            "androidx.compose.ui.unit.dp",
        )
        file.line(
            kdoc(
                "Icônes d'Ardoise (Material Symbols Outlined de Commons, et celles propres à Notes) : symboles blancs, teintés à l'usage (`Icon(tint = …)`).",
                "",
            )
        )
        file.line("object ArdoiseIcons {")
        all.forEach { xml ->
            val name = xml.nameWithoutExtension.removePrefix(prefix)
            file.line(kdoc(xml.nameWithoutExtension))
            file.line("    val ${name.toPascalCase()}: ImageVector by lazy {")
            writeVector(file, xml, name)
            file.line("    }")
            file.line()
        }
        file.line(
            kdoc("Toutes les icônes, par nom (`check`, `keep_public_fill`…), pour la galerie.")
        )
        file.line("    val all: Map<String, ImageVector>")
        file.line("        get() =")
        file.line("            mapOf(")
        all.forEach { xml ->
            val name = xml.nameWithoutExtension.removePrefix(prefix)
            file.line("                \"$name\" to ${name.toPascalCase()},")
        }
        file.line("            )")
        file.line("}")
        return file
    }

    private fun writeVector(file: KotlinFile, xml: File, name: String) {
        val root = parseXml(xml).documentElement
        if (root.tagName != "vector") throw GenerationException("Pas un vector drawable : $xml")
        val attributes = root.attributeMap().filterKeys { it != "xmlns:android" }
        val known =
            setOf(
                "android:width",
                "android:height",
                "android:viewportWidth",
                "android:viewportHeight",
                "android:autoMirrored",
            )
        attributes.keys
            .firstOrNull { it !in known }
            ?.let { throw GenerationException("Attribut d'icône non géré « $it » ($xml)") }
        val width = size(attributes["android:width"], xml)
        val height = size(attributes["android:height"], xml)
        val viewportWidth = floatLiteral(attributes["android:viewportWidth"] ?: "", xml)
        val viewportHeight = floatLiteral(attributes["android:viewportHeight"] ?: "", xml)
        val autoMirror = attributes["android:autoMirrored"] == "true"
        file.line("        ImageVector.Builder(")
        file.line("                name = \"$name\",")
        file.line("                defaultWidth = $width,")
        file.line("                defaultHeight = $height,")
        file.line("                viewportWidth = $viewportWidth,")
        file.line("                viewportHeight = $viewportHeight,")
        file.line("                autoMirror = $autoMirror,")
        file.line("            )")
        file.line("            .apply {")
        root.childElements().forEach { writeNode(file, it, xml, "                ") }
        file.line("            }")
        file.line("            .build()")
    }

    private fun writeNode(file: KotlinFile, element: Element, xml: File, indent: String) {
        val attributes = element.attributeMap()
        when (element.tagName) {
            "group" -> {
                val mapping =
                    mapOf(
                        "android:translateX" to "translationX",
                        "android:translateY" to "translationY",
                        "android:scaleX" to "scaleX",
                        "android:scaleY" to "scaleY",
                        "android:rotation" to "rotate",
                        "android:pivotX" to "pivotX",
                        "android:pivotY" to "pivotY",
                    )
                val args = attributes.map { (key, value) ->
                    val parameter =
                        mapping[key]
                            ?: if (key == "android:name")
                                return@map "name = ${stringLiteral(value)}"
                            else
                                throw GenerationException(
                                    "Attribut de groupe non géré « $key » ($xml)"
                                )
                    "$parameter = ${floatLiteral(value, xml)}"
                }
                file.line("${indent}group(${args.joinToString(", ")}) {")
                element.childElements().forEach { writeNode(file, it, xml, "$indent    ") }
                file.line("$indent}")
            }
            "path" -> {
                val known =
                    setOf(
                        "android:pathData",
                        "android:fillColor",
                        "android:fillType",
                        "android:fillAlpha",
                        "android:name",
                    )
                attributes.keys
                    .firstOrNull { it !in known }
                    ?.let { throw GenerationException("Attribut de tracé non géré « $it » ($xml)") }
                val pathData =
                    attributes["android:pathData"]
                        ?: throw GenerationException("Tracé sans pathData ($xml)")
                val fill =
                    when (val color = attributes["android:fillColor"]) {
                        null -> "null"
                        "@android:color/white" -> "SolidColor(Color.White)"
                        else -> "SolidColor(${colorLiteral(parseColor(color, xml))})"
                    }
                val fillType =
                    if (attributes["android:fillType"] == "evenOdd") "PathFillType.EvenOdd"
                    else "PathFillType.NonZero"
                val alpha = attributes["android:fillAlpha"]?.let { floatLiteral(it, xml) } ?: "1f"
                file.line("${indent}addPath(")
                file.line("$indent    pathData = addPathNodes(${stringLiteral(pathData)}),")
                file.line("$indent    pathFillType = $fillType,")
                file.line("$indent    fill = $fill,")
                file.line("$indent    fillAlpha = $alpha,")
                file.line("$indent)")
            }
            else ->
                throw GenerationException("Élément d'icône non géré « ${element.tagName} » ($xml)")
        }
    }

    private fun size(value: String?, xml: File): String =
        when {
            value == null -> throw GenerationException("Icône sans taille ($xml)")
            value.startsWith("@dimen/") -> {
                val name = value.removePrefix("@dimen/")
                if (sources.defaults.none { it.name == name && it.type == "dimen" })
                    throw GenerationException("Dimension inconnue $value ($xml)")
                "ArdoiseDimens.${name.removePrefix("ardoise_").toCamelCase()}"
            }
            value.endsWith("dp") -> "${value.removeSuffix("dp")}.dp"
            else -> throw GenerationException("Taille d'icône non gérée $value ($xml)")
        }

    /**
     * Alias d'icônes de Notes (`add` → `ardoise_ic_add`) : seuls ceux qui visent une icône Ardoise.
     */
    fun generateNotesAliases(): KotlinFile {
        val aliasesFile = File(notesResDir, "values/ardoise_icon_aliases.xml")
        val aliases = readValues(aliasesFile)
        val file =
            KotlinFile(
                packageName,
                "NotesIcons.kt",
                listOf("android/src/main/res/values/ardoise_icon_aliases.xml"),
            )
        file.import("androidx.compose.ui.graphics.vector.ImageVector")
        file.line(
            kdoc(
                "Les icônes de Notes sous leur nom dans l'app Android (`R.drawable.add`…), alias des icônes d'Ardoise.",
                "",
            )
        )
        file.line("object NotesIcons {")
        aliases.forEach { alias ->
            if (alias.type != "drawable") throw GenerationException("Alias inattendu : $alias")
            val target = alias.text.removePrefix("@drawable/")
            if (!target.startsWith(prefix))
                throw GenerationException("Alias d'icône hors d'Ardoise : $alias")
            file.line(kdoc("${alias.name} → $target"))
            file.line("    val ${alias.name.toPascalCase()}: ImageVector")
            file.line("        get() = ArdoiseIcons.${target.removePrefix(prefix).toPascalCase()}")
            file.line()
        }
        file.line("}")

        // Les alias de Commons (ic_*_vector) ne servent qu'aux anciens écrans de Fossify
        sources.file("values", "ardoise_icon_aliases.xml").forEach {
            sources.skip(
                it,
                "alias d'icônes de Commons pour les anciens écrans de Fossify (ic_*_vector)",
            )
        }
        return file
    }
}
