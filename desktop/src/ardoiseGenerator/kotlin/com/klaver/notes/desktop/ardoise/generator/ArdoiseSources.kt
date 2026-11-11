package com.klaver.notes.desktop.ardoise.generator

import java.io.File

/**
 * Les ressources Ardoise de Commons (`res/values…/ardoise_*.xml`), et le suivi de ce que les
 * générateurs en ont fait. À la fin, toute ressource ni traduite ni écartée avec une raison fait
 * échouer la génération : un ajout ou un changement d'Ardoise dans Commons ne peut pas être oublié
 * en silence sur le PC.
 */
class ArdoiseSources(val resDir: File) {
    /** Qualificatifs que le générateur sait traiter. */
    private val knownQualifiers = setOf("values", "values-night")

    /** Toutes les ressources, par qualificatif (`values`, `values-night`). */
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

    /** Ressources d'un fichier (`ardoise_colors.xml`) pour un qualificatif. */
    fun file(qualifier: String, fileName: String): List<ValueResource> =
        byQualifier[qualifier].orEmpty().filter { it.file.name == fileName }

    /** Marque une ressource comme traduite en Kotlin. */
    fun use(resource: ValueResource) {
        handled[resource] = null
    }

    /**
     * Marque une ressource comme volontairement écartée, avec la raison (affichée dans le rapport).
     */
    fun skip(resource: ValueResource, reason: String) {
        handled[resource] = reason
    }

    /** Vérifie que chaque ressource a été traduite ou écartée ; renvoie les raisons des écarts. */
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
