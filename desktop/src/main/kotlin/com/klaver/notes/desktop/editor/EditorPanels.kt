package com.klaver.notes.desktop.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import com.klaver.notes.desktop.ardoise.ArdoiseDimens
import com.klaver.notes.desktop.ardoise.ArdoiseTheme
import com.klaver.notes.desktop.ardoise.NotesIcons
import com.klaver.notes.desktop.main.ColorSwatch
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.action_link
import com.klaver.notes.desktop.resources.bold
import com.klaver.notes.desktop.resources.desktop_key_shift
import com.klaver.notes.desktop.resources.desktop_with_shortcut
import com.klaver.notes.desktop.resources.italic
import com.klaver.notes.desktop.resources.monospace
import com.klaver.notes.desktop.resources.strikethrough
import com.klaver.notes.shared.model.NoteColor
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Tags for the tests. */
const val EDITOR_COLOR_ROW_TAG = "editor-colors"

/** The keys of the shortcut of a style, for its tooltip. */
@Composable
internal fun shortcutOf(format: TextFormat): String? =
    when (format) {
        TextFormat.BOLD -> shortcut("B")
        TextFormat.ITALIC -> shortcut("I")
        TextFormat.MONOSPACE -> shortcut("E")
        TextFormat.STRIKETHROUGH -> shortcut("X", shift = true)
        TextFormat.LINK -> shortcut("K")
    }

/** "Ctrl+[key]" (or "Ctrl+Shift+[key]"), in the words of the language of the session. */
@Composable
internal fun shortcut(key: String, shift: Boolean = false): String =
    if (shift) "$CTRL+${stringResource(Res.string.desktop_key_shift)}+$key" else "$CTRL+$key"

/** [label] followed by its keyboard [shortcut], for a tooltip. */
@Composable
internal fun withShortcut(label: String, shortcut: String?): String =
    if (shortcut == null) label
    else stringResource(Res.string.desktop_with_shortcut, label, shortcut)

/** The name of the key Ctrl: the same in the languages of the app. */
private const val CTRL = "Ctrl"

internal fun TextFormat.labelRes(): StringResource =
    when (this) {
        TextFormat.BOLD -> Res.string.bold
        TextFormat.ITALIC -> Res.string.italic
        TextFormat.MONOSPACE -> Res.string.monospace
        TextFormat.STRIKETHROUGH -> Res.string.strikethrough
        TextFormat.LINK -> Res.string.action_link
    }

internal fun TextFormat.icon(): ImageVector =
    when (this) {
        TextFormat.BOLD -> NotesIcons.FormatBold
        TextFormat.ITALIC -> NotesIcons.FormatItalic
        TextFormat.MONOSPACE -> NotesIcons.Code
        TextFormat.STRIKETHROUGH -> NotesIcons.FormatStrikethrough
        TextFormat.LINK -> NotesIcons.Link
    }

/**
 * The row of the colours of the editor, under its toolbar ("Change color", `ColorPalette` of
 * Android): the colour by default and those of the palette, the colour of the note checked. A
 * colour applies at once. The colours wrap to a new line when the panel is too narrow.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ColorRow(
    current: String,
    background: Color,
    line: Color,
    onColor: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().background(background).testTag(EDITOR_COLOR_ROW_TAG)
    ) {
        // On several lines in a narrow panel: a row that scrolled had nothing to scroll it with
        // the mouse (no scrollbar, the wheel scrolls vertically)
        FlowRow(
            modifier =
                Modifier.fillMaxWidth()
                    .padding(horizontal = ArdoiseDimens.space4, vertical = ArdoiseDimens.space3),
            horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space3),
            verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space3),
        ) {
            NoteColor.entries.forEach { color ->
                ColorSwatch(
                    color = color.light,
                    selected = current.equals(color.light, ignoreCase = true),
                    onClick = { onColor(color.light) },
                    onSurface = ArdoiseTheme.colors.surface,
                    modifier = Modifier.focusProperties { canFocus = false },
                )
            }
        }
        HorizontalDivider(thickness = ArdoiseDimens.lineWidth, color = line)
    }
}
