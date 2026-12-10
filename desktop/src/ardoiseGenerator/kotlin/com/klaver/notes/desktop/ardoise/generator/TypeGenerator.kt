package com.klaver.notes.desktop.ardoise.generator

import java.io.File

/**
 * Ardoise typography (`ardoise_type.xml`: `TextAppearance.Ardoise*` styles; `font/<family>.xml`) to
 * `ArdoiseTypeTokens.kt`: `ArdoiseTextStyles` (one `TextStyle` per style, inheritance resolved) and
 * `ardoiseFontFamily()` (font of Commons copied into the Compose resources, never copied into the
 * repository).
 */
class TypeGenerator(
    private val sources: ArdoiseSources,
    private val packageName: String,
    private val resPackage: String,
    /** Other resource folders searched for the font files, after the one of [sources]. */
    private val extraRes: List<File> = emptyList(),
) {
    private class Style(val name: String, val parent: String?, val items: Map<String, String>)

    /** Style attributes with no equivalent in a `TextStyle`: the colour is set by the component. */
    private val ignoredItems = setOf("android:textColor")

    /** Font files to copy into the Compose resources (`font/`). */
    val fontFiles = mutableListOf<File>()

    fun generate(): KotlinFile {
        val resources = sources.file("values", "ardoise_type.xml").filter { it.type == "style" }
        val styles = resources.map { resource ->
            if (!resource.name.startsWith(BASE))
                throw GenerationException("Style inattendu dans ardoise_type.xml : $resource")
            val items =
                resource.element.childElements().associate { item ->
                    if (item.tagName != "item")
                        throw GenerationException("Élément inattendu dans $resource")
                    item.getAttribute("name") to item.textContent.trim()
                }
            sources.use(resource)
            Style(resource.name, resource.element.getAttribute("parent").ifEmpty { null }, items)
        }
        val byName = styles.associateBy { it.name }

        fun resolved(style: Style): Map<String, String> {
            val parentName =
                style.parent ?: style.name.substringBeforeLast('.', "").takeIf { it.isNotEmpty() }
            val parent = parentName?.let { byName[it] }
            if (parentName != null && parent == null && style.name != BASE) {
                throw GenerationException("Style parent inconnu ${style.parent} pour ${style.name}")
            }
            return (parent?.let { resolved(it) } ?: emptyMap()) + style.items
        }

        val file =
            KotlinFile(
                packageName,
                "ArdoiseTypeTokens.kt",
                listOf(
                    "commons/src/main/res/values/ardoise_type.xml",
                    "commons/src/main/res/font/",
                ),
            )
        file.import(
            "androidx.compose.runtime.Composable",
            "androidx.compose.runtime.Immutable",
            "androidx.compose.ui.text.TextStyle",
            "androidx.compose.ui.text.font.FontFamily",
            "androidx.compose.ui.text.font.FontWeight",
            "androidx.compose.ui.unit.em",
        )

        val families = mutableSetOf<String>()
        val properties = styles.map { style -> propertyName(style.name) to style }
        file.line(
            kdoc(
                "Les styles de texte d'Ardoise (`TextAppearance.Ardoise*` de Commons), avec la police du thème.",
                "",
            )
        )
        file.line("@Immutable")
        file.line("class ArdoiseTextStyles(")
        properties.forEach { (property, style) ->
            file.line(kdoc(style.name))
            file.line("    val $property: TextStyle,")
        }
        file.line(") {")
        properties.forEach { (property, style) ->
            if (resolved(style)["android:textAllCaps"] == "true") {
                file.line(kdoc("${style.name} s'affiche en capitales (`android:textAllCaps`)."))
                file.line("    val ${property}AllCaps: Boolean")
                file.line("        get() = true")
                file.line()
            }
        }
        file.line("}")
        file.line()
        file.line(
            kdoc(
                "Les styles de texte d'Ardoise dans la famille [fontFamily] (voir [ardoiseFontFamily]).",
                "",
            )
        )
        file.line("fun ardoiseTextStyles(fontFamily: FontFamily): ArdoiseTextStyles =")
        file.line("    ArdoiseTextStyles(")
        properties.forEach { (property, style) ->
            val items = resolved(style)
            val args = mutableListOf("fontFamily = fontFamily")
            items.forEach { (name, value) ->
                when (name) {
                    "android:fontFamily",
                    "fontFamily" -> families += value.removePrefix("@font/")
                    "android:textSize" -> args += "fontSize = ${dimen(value, style)}"
                    "android:lineHeight",
                    "lineHeight" ->
                        if (args.none { it.startsWith("lineHeight") })
                            args += "lineHeight = ${dimen(value, style)}"
                    "android:textFontWeight" ->
                        args += "fontWeight = FontWeight(${integer(value, style)})"
                    "android:letterSpacing" ->
                        args +=
                            "letterSpacing = ${floatLiteral(value, style.name).removeSuffix("f")}.em"
                    "android:textAllCaps" -> Unit
                    in ignoredItems -> Unit
                    else ->
                        throw GenerationException(
                            "Attribut de style non géré « $name » (${style.name})"
                        )
                }
            }
            if (items.keys.none { it.endsWith("fontFamily") })
                throw GenerationException("${style.name} sans police")
            file.line("        $property = TextStyle(${args.joinToString(", ")}),")
        }
        file.line("    )")
        file.line()

        if (families.size != 1)
            throw GenerationException("Ardoise doit avoir une seule famille de polices : $families")
        writeFontFamily(file, families.single())
        return file
    }

    private fun writeFontFamily(file: KotlinFile, family: String) {
        val fontXml = File(sources.resDir, "font/$family.xml")
        val root = parseXml(fontXml).documentElement
        if (root.tagName != "font-family")
            throw GenerationException("Pas une famille de polices : $fontXml")
        file.import(
            "$resPackage.Res",
            "org.jetbrains.compose.resources.Font",
            "androidx.compose.ui.text.font.FontStyle",
            "androidx.compose.ui.text.font.FontVariation",
        )
        file.line(
            kdoc(
                "La famille de polices d'Ardoise (`@font/$family` de Commons), une entrée par graisse déclarée.",
                "",
            )
        )
        file.line("@Composable")
        file.line("fun ardoiseFontFamily(): FontFamily =")
        file.line("    FontFamily(")
        root.childElements().forEach { font ->
            val attributes = font.attributeMap()
            val known =
                setOf(
                    "android:font",
                    "android:fontStyle",
                    "android:fontWeight",
                    "android:fontVariationSettings",
                )
            attributes.keys
                .firstOrNull { it !in known }
                ?.let {
                    throw GenerationException("Attribut de police non géré « $it » ($fontXml)")
                }
            val fontName =
                attributes["android:font"]?.removePrefix("@font/")
                    ?: throw GenerationException("Police sans fichier ($fontXml)")
            val fontFile =
                (listOf(sources.resDir) + extraRes)
                    .flatMap { File(it, "font").listFiles().orEmpty().toList() }
                    .firstOrNull {
                        it.nameWithoutExtension == fontName && it.extension in setOf("ttf", "otf")
                    } ?: throw GenerationException("Fichier de police introuvable : $fontName")
            if (fontFile !in fontFiles) fontFiles += fontFile
            file.import("$resPackage.$fontName")
            val weight = attributes["android:fontWeight"] ?: "400"
            val style =
                if (attributes["android:fontStyle"] == "italic") "FontStyle.Italic"
                else "FontStyle.Normal"
            val variations =
                attributes["android:fontVariationSettings"]
                    ?.split(',')
                    ?.map { setting ->
                        val match =
                            VARIATION.matchEntire(setting.trim())
                                ?: throw GenerationException(
                                    "Variation non reconnue « $setting » ($fontXml)"
                                )
                        val (axis, value) = match.destructured
                        "FontVariation.Setting(\"$axis\", ${floatLiteral(value, fontXml)})"
                    }
                    .orEmpty()
            file.line("        Font(")
            file.line("            Res.font.$fontName,")
            file.line("            weight = FontWeight($weight),")
            file.line("            style = $style,")
            file.line(
                "            variationSettings = FontVariation.Settings(${variations.joinToString(", ")}),"
            )
            file.line("        ),")
        }
        file.line("    )")
    }

    private fun dimen(value: String, style: Style): String =
        when {
            value.startsWith("@dimen/") -> {
                val name = value.removePrefix("@dimen/")
                if (sources.defaults.none { it.name == name && it.type == "dimen" })
                    throw GenerationException("Dimension inconnue $value (${style.name})")
                "ArdoiseDimens.${name.removePrefix("ardoise_").toCamelCase()}"
            }
            else -> throw GenerationException("Taille non gérée $value (${style.name})")
        }

    private fun integer(value: String, style: Style): String =
        when {
            value.startsWith("@integer/") -> {
                val name = value.removePrefix("@integer/")
                if (sources.defaults.none { it.name == name && it.type == "integer" })
                    throw GenerationException("Entier inconnu $value (${style.name})")
                "ArdoiseIntegers.${name.removePrefix("ardoise_").toCamelCase()}"
            }
            value.toIntOrNull() != null -> value
            else -> throw GenerationException("Graisse non gérée $value (${style.name})")
        }

    /**
     * `TextAppearance.Ardoise` → `base`, `TextAppearance.Ardoise.Body.Emphasis` → `bodyEmphasis`.
     */
    private fun propertyName(style: String): String =
        if (style == BASE) "base"
        else
            style
                .removePrefix("$BASE.")
                .split('.')
                .joinToString("") { it }
                .replaceFirstChar { it.lowercase() }

    private companion object {
        const val BASE = "TextAppearance.Ardoise"
        val VARIATION = Regex("""'([a-zA-Z]{4})'\s+(-?[0-9.]+)""")
    }
}
