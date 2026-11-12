package com.klaver.notes.desktop.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.klaver.notes.desktop.ardoise.ArdoiseButton
import com.klaver.notes.desktop.ardoise.ArdoiseButtonVariant
import com.klaver.notes.desktop.ardoise.ArdoiseDimens
import com.klaver.notes.desktop.ardoise.ArdoiseIcons
import com.klaver.notes.desktop.ardoise.ArdoiseShapes
import com.klaver.notes.desktop.ardoise.ArdoiseTheme
import com.klaver.notes.desktop.ardoise.ArdoiseTooltip
import com.klaver.notes.desktop.ardoise.NotesIcons
import com.klaver.notes.desktop.ardoise.ardoiseSurfaceEdge
import com.klaver.notes.desktop.main.ColorSwatch
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.action_link
import com.klaver.notes.desktop.resources.bold
import com.klaver.notes.desktop.resources.clear_formatting
import com.klaver.notes.desktop.resources.desktop_key_shift
import com.klaver.notes.desktop.resources.desktop_with_shortcut
import com.klaver.notes.desktop.resources.italic
import com.klaver.notes.desktop.resources.link_note
import com.klaver.notes.desktop.resources.monospace
import com.klaver.notes.desktop.resources.select_text_to_format
import com.klaver.notes.desktop.resources.select_word
import com.klaver.notes.desktop.resources.strikethrough
import com.klaver.notes.shared.model.NoteColor
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Tags for the tests. */
const val EDITOR_FORMAT_PANEL_TAG = "editor-format-panel"
const val EDITOR_COLOR_ROW_TAG = "editor-colors"

/** What the buttons of the "Aa" panel do. */
class FormattingActions(
    val onToggle: (TextFormat) -> Unit,
    val onLink: () -> Unit,
    val onLinkNote: () -> Unit,
    val onClear: () -> Unit,
    val onSelectWord: () -> Unit,
)

/**
 * The "Aa" panel of the editor of a note, as the one of Notes Android (`TextFormattingPanel`,
 * without the keyboard of the phone): the four styles that switch on and off for the selected text,
 * an explanation and "Select word" without a selection, then "Link…", "Link note" and "Clear
 * formatting". It is a toolbar: its buttons don't take the focus from the text, whose selection
 * stays.
 *
 * @param formats the styles the selected text has (the buttons on)
 * @param hasSelection whether some text is selected (else the styles are dimmed)
 * @param canSelectWord whether there is a word to select
 */
@Composable
internal fun FormattingPanel(
    formats: Set<TextFormat>,
    hasSelection: Boolean,
    canSelectWord: Boolean,
    actions: FormattingActions,
    modifier: Modifier = Modifier,
) {
    val colors = ArdoiseTheme.colors
    Surface(
        modifier =
            modifier
                .widthIn(max = ArdoiseDimens.readingMaxWidth)
                .fillMaxWidth()
                .padding(horizontal = PANEL_MARGIN, vertical = PANEL_BOTTOM_MARGIN)
                .ardoiseSurfaceEdge(ArdoiseShapes.large)
                .testTag(EDITOR_FORMAT_PANEL_TAG),
        shape = ArdoiseShapes.large,
        color = colors.surfaceRaised,
        contentColor = colors.ink,
        shadowElevation = ArdoiseTheme.floatElevation,
    ) {
        Column(modifier = Modifier.padding(PANEL_PADDING)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TOGGLED_FORMATS.forEach { format ->
                    FormatToggle(
                        format = format,
                        checked = format in formats,
                        enabled = hasSelection,
                        onClick = { actions.onToggle(format) },
                        modifier = Modifier.weight(1f).padding(horizontal = ArdoiseDimens.space1),
                    )
                }
            }
            if (!hasSelection) {
                Row(
                    modifier =
                        Modifier.fillMaxWidth()
                            .padding(start = ArdoiseDimens.space2, top = ArdoiseDimens.space2),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        ArdoiseIcons.Info,
                        contentDescription = null,
                        tint = colors.inkSecondary,
                        modifier = Modifier.size(ArdoiseDimens.iconSmall),
                    )
                    Text(
                        text = stringResource(Res.string.select_text_to_format),
                        style = ArdoiseTheme.textStyles.subtext,
                        color = colors.inkSecondary,
                        modifier = Modifier.weight(1f).padding(start = HINT_GAP),
                    )
                    if (canSelectWord) {
                        ArdoiseButton(
                            text = stringResource(Res.string.select_word),
                            onClick = actions.onSelectWord,
                            variant = ArdoiseButtonVariant.Plain,
                            modifier = Modifier.focusProperties { canFocus = false },
                        )
                    }
                }
            }
            HorizontalDivider(
                modifier = Modifier.padding(vertical = DIVIDER_MARGIN),
                thickness = ArdoiseDimens.lineWidth,
                color = colors.line,
            )
            PanelAction(
                NotesIcons.Link,
                stringResource(Res.string.action_link),
                shortcut("K"),
                enabled = true,
                onClick = actions.onLink,
            )
            PanelAction(
                NotesIcons.Notebook,
                stringResource(Res.string.link_note),
                null,
                enabled = true,
                onClick = actions.onLinkNote,
            )
            PanelAction(
                NotesIcons.FormatClear,
                stringResource(Res.string.clear_formatting),
                shortcut("M"),
                enabled = hasSelection,
                onClick = actions.onClear,
            )
        }
    }
}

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
 * A style of the panel: a tonal button that stays on while the selected text has the style
 * (`TextFormattingToggle` of Android).
 */
@Composable
private fun FormatToggle(
    format: TextFormat,
    checked: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ArdoiseTheme.colors
    val label = stringResource(format.labelRes())
    val shape = RoundedCornerShape(ArdoiseDimens.radiusMd)
    ArdoiseTooltip(withShortcut(label, shortcutOf(format)), modifier = modifier) {
        Box(
            modifier =
                Modifier.fillMaxWidth()
                    .heightIn(min = ArdoiseDimens.touchMin)
                    .clip(shape)
                    .background(if (checked) colors.accentSoft else colors.surfaceHigh)
                    .focusProperties { canFocus = false }
                    .toggleable(
                        value = checked,
                        enabled = enabled,
                        role = Role.Checkbox,
                        onValueChange = { onClick() },
                    )
                    .semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                format.icon(),
                contentDescription = null,
                tint = if (checked) colors.onAccentSoft else colors.ink,
                modifier = Modifier.alpha(if (enabled) 1f else ArdoiseDimens.stateDisabled),
            )
        }
    }
}

/** An action of the panel, as a line: icon and text ("Link…"), with its shortcut as a tooltip. */
@Composable
private fun PanelAction(
    icon: ImageVector,
    label: String,
    shortcut: String?,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = ArdoiseTheme.colors
    val content: @Composable () -> Unit = {
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .heightIn(min = ArdoiseDimens.touchMin)
                    .clip(ArdoiseShapes.small)
                    .focusProperties { canFocus = false }
                    .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                    .padding(horizontal = ArdoiseDimens.space3)
                    .alpha(if (enabled) 1f else ArdoiseDimens.stateDisabled),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space3),
        ) {
            Icon(icon, contentDescription = null, tint = colors.inkSecondary)
            Text(text = label, style = ArdoiseTheme.textStyles.body, color = colors.ink)
        }
    }
    if (shortcut != null) {
        ArdoiseTooltip(withShortcut(label, shortcut)) { content() }
    } else content()
}

/**
 * The row of the colours of the editor, above its bottom bar (`ColorPalette` of Android): the
 * colour by default and those of the palette, the colour of the note checked. A colour applies at
 * once.
 */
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
        HorizontalDivider(thickness = ArdoiseDimens.lineWidth, color = line)
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = ArdoiseDimens.space4, vertical = ArdoiseDimens.space3),
            horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space3),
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
    }
}

// Dimensions of the panel of Android (text_formatting_panel.xml) that Ardoise does not name
private val PANEL_MARGIN = ArdoiseDimens.space3
private val PANEL_BOTTOM_MARGIN = ArdoiseDimens.space2
private val PANEL_PADDING = ArdoiseDimens.space3
private val HINT_GAP = ArdoiseDimens.space3
private val DIVIDER_MARGIN = ArdoiseDimens.space2
