package com.klaver.notes.desktop.ardoise

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp

/*
 * Labels and pills of the Linux app (mockup, classes `.chip`, `.chip.add`, `.tag`, `.pill`): the
 * label in the document, the dotted add chip, the label of a card and the pill of a card (duration
 * of a sound, reminder…). The filter and information chips of the design (`ArdoiseChip`,
 * `ArdoiseInfoChip`) keep their touch shape.
 */

/**
 * Label of a note in the document (`.chip`): control-sm, radius-sm, surface-high background, text
 * in subtext medium. Clickable if [onClick] is given (it then opens the labels of the note).
 * [containerColor] and [contentColor]: background and text on a coloured note.
 */
@Composable
fun ArdoiseLabelChip(
    text: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    containerColor: Color = ArdoiseTheme.colors.surfaceHigh,
    contentColor: Color = ArdoiseTheme.colors.ink,
) {
    val colors = ArdoiseTheme.colors
    val shape = ArdoiseShapes.small
    Row(
        modifier =
            modifier
                .height(ArdoiseDimens.controlSm)
                .then(if (onClick != null) Modifier.ardoiseFocusRing(colors, shape) else Modifier)
                .clip(shape)
                .background(containerColor)
                .then(
                    if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick)
                    else Modifier
                )
                .padding(horizontal = ArdoiseDimens.space3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = ArdoiseTheme.textStyles.subtext.withWeight(ArdoiseIntegers.weightMedium),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Add chip (`.chip.add`, "+ Label"): like [ArdoiseLabelChip] but without background, dotted
 * line-strong border, text and [icon] in ink-secondary; on hover, hover background.
 */
@Composable
fun ArdoiseAddChip(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector = ArdoiseIcons.Add,
) {
    val colors = ArdoiseTheme.colors
    val shape = ArdoiseShapes.small
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    Row(
        modifier =
            modifier
                .height(ArdoiseDimens.controlSm)
                .ardoiseFocusRing(colors, shape)
                .clip(shape)
                .background(if (hovered) colors.hover else Color.Transparent)
                .dashedBorder(colors.lineStrong, ArdoiseDimens.radiusSm)
                .hoverable(source)
                .clickable(
                    interactionSource = source,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                )
                .padding(horizontal = ArdoiseDimens.space3),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2),
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(ArdoiseDimens.iconXs),
            tint = colors.inkSecondary,
        )
        Text(
            text = text,
            style = ArdoiseTheme.textStyles.subtext.withWeight(ArdoiseIntegers.weightMedium),
            color = colors.inkSecondary,
            maxLines = 1,
        )
    }
}

/** Dotted border of a line-width stroke, rounded by [radius], dashes three times that stroke. */
private fun Modifier.dashedBorder(color: Color, radius: Dp): Modifier = drawBehind {
    val stroke = ArdoiseDimens.lineWidth.toPx()
    val dash = stroke * DASH_FACTOR
    drawRoundRect(
        color = color,
        topLeft = Offset(stroke / 2, stroke / 2),
        size = Size(size.width - stroke, size.height - stroke),
        cornerRadius = CornerRadius(radius.toPx()),
        style =
            Stroke(
                width = stroke,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash)),
            ),
    )
}

private const val DASH_FACTOR = 3f

/**
 * Label of a card (`.tag`): control-xs, radius-sm, hover background, text in caption medium
 * ink-secondary. It is not clickable: the whole card is. On a coloured note, [containerColor] and
 * [contentColor] follow the ink of the note.
 */
@Composable
fun ArdoiseTag(
    text: String,
    modifier: Modifier = Modifier,
    containerColor: Color = ArdoiseTheme.colors.hover,
    contentColor: Color = ArdoiseTheme.colors.inkSecondary,
) {
    Row(
        modifier =
            modifier
                .height(ArdoiseDimens.controlXs)
                .clip(ArdoiseShapes.small)
                .background(containerColor)
                .padding(horizontal = ArdoiseDimens.space2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = ArdoiseTheme.textStyles.caption.withWeight(ArdoiseIntegers.weightMedium),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Pill of a card (`.pill`): control-xs, radius-sm, hover background, optional [icon] (duration of a
 * sound with its play arrow) and caption text in ink. [trailingIcon]: an icon after the text
 * (repeated reminder); [strikethrough]: struck-through text (past reminder). On a coloured note,
 * [containerColor] and [contentColor] follow the ink of the note.
 */
@Composable
fun ArdoisePill(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    strikethrough: Boolean = false,
    containerColor: Color = ArdoiseTheme.colors.hover,
    contentColor: Color = ArdoiseTheme.colors.ink,
) {
    Row(
        modifier =
            modifier
                .height(ArdoiseDimens.controlXs)
                .clip(ArdoiseShapes.small)
                .background(containerColor)
                .padding(horizontal = ArdoiseDimens.space3),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2),
    ) {
        if (icon != null) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(ArdoiseDimens.iconXs),
                tint = contentColor,
            )
        }
        Text(
            text = text,
            style =
                ArdoiseTheme.textStyles.caption.copy(
                    textDecoration = if (strikethrough) TextDecoration.LineThrough else null
                ),
            color = contentColor,
            maxLines = 1,
        )
        if (trailingIcon != null) {
            Icon(
                trailingIcon,
                contentDescription = null,
                modifier = Modifier.size(ArdoiseDimens.iconXs),
                tint = contentColor,
            )
        }
    }
}
