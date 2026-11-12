package com.klaver.notes.desktop.ardoise.generator

import java.io.File

/** Courbes de mouvement d'Ardoise (`res/interpolator/ardoise_*.xml`) vers `ArdoiseEasing.kt`. */
class MotionGenerator(private val resDir: File, private val packageName: String) {
    fun generate(): KotlinFile {
        val files =
            File(resDir, "interpolator")
                .listFiles { file -> file.name.startsWith("ardoise_") && file.extension == "xml" }
                .orEmpty()
                .sortedBy { it.name }
        if (files.isEmpty())
            throw GenerationException("Aucune courbe Ardoise dans $resDir/interpolator")
        val file =
            KotlinFile(
                packageName,
                "ArdoiseEasing.kt",
                listOf("commons/src/main/res/interpolator/ardoise_*.xml"),
            )
        file.import(
            "androidx.compose.animation.core.CubicBezierEasing",
            "androidx.compose.animation.core.Easing",
        )
        file.line(
            kdoc("Courbes de mouvement d'Ardoise (durées : `ArdoiseIntegers.duration*`).", "")
        )
        file.line("object ArdoiseEasing {")
        files.forEach { xml ->
            val root = parseXml(xml).documentElement
            val attributes = root.attributeMap().filterKeys { it != "xmlns:android" }
            val keys =
                listOf(
                    "android:controlX1",
                    "android:controlY1",
                    "android:controlX2",
                    "android:controlY2",
                )
            if (root.tagName != "pathInterpolator" || attributes.keys != keys.toSet()) {
                throw GenerationException(
                    "Courbe non gérée (pathInterpolator à 4 points de contrôle attendu) : $xml"
                )
            }
            val args = keys.joinToString(", ") { floatLiteral(attributes.getValue(it), xml) }
            file.line(kdoc(xml.nameWithoutExtension))
            file.line(
                "    val ${xml.nameWithoutExtension.removePrefix("ardoise_").toPascalCase()}: Easing = CubicBezierEasing($args)"
            )
            file.line()
        }
        file.line("}")
        return file
    }
}
