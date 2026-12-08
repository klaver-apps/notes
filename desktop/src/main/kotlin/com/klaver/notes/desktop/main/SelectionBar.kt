package com.klaver.notes.desktop.main

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.klaver.notes.desktop.ardoise.ArdoiseBarAction
import com.klaver.notes.desktop.ardoise.ArdoiseButton
import com.klaver.notes.desktop.ardoise.ArdoiseButtonVariant
import com.klaver.notes.desktop.ardoise.ArdoiseChip
import com.klaver.notes.desktop.ardoise.ArdoiseDialog
import com.klaver.notes.desktop.ardoise.ArdoiseDimens
import com.klaver.notes.desktop.ardoise.ArdoiseDropdownMenu
import com.klaver.notes.desktop.ardoise.ArdoiseIcons
import com.klaver.notes.desktop.ardoise.ArdoiseMenuItem
import com.klaver.notes.desktop.ardoise.ArdoisePillShape
import com.klaver.notes.desktop.ardoise.ArdoiseSearchField
import com.klaver.notes.desktop.ardoise.ArdoiseTheme
import com.klaver.notes.desktop.ardoise.ArdoiseToolButton
import com.klaver.notes.desktop.ardoise.NotesIcons
import com.klaver.notes.desktop.ardoise.ardoiseFocusRing
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.action_export
import com.klaver.notes.desktop.resources.archive
import com.klaver.notes.desktop.resources.change_color
import com.klaver.notes.desktop.resources.close
import com.klaver.notes.desktop.resources.create_label_named
import com.klaver.notes.desktop.resources.delete
import com.klaver.notes.desktop.resources.delete_forever
import com.klaver.notes.desktop.resources.hide_note
import com.klaver.notes.desktop.resources.label_partial
import com.klaver.notes.desktop.resources.labels
import com.klaver.notes.desktop.resources.labels_sheet_empty
import com.klaver.notes.desktop.resources.more_options
import com.klaver.notes.desktop.resources.move_to_bin
import com.klaver.notes.desktop.resources.note_color_default
import com.klaver.notes.desktop.resources.notes_selected
import com.klaver.notes.desktop.resources.pin_note
import com.klaver.notes.desktop.resources.restore
import com.klaver.notes.desktop.resources.search_or_create_label
import com.klaver.notes.desktop.resources.select_all
import com.klaver.notes.desktop.resources.unarchive
import com.klaver.notes.desktop.resources.unhide_note
import com.klaver.notes.desktop.resources.unpin
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteColor
import com.klaver.notes.shared.model.NoteFolder
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** What the buttons of the selection bar do. */
class SelectionActions(
    val onPin: () -> Unit,
    val onColor: () -> Unit,
    val onLabels: () -> Unit,
    val onArchive: () -> Unit,
    val onRestore: () -> Unit,
    val onDelete: () -> Unit,
    val onDeleteForever: () -> Unit,
    val onSelectAll: () -> Unit,
    val onClose: () -> Unit,
    /** Hides the notes (`true`) or shows them again (sous-étape 13). */
    val onHide: (Boolean) -> Unit = {},
    /** "Export…" (sous-étape 15); `null`: not offered. */
    val onExport: (() -> Unit)? = null,
)

/**
 * The selection bar, as the selection mode of Notes Android (`ModelFolderObserver`): "Close", the
 * count, the frequent actions of the folder as buttons, the others in the menu.
 *
 * @param folder the folder of the notes: notes, archived notes or bin
 * @param allPinned whether every selected note is pinned (then "Unpin")
 * @param hidden whether the notes are hidden ones: "Unhide" in place of "Hide" (in the menu, as
 *   Android; none in the bin)
 */
@Composable
fun SelectionBar(
    count: Int,
    folder: NoteFolder,
    allPinned: Boolean,
    actions: SelectionActions,
    hidden: Boolean = false,
) {
    val colors = ArdoiseTheme.colors
    val pin =
        if (allPinned)
            ArdoiseBarAction(NotesIcons.Unpin, stringResource(Res.string.unpin), actions.onPin)
        else ArdoiseBarAction(NotesIcons.Pin, stringResource(Res.string.pin_note), actions.onPin)
    val color =
        ArdoiseBarAction(
            NotesIcons.ChangeColor,
            stringResource(Res.string.change_color),
            actions.onColor,
        )
    val labels =
        ArdoiseBarAction(NotesIcons.Label, stringResource(Res.string.labels), actions.onLabels)
    val delete =
        ArdoiseBarAction(
            NotesIcons.Delete,
            stringResource(Res.string.move_to_bin),
            actions.onDelete,
        )
    val selectAll =
        ArdoiseMenuItem(
            stringResource(Res.string.select_all),
            actions.onSelectAll,
            NotesIcons.SelectAll,
        )
    val hide =
        if (hidden) {
            ArdoiseMenuItem(
                stringResource(Res.string.unhide_note),
                { actions.onHide(false) },
                NotesIcons.Visibility,
            )
        } else {
            ArdoiseMenuItem(
                stringResource(Res.string.hide_note),
                { actions.onHide(true) },
                NotesIcons.VisibilityOff,
            )
        }
    val export =
        actions.onExport?.let {
            ArdoiseMenuItem(stringResource(Res.string.action_export), it, NotesIcons.Export)
        }
    val (shown, menu) =
        when (folder) {
            NoteFolder.NOTES ->
                listOf(
                    pin,
                    color,
                    labels,
                    ArdoiseBarAction(
                        NotesIcons.Archive,
                        stringResource(Res.string.archive),
                        actions.onArchive,
                    ),
                    delete,
                ) to listOfNotNull(selectAll, export, hide)
            NoteFolder.ARCHIVED ->
                listOf(
                    ArdoiseBarAction(
                        NotesIcons.Unarchive,
                        stringResource(Res.string.unarchive),
                        actions.onRestore,
                    ),
                    delete,
                ) to
                    listOfNotNull(
                        selectAll,
                        pin.toMenuItem(),
                        labels.toMenuItem(),
                        color.toMenuItem(),
                        export,
                        hide,
                    )
            NoteFolder.DELETED ->
                listOf(
                    ArdoiseBarAction(
                        NotesIcons.Restore,
                        stringResource(Res.string.restore),
                        actions.onRestore,
                    ),
                    ArdoiseBarAction(
                        NotesIcons.Delete,
                        stringResource(Res.string.delete_forever),
                        actions.onDeleteForever,
                    ),
                ) to listOfNotNull(selectAll, color.toMenuItem(), export)
        }
    val countDescription = pluralStringResource(Res.plurals.notes_selected, count, count)
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .height(ArdoiseDimens.controlMd)
                .clip(ArdoisePillShape)
                .background(colors.surfaceHigh)
                .padding(horizontal = ArdoiseDimens.space1)
                .testTag(SELECTION_BAR_TAG),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space1),
    ) {
        ArdoiseToolButton(ArdoiseIcons.Close, stringResource(Res.string.close), actions.onClose)
        Text(
            text = count.toString(),
            style = ArdoiseTheme.textStyles.label,
            color = colors.ink,
            modifier =
                Modifier.padding(horizontal = ArdoiseDimens.space2).semantics {
                    contentDescription = countDescription
                    liveRegion = LiveRegionMode.Polite
                },
        )
        Spacer(Modifier.weight(1f))
        shown.forEach { action -> ArdoiseToolButton(action.icon, action.label, action.onClick) }
        Box {
            ArdoiseToolButton(
                ArdoiseIcons.MoreVert,
                stringResource(Res.string.more_options),
                { menuOpen = true },
            )
            ArdoiseDropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
                groups = listOf(menu),
            )
        }
    }
}

private fun ArdoiseBarAction.toMenuItem() = ArdoiseMenuItem(label, onClick, icon)

/**
 * "Change color", as the sheet of the colours of Android (a dialog on a large screen): the colour
 * by default and the colours of the palette; the colour of every selected note checked.
 *
 * @param current the colour of the selected notes when they all have the same one
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorDialog(current: String?, onColor: (String) -> Unit, onDismiss: () -> Unit) {
    ArdoiseDialog(title = stringResource(Res.string.change_color), onDismissRequest = onDismiss) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space3),
            verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space3),
        ) {
            NoteColor.entries.forEach { color ->
                ColorSwatch(
                    color = color.light,
                    selected = current?.equals(color.light, ignoreCase = true) == true,
                    onClick = { onColor(color.light) },
                )
            }
        }
    }
}

/**
 * A colour of the palette, as a round swatch; [selected] with a check. [size] and [onSurface] for
 * the row of the colours of the editor (the swatches on the colour of the note).
 */
@Composable
internal fun ColorSwatch(
    color: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onSurface: Color = ArdoiseTheme.colors.surface,
) {
    val colors = ArdoiseTheme.colors
    val fill = noteColor(color, colors.isDark, onSurface)
    val description =
        if (color == Note.COLOR_DEFAULT) stringResource(Res.string.note_color_default) else color
    val ink = noteInk(fill, color, colors)
    Box(
        modifier =
            modifier
                .size(ArdoiseDimens.accentSwatch)
                .ardoiseFocusRing(colors, CircleShape)
                .clip(CircleShape)
                .background(fill)
                .border(
                    BorderStroke(
                        if (selected) ArdoiseDimens.controlBorder else ArdoiseDimens.lineWidth,
                        if (selected) colors.accent else colors.lineStrong,
                    ),
                    CircleShape,
                )
                .clickable(role = Role.RadioButton, onClick = onClick)
                .semantics {
                    contentDescription = description
                    this.selected = selected
                },
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(ArdoiseIcons.Check, contentDescription = null, tint = ink)
        } else if (color == Note.COLOR_DEFAULT) {
            // The colour by default: "no colour", as the swatch of Android
            Icon(
                NotesIcons.FormatColorReset,
                contentDescription = null,
                tint = colors.inkSecondary,
                modifier = Modifier.size(ArdoiseDimens.iconSmall),
            )
        }
    }
}

/**
 * "Labels" of the selection, as the labels sheet of Android (a dialog on a large screen): the
 * labels as chips, checked when every selected note has them, "−" when some have them; a field that
 * filters them or creates the label typed. A change applies at once.
 *
 * @param onDismiss closes it; `true` if the labels of the notes changed (the selection then ends,
 *   as Android)
 */
@Composable
fun LabelsDialog(model: MainModel, onDismiss: (changed: Boolean) -> Unit) {
    val allLabels by model.labels.collectAsState()
    // Read again when the notes change: the chips follow the labels of the selected notes
    model.notes.collectAsState().value
    var changed by remember { mutableStateOf(false) }
    LabelsDialog(
        allLabels = allLabels.map { it.value },
        labelsOfNotes = model.selectedNotes().map { it.note.labels },
        onToggle = { label, checked ->
            changed = true
            model.setLabelOfSelection(label, checked)
        },
        onCreate = { label ->
            changed = true
            model.createLabelForSelection(label)
        },
        onDismiss = { onDismiss(changed) },
    )
}

/**
 * The labels sheet of Android as a dialog, for the selection or for the note of the editor: the
 * labels as chips, checked when every note of [labelsOfNotes] has them, "−" when some have them; a
 * field that filters them or creates the label typed ([onCreate]). A change applies at once
 * ([onToggle]).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LabelsDialog(
    allLabels: List<String>,
    labelsOfNotes: List<List<String>>,
    onToggle: (label: String, checked: Boolean) -> Unit,
    onCreate: (label: String) -> Unit,
    onDismiss: () -> Unit,
) {
    // The labels of the notes first, fixed while the dialog is open: a chip never moves
    val first = remember { labelsOfNotes.flatten().distinct() }
    var query by remember { mutableStateOf("") }
    val known = allLabels + labelsOfNotes.flatten().distinct().filter { it !in allLabels }
    val ordered = first.filter { it in known } + known.filter { it !in first }
    val needle = query.trim()
    val shown = ordered.filter { needle.isEmpty() || it.contains(needle, ignoreCase = true) }
    val canCreate = needle.isNotEmpty() && known.none { it.equals(needle, ignoreCase = true) }
    val partialText = stringResource(Res.string.label_partial)
    ArdoiseDialog(
        title = stringResource(Res.string.labels),
        onDismissRequest = onDismiss,
        dismissLabel = stringResource(Res.string.close),
    ) {
        ArdoiseSearchField(
            query = query,
            onQueryChange = { query = it },
            placeholder = stringResource(Res.string.search_or_create_label),
            onSearch = {
                if (canCreate) {
                    onCreate(needle)
                    query = ""
                }
            },
        )
        Box(
            modifier =
                Modifier.padding(top = ArdoiseDimens.space4)
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
        ) {
            if (known.isEmpty() && needle.isEmpty()) {
                Text(
                    text = stringResource(Res.string.labels_sheet_empty),
                    style = ArdoiseTheme.textStyles.subtext,
                    color = ArdoiseTheme.colors.inkSecondary,
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2),
                verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2),
            ) {
                shown.forEach { label ->
                    val count = labelsOfNotes.count { label in it }
                    val checked = count == labelsOfNotes.size && count > 0
                    val partial = count in 1 until labelsOfNotes.size
                    ArdoiseChip(
                        text = label,
                        selected = checked,
                        icon = if (partial) ArdoiseIcons.Remove else null,
                        onClick = { onToggle(label, !checked) },
                        modifier =
                            if (partial) Modifier.semantics { stateDescription = partialText }
                            else Modifier,
                    )
                }
            }
        }
        if (canCreate) {
            Row(modifier = Modifier.padding(top = ArdoiseDimens.space2)) {
                ArdoiseButton(
                    text = stringResource(Res.string.create_label_named, needle),
                    onClick = {
                        onCreate(needle)
                        query = ""
                    },
                    variant = ArdoiseButtonVariant.Plain,
                    icon = ArdoiseIcons.Add,
                )
            }
        }
    }
}
