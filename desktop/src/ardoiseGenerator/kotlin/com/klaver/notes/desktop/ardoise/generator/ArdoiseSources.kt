package com.klaver.notes.desktop.ardoise.generator

import java.io.File

/**
 * The design resources of Commons (`res/values…/ardoise_*.xml`), and the tracking of what the
 * generators made of them. At the end, any resource neither translated nor left out with a reason
 * makes the generation fail: an addition or a change of the design in Commons cannot be silently
 * forgotten on the computer.
 */
class ArdoiseSources(val resDir: File) {
    /** Qualifiers the generator can handle. */
    private val knownQualifiers = setOf("values", "values-night")

    /** All the resources, by qualifier (`values`, `values-night`). */
    val byQualifier: Map<String, List<ValueResource>>

    private val handled = mutableMapOf<ValueResource, String?>()

    init {
        if (!resDir.isDirectory) throw GenerationException("Dossier de ressources absent : $resDir")
        val dirs =
            resDir
                .listFiles { file -> file.isDirectory && file.name.startsWith("values") }
                .orEmpty()
                .filter { dir -> dir.listFiles().orEmpty().any { it.isArdoiseFile() } }
        val unknown = dirs.map { it.name }.filter { it !in knownQualifiers }
        if (unknown.isNotEmpty()) {
            throw GenerationException(
                "Ressources Ardoise sous un qualificatif non géré par le générateur : $unknown"
            )
        }
        byQualifier = dirs.associate { dir ->
            dir.name to
                dir.listFiles()
                    .orEmpty()
                    .filter { it.isArdoiseFile() }
                    .sortedBy { it.name }
                    .flatMap { readValues(it) }
        }
    }

    private fun File.isArdoiseFile() =
        isFile && name.startsWith("ardoise_") && name.endsWith(".xml")

    val defaults: List<ValueResource>
        get() = byQualifier.getValue("values")

    val night: List<ValueResource>
        get() = byQualifier["values-night"].orEmpty()

    /** Resources of a file (`ardoise_colors.xml`) for a qualifier. */
    fun file(qualifier: String, fileName: String): List<ValueResource> =
        byQualifier[qualifier].orEmpty().filter { it.file.name == fileName }

    /** Marks a resource as translated into Kotlin. */
    fun use(resource: ValueResource) {
        handled[resource] = null
    }

    /** Marks a resource as deliberately left out, with the reason (shown in the report). */
    fun skip(resource: ValueResource, reason: String) {
        handled[resource] = reason
    }

    /** Checks that each resource was translated or left out; returns the reasons for exclusions. */
    fun checkAllHandled(): Map<String, Int> {
        val missing = byQualifier.values.flatten().filter { it !in handled }
        if (missing.isNotEmpty()) {
            throw GenerationException(
                "Ressources Ardoise de Commons non traduites pour le PC (adapter le générateur " +
                    "desktop/src/ardoiseGenerator) :\n" +
                    missing.joinToString("\n") { "  - $it" }
            )
        }
        return handled.values.filterNotNull().groupingBy { it }.eachCount()
    }
}
