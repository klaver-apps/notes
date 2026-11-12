package com.klaver.notes.desktop.editor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.klaver.notes.desktop.ardoise.ArdoiseButton
import com.klaver.notes.desktop.ardoise.ArdoiseButtonVariant
import com.klaver.notes.desktop.ardoise.ArdoiseCheckbox
import com.klaver.notes.desktop.ardoise.ArdoiseDimens
import com.klaver.notes.desktop.ardoise.ArdoiseIconButton
import com.klaver.notes.desktop.ardoise.ArdoiseIcons
import com.klaver.notes.desktop.ardoise.ArdoiseTheme
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.add_item
import com.klaver.notes.desktop.resources.item
import com.klaver.notes.desktop.resources.remove
import com.klaver.notes.shared.model.NoteItem
import org.jetbrains.compose.resources.stringResource

/**
 * **Provisional** editing of the items of a list in the frame of the editor, until the editor of
 * the lists (sous-étape 11): check, text, remove, add. The changes go to the note as they are made
 * ([NoteEditorState.setItems]); no "Undo" for them yet.
 */
@Composable
internal fun ListItemsDraft(
    items: List<NoteItem>,
    ink: Color,
    placeholder: Color,
    clock: () -> Long,
    onChange: (List<NoteItem>) -> Unit,
) {
    val styles = ArdoiseTheme.textStyles
    val removeLabel = stringResource(Res.string.remove)
    val itemPlaceholder = stringResource(Res.string.item)
    Column(modifier = Modifier.padding(horizontal = ArdoiseDimens.space4)) {
        items.forEachIndexed { index, item ->
            Row(
                modifier =
                    Modifier.fillMaxWidth()
                        .padding(start = if (item.isChild) ArdoiseDimens.space6 else 0.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ArdoiseCheckbox(
                    checked = item.checked,
                    onCheckedChange = { checked ->
                        onChange(
                            items.replaced(
                                index,
                                item.copy(
                                    checked = checked,
                                    checkedTimestamp = if (checked) clock() else null,
                                ),
                            )
                        )
                    },
                )
                val style =
                    styles.body.copy(
                        color = ink,
                        textDecoration = if (item.checked) TextDecoration.LineThrough else null,
                    )
                BasicTextField(
                    value = item.body,
                    onValueChange = { text ->
                        onChange(items.replaced(index, item.copy(body = text)))
                    },
                    textStyle = style,
                    singleLine = true,
                    cursorBrush = SolidColor(ink),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        Box {
                            if (item.body.isEmpty()) {
                                Text(
                                    text = itemPlaceholder,
                                    style = style.copy(color = placeholder),
                                )
                            }
                            inner()
                        }
                    },
                )
                ArdoiseIconButton(
                    ArdoiseIcons.Close,
                    removeLabel,
                    { onChange(items.toMutableList().apply { removeAt(index) }) },
                    tint = ink,
                )
            }
        }
        ArdoiseButton(
            text = stringResource(Res.string.add_item),
            onClick = { onChange(items + NoteItem()) },
            variant = ArdoiseButtonVariant.Plain,
            icon = ArdoiseIcons.Add,
        )
    }
}

private fun List<NoteItem>.replaced(index: Int, item: NoteItem) =
    toMutableList().apply { set(index, item) }
