package com.klaver.notes.shared.text

import com.klaver.notes.shared.model.NoteSpan
import java.util.regex.Pattern
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.nodes.TextNode

/**
 * The plain text of an HTML content and its formatting, as the imports of both apps read it (Google
 * Keep, Evernote): the same code for Notes Android and for the Linux app.
 *
 * @param webUrl what a web address looks like in a text: a text that matches and starts with `http`
 *   becomes a link (Android gives `PatternsCompat.WEB_URL`, the Linux app [WEB_URL])
 */
fun parseBodyAndSpansFromHtml(
    html: String,
    rootTag: String = "body",
    useInnermostRootTag: Boolean = false,
    brTagsAsNewLine: Boolean = true,
    paragraphsAsNewLine: Boolean = false,
    webUrl: Pattern = WEB_URL,
): Pair<String, MutableList<NoteSpan>> {
    val document: Document = Jsoup.parse(html)
    val rootNoteElement = document.body().getElementsByTag(rootTag)
    if (rootNoteElement.isEmpty()) {
        return Pair("", mutableListOf())
    }
    val rootElement =
        if (useInnermostRootTag) rootNoteElement.last()!! else rootNoteElement.first()!!
    val reader = HtmlSpanReader(webUrl, brTagsAsNewLine, paragraphsAsNewLine)
    reader.processElement(rootElement)
    return Pair(reader.bodyText.trimEnd().toString(), reader.spans)
}

/**
 * A web address in a text, for the apps without the pattern of Android: a scheme, a host with a
 * dot, then what follows up to a space. Only used for the texts that start with `http`.
 */
val WEB_URL: Pattern =
    Pattern.compile(
        """(?:https?://)?(?:[\p{L}\p{N}](?:[\p{L}\p{N}-]{0,61}[\p{L}\p{N}])?\.)+[\p{L}]{2,63}(?::\d{1,5})?(?:[/?#][^\s]*)?""",
        Pattern.CASE_INSENSITIVE,
    )

/**
 * Adds plain text to [bodyText] and adds [NoteSpan]s:
 * - `<b>` or `font-weight`>`400` -> [NoteSpan.bold]
 * - `<i>` or `font-style:italic` -> [NoteSpan.italic]
 * - `<s>` -> [NoteSpan.strikethrough]
 * - `<a>` or text starting with `http` -> [NoteSpan.link]
 * - `<span>` with `font-family` includes `monospace` or `Source Code Pro` -> [NoteSpan.monospace]
 */
private class HtmlSpanReader(
    private val webUrl: Pattern,
    private val brTagsAsNewLine: Boolean,
    private val paragraphsAsNewLine: Boolean,
) {
    val bodyText = StringBuilder()
    val spans = mutableListOf<NoteSpan>()

    fun processElement(element: Element) {
        for (child in element.childNodes()) {
            when (child) {
                is TextNode -> {
                    // If the child is a text node, append its text and update the offset
                    val text = child.text()
                    if (text != " ") {
                        appendWithUrlCheck(text)
                    }
                }
                is Element -> {
                    when (child.tagName()) {
                        "b" -> handleTextSpan(child, bold = true)
                        "i" -> handleTextSpan(child, italic = true)
                        "s" -> handleTextSpan(child, strikethrough = true)
                        "span" ->
                            handleTextSpan(
                                child,
                                monospace = child.isMonospaceFont(),
                                bold = child.isBold(),
                                italic = child.isItalic(),
                            )
                        "a" -> handleTextSpan(child, link = true, linkData = child.attr("href"))
                        "div" -> {
                            // div always means new-line, except for first
                            if (bodyText.isNotEmpty()) {
                                bodyText.append("\n")
                            }
                            processElement(child)
                        }
                        "br" -> {
                            if (brTagsAsNewLine) {
                                bodyText.append("\n")
                            }
                        }
                        else -> {
                            processElement(child)
                            if (
                                paragraphsAsNewLine &&
                                    (child.tagName().startsWith("h") || child.tagName() == "p")
                            ) {
                                bodyText.append("\n")
                            }
                        }
                    }
                }
            }
        }
    }

    private fun handleTextSpan(
        element: Element,
        bold: Boolean = false,
        italic: Boolean = false,
        link: Boolean = false,
        linkData: String? = null,
        strikethrough: Boolean = false,
        monospace: Boolean = false,
    ) {
        val text = element.ownText()
        if (bold || italic || link || strikethrough || monospace) {
            val spanStart = bodyText.length
            spans.add(
                NoteSpan(
                    start = spanStart,
                    end = spanStart + text.length,
                    bold = bold,
                    link = link,
                    linkData = linkData,
                    italic = italic,
                    monospace = monospace,
                    strikethrough = strikethrough,
                )
            )
        }
        if (link) {
            bodyText.append(text)
        } else {
            appendWithUrlCheck(text)
        }
    }

    private fun appendWithUrlCheck(text: String) {
        checkForUrlSpan(text, bodyText.length)
        bodyText.append(text)
    }

    private fun checkForUrlSpan(text: String, elementOffset: Int) {
        val matcher = webUrl.matcher(text)
        if (matcher.find() && matcher.group().startsWith("http")) {
            val url = matcher.group()
            spans.add(
                NoteSpan(
                    start = elementOffset + matcher.start(),
                    end = elementOffset + matcher.end(),
                    link = true,
                    linkData = url,
                )
            )
        }
    }

    private fun Element.isMonospaceFont(): Boolean {
        val fontFamily = attr("style")
        return fontFamily.contains("monospace", ignoreCase = true) ||
            fontFamily.contains("Source Code Pro", ignoreCase = true)
    }

    private fun Element.isBold(): Boolean {
        val style = attr("style")
        return if (style.contains("font-weight")) {
            val fontWeight: String = style.split("font-weight:")[1].split(";")[0].trim()
            return fontWeight.toInt() > 400 // Google Keep normal text has fontWeight 400
        } else false
    }

    private fun Element.isItalic(): Boolean {
        val style = attr("style")
        return style.contains("font-style:italic")
    }
}
