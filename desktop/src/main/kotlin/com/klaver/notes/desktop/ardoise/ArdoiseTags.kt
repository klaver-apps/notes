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
 * Étiquettes et pastilles de l'app PC (maquette, classes `.chip`, `.chip.add`, `.tag`, `.pill`) :
 * l'étiquette dans le document, l'ajout en pointillés, l'étiquette d'une carte et la pastille d'une
 * carte (durée d'un son, rappel…). Les puces de filtre et d'information d'Ardoise
 * (`ArdoiseChip`, `ArdoiseInfoChip`) gardent leur forme tactile.
 */

/**
 * Étiquette d'une note dans le document (`.chip`) : control-sm, radius-sm, fond surface-high, texte
 * subtext medium. Cliquable si [onClick] est donné (elle ouvre alors les étiquettes de la note).
 * [containerColor] et [contentColor] : fond et texte sur une note de couleur.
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
 * Puce d'ajout (`.chip.add`, « + Étiquette ») : comme [ArdoiseLabelChip] mais sans fond, bord
 * pointillé line-strong, texte et [icon] en ink-secondary ; au survol, fond hover.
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

/** Bord pointillé d'un trait line-width, arrondi de [radius], tirets de trois fois ce trait. */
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
 * Étiquette d'une carte (`.tag`) : control-xs, radius-sm, fond hover, texte caption medium en
 * ink-secondary. Elle n'est pas cliquable : toute la carte l'est. Sur une note de couleur,
 * [containerColor] et [contentColor] suivent l'encre de la note.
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
 * Pastille d'une carte (`.pill`) : control-xs, radius-sm, fond hover, [icon] éventuelle (durée d'un
 * son avec sa flèche de lecture) et texte caption en ink. [trailingIcon] : une icône après le texte
 * (rappel répété) ; [strikethrough] : texte barré (rappel passé). Sur une note de couleur,
 * [containerColor] et [contentColor] suivent l'encre de la note.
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
