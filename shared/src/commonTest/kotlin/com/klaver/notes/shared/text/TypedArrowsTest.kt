package com.klaver.notes.shared.text

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The arrows typed by their alias, the rules both apps share. */
class TypedArrowsTest {

    /**
     * [typed] typed one character after the other at the end of [start], each alias replaced as an
     * editor does; the text then.
     */
    private fun type(typed: String, start: String = ""): String {
        var text = start
        for (char in typed) {
            val old = text
            text += char
            val replacement =
                TypedArrows.typedAt({ old }, old.length, old.length, text, text.length)
            if (replacement != null) {
                text = text.replaceRange(replacement.start, replacement.end, replacement.arrow)
            }
        }
        return text
    }

    @Test
    fun eachAliasTypedGivesItsArrow() {
        assertEquals("→", type("->"))
        assertEquals("⇒", type("=>"))
        assertEquals("←", type("<-"))
        assertEquals("↔", type("<->"))
        assertEquals("⇔", type("<=>"))
        assertEquals("Paris → Lyon", type("Paris -> Lyon"))
        assertEquals("a⇒b", type("a=>b"))
    }

    /**
     * `<-` becomes `←` as soon as `-` is typed: the `>` typed then makes `↔`, not `←>`. `<=` has no
     * arrow: the `>` typed then makes `⇔`, not `<⇒`.
     */
    @Test
    fun theLongestAliasWinsOverItsParts() {
        assertEquals("←", type("<-"))
        assertEquals("↔", type(">", start = "←"))
        assertEquals("<=", type("<="))
        assertEquals("⇔", type(">", start = "<="))
        assertEquals(ArrowReplacement(0, 3, "↔"), TypedArrows.replacementAt("<->", 3))
        assertEquals(ArrowReplacement(0, 3, "⇔"), TypedArrows.replacementAt("<=>", 3))
        assertEquals(ArrowReplacement(1, 3, "↔"), TypedArrows.replacementAt("x←>", 3))
        assertEquals("x ↔ y ⇔ z", type("x <-> y <=> z"))
    }

    @Test
    fun otherCharactersAroundTheAliasesStay() {
        assertEquals("-→", type("-->"))
        assertEquals("←-", type("<--"))
        assertEquals("=⇒", type("==>"))
        assertEquals("<=⇒", type("<==>"))
        assertEquals(">", type(">"))
        assertEquals("- >", type("- >"))
        assertEquals("→>", type("->>"))
    }

    @Test
    fun onlyAnAliasRightBeforeTheCursorIsReplaced() {
        assertEquals(ArrowReplacement(1, 3, "→"), TypedArrows.replacementAt("a->b", 3))
        assertNull(TypedArrows.replacementAt("a->b", 4))
        assertNull(TypedArrows.replacementAt("a->b", 2))
        assertNull(TypedArrows.replacementAt("", 0))
        assertNull(TypedArrows.replacementAt("->", 0))
        assertNull(TypedArrows.replacementAt("->", -1))
        assertNull(TypedArrows.replacementAt("->", 5))
        assertNull(TypedArrows.replacementAt("→", 1))
    }

    @Test
    fun oneCharacterTypedIsToldFromOtherChanges() {
        // Typed at the cursor, at the end or inside
        assertTrue(TypedArrows.isOneCharacterTyped("a-", 2, 2, "a->", 3))
        assertTrue(TypedArrows.isOneCharacterTyped("a-b", 2, 2, "a->b", 3))
        // Typed over a selection, made in either direction
        assertTrue(TypedArrows.isOneCharacterTyped("a-xyz", 2, 5, "a->", 3))
        assertTrue(TypedArrows.isOneCharacterTyped("a-xyz", 5, 2, "a->", 3))
        // The same character typed again: the cursor tells where
        assertTrue(TypedArrows.isOneCharacterTyped("a--", 2, 2, "a---", 3))
        // A paste of several characters, a deletion, the same text, a cursor elsewhere
        assertFalse(TypedArrows.isOneCharacterTyped("a", 1, 1, "a->", 3))
        assertFalse(TypedArrows.isOneCharacterTyped("a->", 3, 3, "a-", 2))
        assertFalse(TypedArrows.isOneCharacterTyped("a->", 3, 3, "a->", 3))
        assertFalse(TypedArrows.isOneCharacterTyped("a-", 2, 2, "a->", 2))
        // A text set by the app that happens to be one character longer
        assertFalse(TypedArrows.isOneCharacterTyped("b-", 2, 2, "a->", 3))
        assertFalse(TypedArrows.isOneCharacterTyped("a-", 2, 2, "a->c", 3))
    }

    @Test
    fun aPasteOrATextSetIsNotTyping() {
        // "->" pasted at once
        assertNull(TypedArrows.typedAt({ "a" }, 1, 1, "a->", 3))
        // A text opened, or received from another device
        assertNull(TypedArrows.typedAt({ "" }, 0, 0, "Paris -> Lyon", 8))
        // A character deleted after an alias
        assertNull(TypedArrows.typedAt({ "->x" }, 3, 3, "->", 2))
        // The old text is only read when an alias ends at the cursor
        var read = false
        assertNull(TypedArrows.typedAt({ "a".also { read = true } }, 1, 1, "ab", 2))
        assertFalse(read)
        assertEquals(
            ArrowReplacement(1, 3, "→"),
            TypedArrows.typedAt({ "a-b" }, 2, 2, "a->b", 3),
        )
    }
}
