package com.klaver.notes.desktop.ardoise.generator

/**
 * Dimensions, valeurs entières et booléennes d'Ardoise (`<dimen>`, `<item type="dimen">`,
 * `<integer>`, `<bool>` de tous les fichiers `ardoise_*.xml`) vers `ArdoiseDimens.kt` :
 * - `ArdoiseDimens`, `ArdoiseIntegers`, `ArdoiseBools` : les valeurs identiques en clair et en
 *   sombre ;
 * - `ArdoiseModeTokens.Light` / `.Dark` : celles que `values-night` redéfinit.
 */
class DimensGenerator(private val sources: ArdoiseSources, private val packageName: String) {
    private val kinds = setOf("dimen", "integer", "bool")

    private fun ValueResource.isValue() = type in kinds

    private fun String.token() = removePrefix("ardoise_").toCamelCase()

    /** Type Kotlin et littéral d'une valeur. */
    private fun kotlinValue(resource: ValueResource): Pair<String, String> {
        val text = resource.text
        return when (resource.type) {
            "integer" ->
                "Int" to
                    (text.toIntOrNull()?.toString()
                        ?: throw GenerationException("Entier non reconnu : $resource"))
            "bool" ->
                "Boolean" to
                    when (text) {
                        "true",
                        "false" -> text
                        else -> throw GenerationException("Booléen non reconnu : $resource")
                    }
            else ->
                if (resource.element.getAttribute("format") == "float") {
                    "Float" to floatLiteral(text, resource)
                } else {
                    val match =
                        DIMEN.matchEntire(text)
                            ?: throw GenerationException(
                                "Dimension non reconnue « $text » ($resource)"
                            )
                    val (number, unit) = match.destructured
                    val value = number.toBigDecimal().stripTrailingZeros().toPlainString()
                    when (unit) {
                        "dp",
                        "dip" -> "Dp" to "$value.dp"
                        "sp" -> "TextUnit" to "$value.sp"
                        else ->
                            throw GenerationException(
                                "Unité non gérée sur le PC « $unit » ($resource)"
                            )
                    }
                }
        }
    }

    fun generate(): KotlinFile {
        val defaults = sources.defaults.filter { it.isValue() }
        val night = sources.night.filter { it.isValue() }
        val defaultsByName = defaults.associateBy { it.name }
        sources.night
            .filterNot { it.isValue() || it.type == "color" }
            .firstOrNull()
            ?.let { throw GenerationException("Ressource sombre non gérée : $it") }
        night.forEach { resource ->
            val default =
                defaultsByName[resource.name]
                    ?: throw GenerationException("$resource n'existe qu'en sombre")
            if (kotlinValue(default).first != kotlinValue(resource).first) {
                throw GenerationException("$resource n'a pas le type de sa valeur par défaut")
            }
        }
        val modeNames = night.map { it.name }.toSet()
        val nightByName = night.associateBy { it.name }
        (defaults + night).forEach { sources.use(it) }

        val file =
            KotlinFile(
                packageName,
                "ArdoiseDimens.kt",
                listOf(
                    "commons/src/main/res/values{,-night}/ardoise_{dimens,type,integers,bools}.xml"
                ),
            )
        file.import(
            "androidx.compose.runtime.Immutable",
            "androidx.compose.ui.unit.Dp",
            "androidx.compose.ui.unit.TextUnit",
            "androidx.compose.ui.unit.dp",
            "androidx.compose.ui.unit.sp",
        )
        val static = defaults.filter { it.name !in modeNames }
        val objects =
            listOf(
                Triple(
                    "ArdoiseDimens",
                    "Dimensions d'Ardoise (dp, sp, opacités), identiques en clair et en sombre.",
                    "dimen",
                ),
                Triple(
                    "ArdoiseIntegers",
                    "Valeurs entières d'Ardoise (durées en ms, graisses).",
                    "integer",
                ),
                Triple(
                    "ArdoiseBools",
                    "Valeurs booléennes d'Ardoise identiques en clair et en sombre.",
                    "bool",
                ),
            )
        objects.forEach { (objectName, doc, type) ->
            val members = static.filter { it.type == type }
            if (members.isEmpty()) return@forEach
            file.line(kdoc(doc, ""))
            file.line("object $objectName {")
            members.forEach { resource ->
                val (kotlinType, literal) = kotlinValue(resource)
                val modifier =
                    if (kotlinType == "Int" || kotlinType == "Boolean") "const val" else "val"
                file.line(kdoc(describe(resource)))
                file.line("    $modifier ${resource.name.token()}: $kotlinType = $literal")
                file.line()
            }
            file.line("}")
            file.line()
        }

        val modeMembers = defaults.filter { it.name in modeNames }
        file.line(
            kdoc(
                "Valeurs d'Ardoise qui changent entre le thème clair et le thème sombre (`values-night`).",
                "",
            )
        )
        file.line("@Immutable")
        file.line("class ArdoiseModeTokens(")
        modeMembers.forEach { resource ->
            file.line(kdoc(describe(resource)))
            file.line("    val ${resource.name.token()}: ${kotlinValue(resource).first},")
        }
        file.line(") {")
        file.line("    companion object {")
        listOf("Light" to false, "Dark" to true).forEach { (instance, isDark) ->
            file.line("        val $instance =")
            file.line("            ArdoiseModeTokens(")
            modeMembers.forEach { resource ->
                val source = if (isDark) nightByName.getValue(resource.name) else resource
                file.line(
                    "                ${resource.name.token()} = ${kotlinValue(source).second},"
                )
            }
            file.line("            )")
            file.line()
        }
        file.line("    }")
        file.line("}")
        return file
    }

    private fun describe(resource: ValueResource): String =
        listOfNotNull(
                resource.name,
                resource.comment?.takeIf { !it.contains('\n') && it.length < COMMENT_MAX },
            )
            .joinToString(" : ")

    private companion object {
        val DIMEN = Regex("""(-?[0-9]+(?:\.[0-9]+)?)([a-z]+)""")
        const val COMMENT_MAX = 160
    }
}
