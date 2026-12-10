package com.klaver.notes.desktop.ardoise.generator

import java.io.File
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node

/** Generation error: a resource the generator cannot translate (a gap with Commons). */
class GenerationException(message: String) : RuntimeException(message)

/** An Android value resource (`<color>`, `<dimen>`, `<item type=…>`, `<style>`…) of a file. */
data class ValueResource(
    val type: String,
    val name: String,
    val element: Element,
    val file: File,
    /** XML comment that precedes the resource, if there is one. */
    val comment: String?,
) {
    /** The text of the resource, without the spaces around it. */
    val text: String
        get() = element.textContent.trim()

    override fun toString() = "$type/$name (${file.parentFile.name}/${file.name})"
}

private val documentBuilderFactory =
    DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = false
        isExpandEntityReferences = false
        setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
        setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
    }

fun parseXml(file: File): Document =
    try {
        documentBuilderFactory.newDocumentBuilder().parse(file)
    } catch (e: Exception) {
        throw GenerationException("XML illisible : ${file.path} (${e.message})")
    }

/** The child elements (and not the text nor the comments) of an element. */
fun Element.childElements(): List<Element> =
    (0 until childNodes.length).map { childNodes.item(it) }.filterIsInstance<Element>()

/** The attributes of an element, by qualified name (`android:width`…). */
fun Element.attributeMap(): Map<String, String> =
    (0 until attributes.length).associate {
        attributes.item(it).nodeName to attributes.item(it).nodeValue
    }

/** Reads the value resources of a `res/values…/<file>.xml` file. */
fun readValues(file: File): List<ValueResource> {
    val root = parseXml(file).documentElement
    if (root.tagName != "resources") throw GenerationException("Pas un fichier de valeurs : $file")
    val result = mutableListOf<ValueResource>()
    var lastComment: String? = null
    for (index in 0 until root.childNodes.length) {
        val node = root.childNodes.item(index)
        when (node.nodeType) {
            Node.COMMENT_NODE -> lastComment = node.nodeValue.trim()
            Node.ELEMENT_NODE -> {
                val element = node as Element
                val type =
                    if (element.tagName == "item") element.getAttribute("type").ifEmpty { "item" }
                    else element.tagName
                result +=
                    ValueResource(type, element.getAttribute("name"), element, file, lastComment)
                lastComment = null
            }
            Node.TEXT_NODE ->
                if (node.nodeValue.isNotBlank()) {
                    throw GenerationException(
                        "Texte inattendu dans $file : ${node.nodeValue.trim()}"
                    )
                }
        }
    }
    return result
}

/** `surface_raised` → `surfaceRaised`, `space_1` → `space1`. */
fun String.toCamelCase(): String {
    val parts = split('_', '.', '-').filter { it.isNotEmpty() }
    return parts.first().replaceFirstChar { it.lowercase() } +
        parts.drop(1).joinToString("") { part -> part.replaceFirstChar { it.uppercase() } }
}

/** `keep_public_fill` → `KeepPublicFill`. */
fun String.toPascalCase(): String = toCamelCase().replaceFirstChar { it.uppercase() }

/** An Android colour (`#RGB`, `#ARGB`, `#RRGGBB`, `#AARRGGBB`) as 32-bit ARGB. */
fun parseColor(value: String, where: Any): Long {
    val hex = value.removePrefix("#")
    if (!value.startsWith("#") || hex.any { it !in "0123456789abcdefABCDEF" }) {
        throw GenerationException("Couleur non reconnue « $value » ($where)")
    }
    val argb =
        when (hex.length) {
            3 -> "FF" + hex.map { "$it$it" }.joinToString("")
            4 -> hex.map { "$it$it" }.joinToString("")
            6 -> "FF$hex"
            8 -> hex
            else -> throw GenerationException("Couleur non reconnue « $value » ($where)")
        }
    return argb.toLong(16)
}

/** `Color(0xFFF2F2F5)` */
fun colorLiteral(argb: Long): String = "Color(0x%08X)".format(argb)

/** A decimal value written as a Kotlin `Float` literal (`0.32f`, `-0.02f`, `0f`). */
fun floatLiteral(value: String, where: Any): String {
    val number =
        value.toBigDecimalOrNull()
            ?: throw GenerationException("Nombre non reconnu « $value » ($where)")
    return number.stripTrailingZeros().toPlainString() + "f"
}

/** A string written as a Kotlin literal between quotes. */
fun stringLiteral(value: String): String =
    "\"" +
        value
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\$", "\\\$")
            .replace("\n", "\\n") +
        "\""
