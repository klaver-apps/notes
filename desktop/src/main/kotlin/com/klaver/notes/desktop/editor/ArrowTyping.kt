package com.klaver.notes.desktop.editor

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.klaver.notes.shared.text.ArrowReplacement
import com.klaver.notes.shared.text.TypedArrows
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable

/*
 * The aliases of the arrows typed in the fields of a note (title, text, items of a list): `->`
 * becomes `→` as soon as `>` is typed (the rules: TypedArrows of :shared, the same as Android).
 * Only a character typed: a paste, a composition of the input method, a text set by the app (a
 * version received, undo) keep their aliases. The editors push the arrow as a step of "Undo" of its
 * own: undone, the alias typed comes back.
 */

/**
 * What the text fields of an editor last read from the clipboard ([PasteWatchingClipboard]): the
 * change of a field that puts that text in it is a paste, not typing (a `>` pasted after a `-`
 * stays as it is). The fields also read the clipboard when their context menu opens: then the next
 * change only counts as a paste if it is that text.
 */
class EditorPastes {
    private var read: (() -> String?)? = null

    /** A field read the clipboard, whose text [text] gives (read only when needed). */
    internal fun onRead(text: () -> String?) {
        read = text
    }

    /** The text last read from the clipboard, if it was, to be read now; forgotten. */
    internal fun take(): (() -> String?)? = read.also { read = null }
}

/** [delegate], telling [pastes] what the text fields read from it: what they paste. */
internal class PasteWatchingClipboard(
    private val delegate: Clipboard,
    private val pastes: EditorPastes,
) : Clipboard by delegate {
    override suspend fun getClipEntry(): ClipEntry? {
        val entry = delegate.getClipEntry()
        pastes.onRead { entry?.plainText() }
        return entry
    }
}

@OptIn(ExperimentalComposeUiApi::class)
private fun ClipEntry.plainText(): String? = runCatching {
    (nativeClipEntry as? Transferable)
        ?.takeIf { it.isDataFlavorSupported(DataFlavor.stringFlavor) }
        ?.getTransferData(DataFlavor.stringFlavor) as? String
}
    .getOrNull()

/**
 * The alias of an arrow that the character just typed completes: [old] became [new] by typing (not
 * a composition of the input method in progress, nor the paste of the text [pasted] gives, read
 * from the clipboard just before). `null` if no alias was typed.
 */
internal fun typedArrow(
    old: TextFieldValue,
    new: TextFieldValue,
    pasted: (() -> String?)?,
): ArrowReplacement? {
    if (new.composition != null || !new.selection.collapsed) return null
    val cursor = new.selection.start
    val replacement =
        TypedArrows.typedAt({ old.text }, old.selection.start, old.selection.end, new.text, cursor)
            ?: return null
    if (pasted != null && pasted() == new.text.substring(cursor - 1, cursor)) return null
    return replacement
}

/** This value with [arrow] in place of its alias, the cursor right after the arrow. */
internal fun TextFieldValue.withArrow(arrow: ArrowReplacement): TextFieldValue =
    TextFieldValue(
        text.replaceRange(arrow.start, arrow.end, arrow.arrow),
        TextRange(arrow.start + arrow.arrow.length),
    )
