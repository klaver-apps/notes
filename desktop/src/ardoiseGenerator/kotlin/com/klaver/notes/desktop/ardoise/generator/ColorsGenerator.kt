package com.klaver.notes.desktop.ardoise.generator

/**
 * Couleurs d'Ardoise (`ardoise_colors.xml` clair et sombre, `ardoise_accent_seeds.xml`) vers
 * `ArdoiseColorTokens.kt` :
 * - les couleurs neutres (surfaces, textes, statuts…) et leur variante `_hc` (contraste élevé) ;
 * - les rôles d'accent : ceux que Commons lie au schéma dynamique du téléphone
 *   (`@android:color/system_*`) n'existent pas sur le PC, seuls les préréglages
 *   (`ardoise_<préréglage>_<rôle>`) sont générés ;
 * - les alias (`@color/ardoise_…`) deviennent des propriétés calculées.
 */
class ColorsGenerator(private val sources: ArdoiseSources, private val packageName: String) {
    private sealed interface ColorValue {
        data class Literal(val argb: Long) : ColorValue

        data class System(val name: String) : ColorValue
    }

    private val colorsFile = "ardoise_colors.xml"
    private val light = sources.file("values", colorsFile).associateBy { it.name }
    private val dark = sources.file("values-night", colorsFile).associateBy { it.name }

    private fun raw(name: String, isDark: Boolean): ValueResource =
        (if (isDark) dark[name] else null)
            ?: light[name]
            ?: throw GenerationException("Couleur inconnue : $name")

    private fun resolve(name: String, isDark: Boolean, depth: Int = 0): ColorValue {
        if (depth > MAX_ALIAS_DEPTH) throw GenerationException("Alias de couleur en boucle : $name")
        val value = raw(name, isDark).text
        return when {
            value.startsWith("@color/") -> resolve(value.removePrefix("@color/"), isDark, depth + 1)
            value.startsWith("@android:color/") ->
                ColorValue.System(value.removePrefix("@android:color/"))
            else -> ColorValue.Literal(parseColor(value, raw(name, isDark)))
        }
    }

    private fun literal(name: String, isDark: Boolean): Long =
        when (val value = resolve(name, isDark)) {
            is ColorValue.Literal -> value.argb
            is ColorValue.System ->
                throw GenerationException(
                    "$name dépend d'une couleur du système Android (${value.name}), absente du PC"
                )
        }

    private fun String.token() = removePrefix(PREFIX)

    fun generate(): KotlinFile {
        (light.values + dark.values).forEach {
            if (it.type != "color")
                throw GenerationException("Ressource inattendue dans $colorsFile : $it")
        }
        val names = light.keys.toList()
        dark.keys
            .firstOrNull { it !in light }
            ?.let { throw GenerationException("$it n'existe qu'en thème sombre ($colorsFile)") }

        // Rôles d'accent : liés directement au schéma dynamique du téléphone dans Commons
        val roles =
            names
                .filter { light.getValue(it).text.startsWith("@android:color/") }
                .map { it.token() }
        if (roles.isEmpty())
            throw GenerationException("Aucun rôle d'accent trouvé dans $colorsFile")
        // Préréglages : préfixes P tels que ardoise_P_<rôle> existe pour chaque rôle
        val presets =
            names
                .mapNotNull { name ->
                    val first = roles.first()
                    if (name.endsWith("_$first") && name != PREFIX + first) {
                        name.token().removeSuffix("_$first")
                    } else null
                }
                .filter { preset -> roles.all { role -> "$PREFIX${preset}_$role" in light } }
                .distinct()
        if (presets.isEmpty())
            throw GenerationException("Aucun préréglage d'accent trouvé dans $colorsFile")

        val roleNames = roles.map { PREFIX + it }.toSet()
        val presetNames =
            presets
                .flatMap { preset ->
                    roles.flatMap { role ->
                        listOf("$PREFIX${preset}_$role", "$PREFIX${preset}_${role}_hc")
                    }
                }
                .toSet()
        val roleAliases = names.filter { name ->
            name !in roleNames && light.getValue(name).text.removePrefix("@color/$PREFIX") in roles
        }
        val neutrals = names.filter {
            it !in roleNames && it !in presetNames && it !in roleAliases && !it.endsWith(HC_SUFFIX)
        }
        names
            .filter { it.endsWith(HC_SUFFIX) && it !in presetNames }
            .forEach { hc ->
                if (hc.removeSuffix(HC_SUFFIX) !in neutrals) {
                    throw GenerationException("Variante contrastée sans couleur standard : $hc")
                }
            }

        // Alias neutres : même alias en clair et en sombre, variante _hc alignée
        val neutralAliases =
            neutrals
                .associateWith { name -> aliasTarget(name) }
                .filterValues { it != null }
                .mapValues { it.value!! }
        val fields = neutrals.filter { it !in neutralAliases }

        // Couleurs sources des préréglages
        val seeds = sources.file("values", "ardoise_accent_seeds.xml")
        val seedByPreset = seeds.associate { seed ->
            if (seed.type != "color" || !seed.name.startsWith("${PREFIX}seed_")) {
                throw GenerationException(
                    "Ressource inattendue dans ardoise_accent_seeds.xml : $seed"
                )
            }
            val preset = seed.name.removePrefix("${PREFIX}seed_")
            if (preset !in presets)
                throw GenerationException("Couleur source sans préréglage : $seed")
            sources.use(seed)
            preset to parseColor(seed.text, seed)
        }

        (light.values + dark.values).forEach { sources.use(it) }

        val file =
            KotlinFile(
                packageName,
                "ArdoiseColorTokens.kt",
                listOf(
                    "commons/src/main/res/values/$colorsFile",
                    "commons/src/main/res/values-night/$colorsFile",
                    "commons/src/main/res/values/ardoise_accent_seeds.xml",
                ),
            )
        file.import("androidx.compose.runtime.Immutable", "androidx.compose.ui.graphics.Color")

        // Rôles d'accent
        file.line(kdoc("Les rôles d'accent d'Ardoise (${roles.joinToString { PREFIX + it }}).", ""))
        file.line("@Immutable")
        file.line("data class ArdoiseAccentRoles(")
        roles.forEach { file.line("    val ${it.toCamelCase()}: Color,") }
        file.line(")")
        file.line()

        // Préréglages
        file.line(
            kdoc(
                "Préréglages d'accent d'Ardoise. L'accent du fond d'écran du téléphone (rôles `@android:color/system_*` dans Commons) n'existe pas sur le PC.",
                "",
            )
        )
        file.line("enum class ArdoiseAccent(")
        file.line(
            kdoc(
                "Couleur source du préréglage (`ardoise_seed_*`), `null` pour des valeurs fixes du design system."
            )
        )
        file.line("    val seed: Color?,")
        file.line(") {")
        presets.forEachIndexed { index, preset ->
            val seed = seedByPreset[preset]?.let { colorLiteral(it) } ?: "null"
            val end = if (index == presets.lastIndex) ";" else ","
            file.line("    ${preset.toPascalCase()}($seed)$end")
        }
        file.line()
        file.line(kdoc("Les rôles d'accent du préréglage pour un thème."))
        file.line("    fun roles(isDark: Boolean, isHighContrast: Boolean): ArdoiseAccentRoles =")
        file.line("        when (this) {")
        presets.forEach { preset ->
            file.line("            ${preset.toPascalCase()} ->")
            file.line("                when {")
            MODES.forEach { (isDark, isHc) ->
                val args =
                    roles.joinToString(", ") { role ->
                        val base = "$PREFIX${preset}_$role"
                        val name =
                            if (isHc && "$base$HC_SUFFIX" in light) "$base$HC_SUFFIX" else base
                        "${role.toCamelCase()} = ${colorLiteral(literal(name, isDark))}"
                    }
                file.line(
                    "                    isDark == $isDark && isHighContrast == $isHc -> ArdoiseAccentRoles($args)"
                )
            }
            file.line("                    else -> error(\"unreachable\")")
            file.line("                }")
        }
        file.line("        }")
        file.line("}")
        file.line()

        // Couleurs du thème
        file.line(
            kdoc(
                "Les couleurs d'Ardoise pour un thème (clair ou sombre, standard ou contrasté) et un accent.",
                "",
            )
        )
        file.line("@Immutable")
        file.line("data class ArdoiseColors(")
        file.line("    val isDark: Boolean,")
        file.line("    val isHighContrast: Boolean,")
        fields.forEach {
            file.line(kdoc(it))
            file.line("    val ${it.token().toCamelCase()}: Color,")
        }
        roles.forEach {
            file.line(kdoc(PREFIX + it))
            file.line("    val ${it.toCamelCase()}: Color,")
        }
        file.line(") {")
        (neutralAliases.entries.map { it.key to it.value } +
                roleAliases.map { it to light.getValue(it).text.removePrefix("@color/") })
            .forEach { (alias, target) ->
                file.line(kdoc("$alias : alias de $target"))
                file.line("    val ${alias.token().toCamelCase()}: Color")
                file.line("        get() = ${target.token().toCamelCase()}")
                file.line()
            }
        file.line("}")
        file.line()
        file.line(
            kdoc("Les couleurs d'Ardoise d'un thème, avec les rôles de l'accent [accent].", "")
        )
        file.line(
            "fun ardoiseColors(isDark: Boolean, isHighContrast: Boolean, accent: ArdoiseAccent): ArdoiseColors {"
        )
        file.line("    val roles = accent.roles(isDark, isHighContrast)")
        file.line("    return when {")
        MODES.forEach { (isDark, isHc) ->
            file.line("        isDark == $isDark && isHighContrast == $isHc ->")
            file.line("            ArdoiseColors(")
            file.line("                isDark = isDark,")
            file.line("                isHighContrast = isHighContrast,")
            fields.forEach { name ->
                val variant = if (isHc && "$name$HC_SUFFIX" in light) "$name$HC_SUFFIX" else name
                file.line(
                    "                ${name.token().toCamelCase()} = ${colorLiteral(literal(variant, isDark))},"
                )
            }
            roles.forEach {
                file.line("                ${it.toCamelCase()} = roles.${it.toCamelCase()},")
            }
            file.line("            )")
        }
        file.line("        else -> error(\"unreachable\")")
        file.line("    }")
        file.line("}")
        return file
    }

    /**
     * La couleur dont [name] est l'alias en clair, en sombre et en contraste élevé, sinon `null`.
     */
    private fun aliasTarget(name: String): String? {
        fun ref(resource: ValueResource?) =
            resource?.text?.takeIf { it.startsWith("@color/") }?.removePrefix("@color/")
        val target = ref(light[name]) ?: return null
        if (dark[name] != null && ref(dark[name]) != target) return null
        val hc = name + HC_SUFFIX
        if (hc in light) {
            val expected = if (target + HC_SUFFIX in light) target + HC_SUFFIX else target
            if (ref(light[hc]) != expected) return null
            if (dark[hc] != null && ref(dark[hc]) != expected) return null
        } else if (target + HC_SUFFIX in light) {
            return null
        }
        return target
    }

    private companion object {
        const val PREFIX = "ardoise_"
        const val HC_SUFFIX = "_hc"
        const val MAX_ALIAS_DEPTH = 8

        /** (sombre, contraste élevé) */
        val MODES = listOf(false to false, false to true, true to false, true to true)
    }
}
