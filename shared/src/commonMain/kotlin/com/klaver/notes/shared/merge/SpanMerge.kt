package com.klaver.notes.shared.merge

import com.klaver.notes.shared.model.NoteSpan

private const val BOLD = 1
private const val ITALIC = 2
private const val MONOSPACE = 4
private const val STRIKETHROUGH = 8
private const val FLAGS = BOLD or ITALIC or MONOSPACE or STRIKETHROUGH
private const val LINK_SHIFT = 4

/**
 * The formatting of a text merged by [mergeText], from the formatting of the three versions: each
 * character of the result gets the formatting it had in the version it comes from, and for a
 * character that is in the three versions, the formatting that one version changed (bold added by
 * one and a link by the other are both kept; if both changed the same thing, the first one wins). A
 * character that both versions added has the styles of both. The offsets follow the text: a span is
 * moved, cut or extended as its characters are.
 *
 * The spans of the result are one per run of characters of the same style (bold, italic, monospace,
 * strikethrough, link), spans of the same range put together.
 *
 * @param base the spans of the base, `null` if there is none
 */
internal fun mergeSpans(
    merge: TextMerge,
    base: List<NoteSpan>?,
    baseLength: Int,
    first: List<NoteSpan>,
    firstLength: Int,
    second: List<NoteSpan>,
    secondLength: Int,
): List<NoteSpan> {
    val length = merge.text.length
    val links = ArrayList<String?>()
    val o = base?.let { project(formats(it, baseLength, links), merge.fromBase, length) }
    val a = project(formats(first, firstLength, links), merge.fromFirst, length)
    val b = project(formats(second, secondLength, links), merge.fromSecond, length)
    val merged =
        IntArray(length) { index ->
            val inFirst = a[index]
            val inSecond = b[index]
            val inBase = o?.get(index) ?: -1
            when {
                inFirst >= 0 && inSecond >= 0 && inBase >= 0 -> {
                    val changedByFirst = (inFirst xor inBase) and FLAGS
                    val flags = (inFirst and changedByFirst) or (inSecond and changedByFirst.inv())
                    val link =
                        if (inFirst shr LINK_SHIFT != inBase shr LINK_SHIFT) inFirst else inSecond
                    (flags and FLAGS) or (link shr LINK_SHIFT shl LINK_SHIFT)
                }
                // Typed alike in both versions: the styles of both, the link of the first
                inFirst >= 0 && inSecond >= 0 ->
                    ((inFirst or inSecond) and FLAGS) or
                        ((if (inFirst shr LINK_SHIFT != 0) inFirst else inSecond) shr
                            LINK_SHIFT shl
                            LINK_SHIFT)
                inFirst >= 0 -> inFirst
                inSecond >= 0 -> inSecond
                else -> 0
            }
        }

    // One span for each run of a style, as the editors make them
    val spans = LinkedHashMap<Pair<Int, Int>, NoteSpan>()
    fun add(start: Int, end: Int, change: (NoteSpan) -> NoteSpan) {
        val range = start to end
        spans[range] = change(spans[range] ?: NoteSpan(start, end))
    }
    fun runs(value: (Int) -> Int, action: (start: Int, end: Int, value: Int) -> Unit) {
        var start = 0
        while (start < length) {
            val current = value(merged[start])
            var end = start + 1
            while (end < length && value(merged[end]) == current) end++
            if (current != 0) action(start, end, current)
            start = end
        }
    }
    runs({ it and BOLD }) { start, end, _ -> add(start, end) { it.copy(bold = true) } }
    runs({ it and ITALIC }) { start, end, _ -> add(start, end) { it.copy(italic = true) } }
    runs({ it and MONOSPACE }) { start, end, _ -> add(start, end) { it.copy(monospace = true) } }
    runs({ it and STRIKETHROUGH }) { start, end, _ ->
        add(start, end) { it.copy(strikethrough = true) }
    }
    runs({ it shr LINK_SHIFT }) { start, end, link ->
        add(start, end) { it.copy(link = true, linkData = links[link - 1]) }
    }
    return spans.values.sortedWith(compareBy({ it.start }, { it.end }))
}

/** The style of each character of a text of [length] characters: its flags, and its link if any. */
private fun formats(spans: List<NoteSpan>, length: Int, links: MutableList<String?>): IntArray {
    val formats = IntArray(length)
    for (span in spans) {
        val start = span.start.coerceIn(0, length)
        val end = span.end.coerceIn(start, length)
        var flags = 0
        if (span.bold) flags = flags or BOLD
        if (span.italic) flags = flags or ITALIC
        if (span.monospace) flags = flags or MONOSPACE
        if (span.strikethrough) flags = flags or STRIKETHROUGH
        var link = 0
        if (span.link) {
            var index = links.indexOf(span.linkData)
            if (index < 0) {
                links.add(span.linkData)
                index = links.size - 1
            }
            link = (index + 1) shl LINK_SHIFT
        }
        for (index in start until end) {
            val current = formats[index]
            formats[index] =
                if (link != 0) (current and FLAGS) or flags or link else current or flags
        }
    }
    return formats
}

/** [formats], of a version, on the characters of the merged text: -1 where it has none. */
private fun project(formats: IntArray, runs: List<TextRun>, length: Int): IntArray {
    val projected = IntArray(length) { -1 }
    for (run in runs) {
        for (index in 0 until run.length) {
            val source = run.source + index
            val target = run.target + index
            if (source < formats.size && target < length) projected[target] = formats[source]
        }
    }
    return projected
}
