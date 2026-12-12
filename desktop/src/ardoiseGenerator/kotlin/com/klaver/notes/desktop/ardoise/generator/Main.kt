package com.klaver.notes.desktop.ardoise.generator

import java.io.File
import kotlin.system.exitProcess

/**
 * Generator of the shared design for the Linux app, run by the Gradle task
 * `:desktop:generateArdoise`.
 *
 * Reads the design sources in Commons (`../commons/commons/src/main/res`) and the resources of
 * Notes (`android/src/main/res`), and writes:
 * - Kotlin (`--kotlin-out`): colours, dimensions, integer and boolean values, typography, motion
 *   curves, icons;
 * - Compose resources (`--resources-out`): strings and translations, font, and the icon of the app
 *   (`files/com.klaver.notes.svg`, from the launcher icon of Notes: [AppIconGenerator]).
 *
 * Nothing is copied by hand: the output is made again at every change of Commons or of Notes. Any
 * design resource the generator cannot translate makes it fail.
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
        /**
         * Resource folders of other Commons modules (`:credits`: Figtree, strings of the credits).
         */
        val extraRes: List<File> = emptyList(),
    )

    /** Generates everything; returns a readable report. */
    fun run(): String {
        val sources = ArdoiseSources(options.commonsRes)
        val type = TypeGenerator(sources, options.packageName, options.resPackage, options.extraRes)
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

        // Themes and styles of the Android views: with no generated equivalent, the Compose
        // components of the computer are written by hand; checkArdoiseSources reports any change of
        // these files.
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
        val strings =
            StringsGenerator(
                options.notesRes,
                options.commonsRes,
                options.scanDirs,
                options.extraRes,
            )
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
            extraRes = values["extra-res"].orEmpty().map(::File),
        )
    try {
        print(ArdoiseGenerator(options).run())
    } catch (e: GenerationException) {
        System.err.println("Génération d'Ardoise impossible : ${e.message}")
        exitProcess(1)
    }
}
