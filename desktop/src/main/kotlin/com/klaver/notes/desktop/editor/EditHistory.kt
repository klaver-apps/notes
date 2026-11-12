package com.klaver.notes.desktop.editor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange

/** A text field of the editor. */
enum class EditorField {
    TITLE,
    BODY,
}

/**
 * One change of a field, as "Undo" takes it back: [removed] replaced by [inserted] at [start] (both
 * empty for a change of the formatting only), the formatting and the selection before and after.
 */
data class FieldChange(
    val field: EditorField,
    val start: Int,
    val removed: String,
    val inserted: String,
    val runsBefore: List<StyleRun>,
    val runsAfter: List<StyleRun>,
    val selectionBefore: TextRange,
    val selectionAfter: TextRange,
    val kind: Kind,
    val time: Long,
) {
    enum class Kind {
        /** Characters typed one after the other. */
        TYPING,
        /** Characters deleted one after the other (backspace, delete). */
        DELETING,
        /** Anything else: a paste, a cut, a change of the formatting, a link. */
        OTHER,
    }

    /** [text] as it was before this change. */
    fun undo(text: String): String = text.replaceRange(start, start + inserted.length, removed)

    /** [text] as it is after this change. */
    fun redo(text: String): String = text.replaceRange(start, start + removed.length, inserted)

    /**
     * This change followed by [next], as one change, or `null` if they are not one step: characters
     * typed (or deleted) one after the other, in the same field, without a pause, within a word
     * (typing ends a step after a space or a new line, as the editors of the desktop).
     */
    fun followedBy(next: FieldChange): FieldChange? {
        if (next.field != field || next.kind != kind || next.time - time > GROUP_MILLIS) return null
        return when (kind) {
            Kind.TYPING ->
                if (
                    next.removed.isEmpty() &&
                        next.start == start + inserted.length &&
                        !(inserted.lastOrNull()?.isWhitespace() == true &&
                            next.inserted.none { it.isWhitespace() })
                ) {
                    copy(
                        inserted = inserted + next.inserted,
                        runsAfter = next.runsAfter,
                        selectionAfter = next.selectionAfter,
                        time = next.time,
                    )
                } else null
            Kind.DELETING ->
                when {
                    // Backspace: the character before
                    next.start + next.removed.length == start ->
                        copy(
                            start = next.start,
                            removed = next.removed + removed,
                            runsAfter = next.runsAfter,
                            selectionAfter = next.selectionAfter,
                            time = next.time,
                        )
                    // Delete: the character after
                    next.start == start ->
                        copy(
                            removed = removed + next.removed,
                            runsAfter = next.runsAfter,
                            selectionAfter = next.selectionAfter,
                            time = next.time,
                        )
                    else -> null
                }
            Kind.OTHER -> null
        }
    }

    companion object {
        /** Changes made within this delay of each other can be one step. */
        const val GROUP_MILLIS = 1_000L

        /** The kind of a change of [removed] by [inserted]: typing, deleting, or another one. */
        fun kindOf(removed: String, inserted: String): Kind =
            when {
                // A character typed over a selection starts a step of typing too
                inserted.length == 1 -> Kind.TYPING
                inserted.isEmpty() && removed.length == 1 -> Kind.DELETING
                else -> Kind.OTHER
            }
    }
}

/**
 * The changes of the text fields of the editor, for "Undo" and "Redo", as `ChangeHistory` of Notes
 * Android: the text and its formatting (not the labels, the colour, the pinning, which have their
 * own way back). At most [maxSize] steps, the oldest forgotten first.
 */
class EditHistory(private val maxSize: Int = MAX_SIZE) {
    private val changes = ArrayList<FieldChange>()

    /** How many changes are done: the next "Undo" takes back `changes[done - 1]`. */
    private var done = 0

    var canUndo by mutableStateOf(false)
        private set

    var canRedo by mutableStateOf(false)
        private set

    /** Adds a change just made; it is one step with the change before when they go together. */
    fun push(change: FieldChange) {
        while (changes.size > done) changes.removeAt(changes.lastIndex)
        val merged = changes.lastOrNull()?.followedBy(change)
        if (merged != null && !sealed) {
            changes[changes.lastIndex] = merged
        } else {
            changes += change
            if (changes.size > maxSize) changes.removeAt(0)
        }
        sealed = false
        done = changes.size
        update()
    }

    /** Whether the next change is a new step (after an undo, a redo or a move of the cursor). */
    private var sealed = false

    /** The next change starts a new step. */
    fun seal() {
        sealed = true
    }

    /** The change to take back, `null` if there is none. */
    fun undo(): FieldChange? {
        if (done == 0) return null
        done--
        sealed = true
        update()
        return changes[done]
    }

    /** The change to make again, `null` if there is none. */
    fun redo(): FieldChange? {
        if (done == changes.size) return null
        done++
        sealed = true
        update()
        return changes[done - 1]
    }

    /** Forgets every change (the text was changed by something else than the user). */
    fun clear() {
        changes.clear()
        done = 0
        update()
    }

    private fun update() {
        canUndo = done > 0
        canRedo = done < changes.size
    }

    private companion object {
        /** As `ChangeHistory` of Android. */
        const val MAX_SIZE = 1000
    }
}
