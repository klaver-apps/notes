package com.klaver.notes.desktop.editor.document

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import com.klaver.notes.desktop.ardoise.ArdoiseDimens
import com.klaver.notes.desktop.ardoise.ArdoisePillShape
import com.klaver.notes.desktop.ardoise.ArdoiseShapes
import com.klaver.notes.desktop.ardoise.ArdoiseTheme
import com.klaver.notes.desktop.ardoise.ArdoiseTooltip
import com.klaver.notes.desktop.ardoise.ardoiseFocusRing
import com.klaver.notes.desktop.editor.shortcut
import com.klaver.notes.desktop.editor.withShortcut
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.go_to_page
import com.klaver.notes.desktop.resources.page_of
import org.jetbrains.compose.resources.stringResource

/** "Page 3 of 12" that opens the field, for the tests. */
const val PAGE_NUMBER_TAG = "page-number"

/** The field where the number of a page is typed, for the tests. */
const val PAGE_NUMBER_FIELD_TAG = "page-number-field"

/**
 * "Page 3 of 12" of a reader of pages, which is a field as in the basic viewers of PDF (P13 of 21c
 * of `archive/document-scanning`, asked by the user): a click on it (or Ctrl+G, [editing] set by
 * the screen) opens the field on the page [shown], its number selected; a number and Enter go to
 * that page ([onGo], within 1 and [count]: a number beyond the last page goes to the last one, 0 to
 * the first), Escape or a click elsewhere leave it as it was ([onEditing] `false`). Only digits are
 * typed, as many as [count] has.
 */
@Composable
internal fun PageNumberField(
    shown: Int,
    count: Int,
    editing: Boolean,
    onEditing: (Boolean) -> Unit,
    onGo: (Int) -> Unit,
    modifier: Modifier = Modifier,
    style: TextStyle = ArdoiseTheme.textStyles.subtext,
) {
    if (count <= 0) return
    val colors = ArdoiseTheme.colors
    val number = shown.coerceIn(1, count)
    val label = withShortcut(stringResource(Res.string.go_to_page), shortcut("G"))
    if (!editing) {
        ArdoiseTooltip(label, above = true) {
            Text(
                text = stringResource(Res.string.page_of, number, count),
                style = style,
                color = colors.inkSecondary,
                maxLines = 1,
                modifier =
                    modifier
                        .clip(ArdoisePillShape)
                        .clickable(role = Role.Button, onClickLabel = label) { onEditing(true) }
                        .ardoiseFocusRing(colors, ArdoisePillShape)
                        .padding(horizontal = ArdoiseDimens.space2, vertical = ArdoiseDimens.space1)
                        .testTag(PAGE_NUMBER_TAG),
            )
        }
        return
    }
    // "Page " and " of 12" around the field, in the words of the language
    val (before, after) = pageOfParts(stringResource(Res.string.page_of, MARKER, count))
    val digits = count.toString().length
    var value by remember {
        val text = number.toString()
        mutableStateOf(TextFieldValue(text, TextRange(0, text.length)))
    }
    val focus = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        try {
            focus.requestFocus()
        } catch (_: IllegalStateException) {
            // Not laid out
        }
    }
    val measurer = rememberTextMeasurer()
    val width =
        with(LocalDensity.current) {
            measurer.measure("0".repeat(digits), style).size.width.toDp()
        } + ArdoiseDimens.space2 * 2
    val description = stringResource(Res.string.go_to_page)
    Row(
        modifier = modifier.padding(horizontal = ArdoiseDimens.space2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(before, style = style, color = colors.inkSecondary, maxLines = 1)
        BasicTextField(
            value = value,
            onValueChange = { typed ->
                if (typed.text.length <= digits && typed.text.all { it in '0'..'9' }) {
                    value = typed
                }
            },
            singleLine = true,
            textStyle = style.copy(color = colors.ink, textAlign = TextAlign.Center),
            cursorBrush = SolidColor(colors.accent),
            modifier =
                Modifier.width(width)
                    .border(ArdoiseDimens.lineWidth, colors.accent, ArdoiseShapes.extraSmall)
                    .padding(horizontal = ArdoiseDimens.space1)
                    .focusRequester(focus)
                    .onFocusChanged {
                        // A click elsewhere: left as it was
                        if (focused && !it.isFocused) onEditing(false)
                        focused = it.isFocused
                    }
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (event.key) {
                            Key.Enter,
                            Key.NumPadEnter -> {
                                value.text.toIntOrNull()?.let { onGo(it.coerceIn(1, count)) }
                                onEditing(false)
                                true
                            }
                            Key.Escape -> {
                                onEditing(false)
                                true
                            }
                            else -> false
                        }
                    }
                    .semantics { contentDescription = description }
                    .testTag(PAGE_NUMBER_FIELD_TAG),
        )
        Text(after, style = style, color = colors.inkSecondary, maxLines = 1)
    }
}

/**
 * The words of [text] ("Page 999999999 of 12", `page_of` with [MARKER] for the number of the page)
 * before and after that number.
 */
internal fun pageOfParts(text: String): Pair<String, String> {
    val marker = MARKER.toString()
    val at = text.indexOf(marker)
    return if (at < 0) "" to text else text.take(at) to text.substring(at + marker.length)
}

/** A number of page no document has, put in its place to find the words around it. */
private const val MARKER = 999_999_999
