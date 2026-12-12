package com.klaver.notes.shared.text

/**
 * The alias just typed before the cursor, to replace: the characters [start] (included) to [end]
 * (excluded) become [arrow]; the cursor goes right after it.
 */
data class ArrowReplacement(val start: Int, val end: Int, val arrow: String)

/**
 * The arrows typed by their alias in the editors of both apps (title, text of a note or of a
 * document, items of a list): `->` gives `→`, `=>` `⇒`, `<-` `←`, `<->` `↔` and `<=>` `⇔`, as soon
 * as the character that completes the alias is typed. Each app wires it into its editors (only for
 * a character typed, never for a paste or a text set by the app, nor in monospace text); the rules
 * of the aliases are here, once.
 */
object TypedArrows {
    /** Each alias and its arrow. */
    val ALIASES: Map<String, String> =
        linkedMapOf("->" to "→", "=>" to "⇒", "<-" to "←", "<->" to "↔", "<=>" to "⇔")

    /**
     * What can end at the cursor, the longest first: each alias, and each alias whose start is an
     * alias already replaced as it was typed (`<-` is `←` as soon as `-` is typed: `←>` is `<->`).
     * `<=` has no arrow: `<=>` wins over the `=>` it ends with.
     */
    private val FORMS: List<Pair<String, String>> =
        ALIASES.flatMap { (alias, arrow) ->
                listOf(alias to arrow) +
                    ALIASES.filter { (part, _) -> part != alias && alias.startsWith(part) }
                        .map { (part, partArrow) ->
                            partArrow + alias.substring(part.length) to arrow
                        }
            }
            .sortedByDescending { it.first.length }

    /** The characters that complete an alias: what can be typed last. */
    private val LAST_CHARACTERS: Set<Char> = FORMS.map { it.first.last() }.toSet()

    /**
     * The alias that ends right before [cursor] in [text], with its arrow; `null` if there is none.
     */
    fun replacementAt(text: CharSequence, cursor: Int): ArrowReplacement? {
        if (cursor < 1 || cursor > text.length || text[cursor - 1] !in LAST_CHARACTERS) return null
        for ((form, arrow) in FORMS) {
            val start = cursor - form.length
            if (start >= 0 && text.matches(start, form, 0, form.length)) {
                return ArrowReplacement(start, cursor, arrow)
            }
        }
        return null
    }

    /**
     * Whether [new] is [old] with one character typed in place of its selection [oldSelectionStart]
     * to [oldSelectionEnd] (in any order; the cursor when they are equal), [newCursor] right after
     * it. Not a paste of several characters, a deletion, a text set by the app.
     */
    fun isOneCharacterTyped(
        old: CharSequence,
        oldSelectionStart: Int,
        oldSelectionEnd: Int,
        new: CharSequence,
        newCursor: Int,
    ): Boolean {
        val start = minOf(oldSelectionStart, oldSelectionEnd).coerceIn(0, old.length)
        val end = maxOf(oldSelectionStart, oldSelectionEnd).coerceIn(0, old.length)
        return newCursor == start + 1 &&
            new.length == old.length - (end - start) + 1 &&
            new.matches(0, old, 0, start) &&
            new.matches(start + 1, old, end, old.length - end)
    }

    /**
     * The replacement of the alias completed by the character just typed: [old] became [new] by one
     * character typed in place of the selection [oldSelectionStart] to [oldSelectionEnd], the
     * cursor now at [newCursor]. `null` if no alias was typed. [old] is only read when an alias
     * ends at the cursor.
     */
    fun typedAt(
        old: () -> CharSequence,
        oldSelectionStart: Int,
        oldSelectionEnd: Int,
        new: CharSequence,
        newCursor: Int,
    ): ArrowReplacement? {
        val replacement = replacementAt(new, newCursor) ?: return null
        return replacement.takeIf {
            isOneCharacterTyped(old(), oldSelectionStart, oldSelectionEnd, new, newCursor)
        }
    }

    /**
     * Whether the [length] characters of this text from [offset] are those of [other] from [at].
     */
    private fun CharSequence.matches(
        offset: Int,
        other: CharSequence,
        at: Int,
        length: Int,
    ): Boolean {
        for (i in 0 until length) if (this[offset + i] != other[at + i]) return false
        return true
    }
}
