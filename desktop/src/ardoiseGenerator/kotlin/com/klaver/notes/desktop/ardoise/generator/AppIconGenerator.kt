package com.klaver.notes.desktop.ardoise.generator

import java.io.File
import org.w3c.dom.Element

/**
 * L'icône de l'app PC (sous-étape 16), tirée de l'icône de lancement ronde de Notes Android
 * (`mipmap-anydpi/ic_launcher_round.xml` : icône adaptative, fond et premier plan) et écrite en SVG
 * : la fenêtre, la barre système, le menu des applications et le paquet s'en servent. Rien n'est
 * redessiné : les chemins du vector drawable sont repris tels quels, la couleur du fond aussi.
 *
 * Comme le lanceur d'Android, seul le disque des 72 dp du centre (sur 108) est visible : le reste
 * des calques sert aux effets de l'écran d'accueil.
 */
class AppIconGenerator(private val notesRes: File) {
    private var gradients = 0
    private val definitions = StringBuilder()

    /** Le SVG de l'icône. */
    fun generate(): String {
        val adaptive = File(notesRes, "mipmap-anydpi/$ICON.xml")
        if (!adaptive.isFile)
            throw GenerationException("Icône de lancement introuvable : $adaptive")
        val root = parseXml(adaptive).documentElement
        if (root.tagName != "adaptive-icon") {
            throw GenerationException("Pas une icône adaptative : $adaptive")
        }
        fun layer(name: String): String =
            root
                .childElements()
                .firstOrNull { it.tagName == name }
                ?.getAttribute("android:drawable")
                ?: throw GenerationException("$name absent de $adaptive")
        val background = layer("background")
        val foreground = layer("foreground")

        val body = StringBuilder()
        body.append(backgroundLayer(background))
        body.append(vectorLayer(drawableFile(foreground)))
        val size = VIEWPORT - 2 * INSET
        val center = VIEWPORT / 2
        return buildString {
            appendLine("<?xml version=\"1.0\" encoding=\"UTF-8\"?>")
            appendLine(
                "<!-- Généré depuis android/src/main/res/mipmap-anydpi/$ICON.xml ; ne pas modifier -->"
            )
            appendLine(
                "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"256\" height=\"256\" " +
                    "viewBox=\"$INSET $INSET $size $size\">"
            )
            appendLine("<defs>")
            appendLine(
                "<clipPath id=\"mask\"><circle cx=\"$center\" cy=\"$center\" r=\"${size / 2}\"/></clipPath>"
            )
            append(definitions)
            appendLine("</defs>")
            appendLine("<g clip-path=\"url(#mask)\">")
            append(body)
            appendLine("</g>")
            appendLine("</svg>")
        }
    }

    /** Le fond : une couleur (`@color/…`) ou un vector drawable. */
    private fun backgroundLayer(reference: String): String =
        if (reference.startsWith("@color/")) {
            val color = resolveColor(reference)
            "<rect x=\"0\" y=\"0\" width=\"$VIEWPORT\" height=\"$VIEWPORT\" ${paint("fill", color)}/>\n"
        } else vectorLayer(drawableFile(reference))

    private fun drawableFile(reference: String): File {
        if (!reference.startsWith("@drawable/")) {
            throw GenerationException("Calque d'icône non géré : $reference")
        }
        val file = File(notesRes, "drawable/${reference.removePrefix("@drawable/")}.xml")
        if (!file.isFile) throw GenerationException("Calque d'icône introuvable : $file")
        return file
    }

    private fun resolveColor(reference: String): Long {
        val name = reference.removePrefix("@color/")
        val values = File(notesRes, "values")
        val found =
            values
                .listFiles { file -> file.extension == "xml" }
                .orEmpty()
                .sortedBy { it.name }
                .flatMap { readValues(it) }
                .firstOrNull { it.type == "color" && it.name == name }
                ?: throw GenerationException("Couleur introuvable : $reference")
        return parseColor(found.element.textContent.trim(), found)
    }

    /** Un vector drawable de 108 × 108 en éléments SVG. */
    private fun vectorLayer(file: File): String {
        val vector = parseXml(file).documentElement
        if (vector.tagName != "vector") throw GenerationException("Pas un vector drawable : $file")
        val width = vector.getAttribute("android:viewportWidth").toDouble()
        val height = vector.getAttribute("android:viewportHeight").toDouble()
        val out = StringBuilder()
        val scale = width != VIEWPORT.toDouble() || height != VIEWPORT.toDouble()
        if (scale) out.append("<g transform=\"scale(${VIEWPORT / width} ${VIEWPORT / height})\">\n")
        vector.childElements().forEach { out.append(element(it, file)) }
        if (scale) out.append("</g>\n")
        return out.toString()
    }

    private fun element(element: Element, file: File): String =
        when (element.tagName) {
            "group" -> group(element, file)
            "path" -> path(element, file)
            "clip-path" -> throw GenerationException("clip-path non géré dans l'icône : $file")
            else -> throw GenerationException("<${element.tagName}> non géré dans l'icône : $file")
        }

    /** Un groupe : translation, puis rotation et échelle autour du pivot (comme Android). */
    private fun group(element: Element, file: File): String {
        val a = element.attributeMap()
        fun number(name: String, default: Double) = a["android:$name"]?.toDouble() ?: default
        val pivotX = number("pivotX", 0.0)
        val pivotY = number("pivotY", 0.0)
        val transform =
            "translate(${number("translateX", 0.0) + pivotX} ${number("translateY", 0.0) + pivotY}) " +
                "rotate(${number("rotation", 0.0)}) " +
                "scale(${number("scaleX", 1.0)} ${number("scaleY", 1.0)}) " +
                "translate(${-pivotX} ${-pivotY})"
        return buildString {
            append("<g transform=\"$transform\">\n")
            element.childElements().forEach { append(element(it, file)) }
            append("</g>\n")
        }
    }

    private fun path(element: Element, file: File): String {
        val a = element.attributeMap()
        val data =
            a["android:pathData"] ?: throw GenerationException("Chemin sans pathData : $file")
        val attributes = mutableListOf("d=\"$data\"")
        val fillGradient =
            element.childElements().firstOrNull {
                it.tagName == "aapt:attr" && it.getAttribute("name") == "android:fillColor"
            }
        when {
            fillGradient != null -> attributes += "fill=\"url(#${gradient(fillGradient, file)})\""
            a["android:fillColor"] != null ->
                attributes += paint("fill", parseColor(a.getValue("android:fillColor"), file))
            else -> attributes += "fill=\"none\""
        }
        a["android:strokeColor"]?.let {
            attributes += paint("stroke", parseColor(it, file))
            attributes += "stroke-width=\"${a["android:strokeWidth"] ?: "0"}\""
            a["android:strokeLineCap"]?.let { cap -> attributes += "stroke-linecap=\"$cap\"" }
            a["android:strokeLineJoin"]?.let { join -> attributes += "stroke-linejoin=\"$join\"" }
        }
        a["android:fillType"]?.let {
            attributes += "fill-rule=\"${if (it == "evenOdd") "evenodd" else "nonzero"}\""
        }
        a["android:fillAlpha"]?.let { attributes += "fill-opacity=\"$it\"" }
        a["android:strokeAlpha"]?.let { attributes += "stroke-opacity=\"$it\"" }
        return "<path ${attributes.joinToString(" ")}/>\n"
    }

    /** Un dégradé linéaire d'Android, dans les coordonnées du chemin (`userSpaceOnUse`). */
    private fun gradient(attr: Element, file: File): String {
        val gradient =
            attr.childElements().singleOrNull { it.tagName == "gradient" }
                ?: throw GenerationException("Remplissage non géré dans l'icône : $file")
        val a = gradient.attributeMap()
        if ((a["android:type"] ?: "linear") != "linear") {
            throw GenerationException("Dégradé non linéaire dans l'icône : $file")
        }
        val id = "gradient${++gradients}"
        definitions.append(
            "<linearGradient id=\"$id\" gradientUnits=\"userSpaceOnUse\" " +
                "x1=\"${a["android:startX"]}\" y1=\"${a["android:startY"]}\" " +
                "x2=\"${a["android:endX"]}\" y2=\"${a["android:endY"]}\">\n"
        )
        gradient
            .childElements()
            .filter { it.tagName == "item" }
            .forEach { item ->
                val argb = parseColor(item.getAttribute("android:color"), file)
                definitions.append(
                    "<stop offset=\"${item.getAttribute("android:offset")}\" " +
                        "stop-color=\"${rgb(argb)}\" stop-opacity=\"${alpha(argb)}\"/>\n"
                )
            }
        definitions.append("</linearGradient>\n")
        return id
    }

    private fun paint(name: String, argb: Long): String =
        "$name=\"${rgb(argb)}\"" +
            if (argb ushr 24 == OPAQUE) "" else " $name-opacity=\"${alpha(argb)}\""

    private fun rgb(argb: Long) = "#%06X".format(argb and RGB_MASK)

    private fun alpha(argb: Long) = "%.3f".format(java.util.Locale.ROOT, (argb ushr 24) / 255.0)

    companion object {
        const val ICON = "ic_launcher_round"

        /** Le nom du fichier, celui de l'icône dans le thème d'icônes du bureau. */
        const val FILE_NAME = "com.klaver.notes.svg"

        private const val VIEWPORT = 108
        private const val INSET = 18
        private const val OPAQUE = 0xFFL
        private const val RGB_MASK = 0xFFFFFFL
    }
}
