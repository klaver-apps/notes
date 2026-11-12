package com.klaver.notes.desktop.ardoise.generator

import java.io.File
import kotlin.system.exitProcess

/**
 * Générateur d'Ardoise pour l'app PC, lancé par la tâche Gradle `:desktop:generateArdoise`.
 *
 * Lit les sources d'Ardoise dans Commons (`../commons/commons/src/main/res`) et les ressources de
 * Notes (`android/src/main/res`), et écrit :
 * - du Kotlin (`--kotlin-out`) : couleurs, dimensions, valeurs entières et booléennes, typographie,
 *   courbes de mouvement, icônes ;
 * - des ressources Compose (`--resources-out`) : chaînes et traductions, police, et l'icône de
 *   l'app (`files/com.klaver.notes.svg`, depuis l'icône de lancement de Notes :
 *   [AppIconGenerator]).
 *
 * Rien n'est recopié à la main : la sortie est refaite à chaque changement de Commons ou de Notes.
 * Toute ressource Ardoise que le générateur ne sait pas traduire le fait échouer.
 */
class ArdoiseGenerator(private val options: Options) {
    data class Options(
        val commonsRes: File,
        val notesRes: File,
        val scanDirs: List<File>,
        val kotlinOut: File,
        val resourcesOut: File,
        val packageName: String,
        val resPackage: String,
    )

    /** Génère tout ; renvoie un rapport lisible. */
    fun run(): String {
        val sources = ArdoiseSources(options.commonsRes)
        val type = TypeGenerator(sources, options.packageName, options.resPackage)
        val icons = IconsGenerator(sources, options.notesRes, options.packageName)
        val files =
            listOf(
                ColorsGenerator(sources, options.packageName).generate(),
                DimensGenerator(sources, options.packageName).generate(),
                type.generate(),
                MotionGenerator(options.commonsRes, options.packageName).generate(),
                icons.generateIcons(),
                icons.generateNotesAliases(),
            )

        // Thèmes et styles des vues Android : sans équivalent généré, les composants Compose du PC
        // sont écrits à la main ; checkArdoiseSources signale tout changement de ces fichiers.
        listOf("ardoise_themes.xml", "ardoise_components.xml").forEach { name ->
            sources.byQualifier.values
                .flatten()
                .filter { it.file.name == name && it.type == "style" }
                .forEach {
                    sources.skip(
                        it,
                        "styles des vues Android ($name) : composants Compose écrits à la main, suivis par checkArdoiseSources",
                    )
                }
        }
        val skipped = sources.checkAllHandled()

        options.kotlinOut.deleteRecursively()
        options.resourcesOut.deleteRecursively()
        files.forEach { it.writeTo(options.kotlinOut) }
        val fontDir = File(options.resourcesOut, "font").apply { mkdirs() }
        type.fontFiles.forEach { it.copyTo(File(fontDir, it.name), overwrite = true) }
        val strings = StringsGenerator(options.notesRes, options.commonsRes, options.scanDirs)
        strings.generate(options.resourcesOut)
        val languages = strings.languagesFile(options.packageName)
        languages.writeTo(options.kotlinOut)
        val appIcon = File(options.resourcesOut, "files/${AppIconGenerator.FILE_NAME}")
        appIcon.parentFile.mkdirs()
        appIcon.writeText(AppIconGenerator(options.notesRes).generate())

        return buildString {
            appendLine("Ardoise généré depuis ${options.commonsRes}")
            appendLine("  Kotlin : ${(files + languages).joinToString { it.fileName }}")
            appendLine("  Polices : ${type.fontFiles.joinToString { it.name }}")
            appendLine("  Icône de l'app : files/${AppIconGenerator.FILE_NAME}")
            appendLine(
                "  Chaînes : ${strings.counts.size} langues (${strings.counts["values"]} par défaut)"
            )
            if (strings.overridden.isNotEmpty()) {
                appendLine(
                    "  Chaînes de Notes qui masquent Commons : ${strings.overridden.joinToString()}"
                )
            }
            skipped.forEach { (reason, count) -> appendLine("  Écarté ($count) : $reason") }
        }
    }
}

fun main(args: Array<String>) {
    val values = mutableMapOf<String, MutableList<String>>()
    args.toList().chunked(2).forEach { pair ->
        if (pair.size != 2 || !pair[0].startsWith("--")) {
            System.err.println("Arguments invalides : ${args.joinToString(" ")}")
            exitProcess(2)
        }
        values.getOrPut(pair[0].removePrefix("--")) { mutableListOf() } += pair[1]
    }
    fun single(name: String) =
        values[name]?.singleOrNull()
            ?: run {
                System.err.println("Option manquante : --$name")
                exitProcess(2)
            }
    val options =
        ArdoiseGenerator.Options(
            commonsRes = File(single("commons-res")),
            notesRes = File(single("notes-res")),
            scanDirs = values["scan"].orEmpty().map(::File),
            kotlinOut = File(single("kotlin-out")),
            resourcesOut = File(single("resources-out")),
            packageName = single("package"),
            resPackage = single("res-package"),
        )
    try {
        print(ArdoiseGenerator(options).run())
    } catch (e: GenerationException) {
        System.err.println("Génération d'Ardoise impossible : ${e.message}")
        exitProcess(1)
    }
}
