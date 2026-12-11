package com.klaver.notes.desktop.ardoise

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.toUpperCase

/*
 * Components of the navigation menu on the left of the Linux app (mockup
 * `archive/design/app-linux/maquette.html`, classes `.nav`, `.nav.dev`, `.lblhead`, `.mini`). They
 * receive their texts as parameters. The computer has a mouse: the hover state is drawn (`hover`
 * background), and the targets follow the mockup (36 dp for a row, 24 dp for a small button), not
 * the 48 dp of touch.
 */

/** The text of a style with the [weight] font weight (a token of `ArdoiseIntegers`). */
internal fun TextStyle.withWeight(weight: Int): TextStyle = copy(fontWeight = FontWeight(weight))

/**
 * Row of the navigation menu (`.nav`): icon, text, [count] (counter) on the right. [selected]:
 * accent-soft background, on-accent-soft text in semibold, announced as selected; hover: hover
 * background. Height nav-row-height, radius-sm. [compact] (collapsed menu of a narrow window): the
 * icon alone, centred; [text] is then its accessible name and its tooltip. [badge]: a filled
 * (accent) badge at the corner of the collapsed icon, for a number that must show even when
 * collapsed (the open tabs); no effect on the expanded row.
 */
@Composable
fun ArdoiseNavRow(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    count: String? = null,
    compact: Boolean = false,
    badge: String? = null,
) {
    val colors = ArdoiseTheme.colors
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val shape = ArdoiseShapes.small
    val container =
        when {
            selected -> colors.accentSoft
            hovered -> colors.hover
            else -> Color.Transparent
        }
    val content = if (selected) colors.onAccentSoft else colors.ink
    val secondary = if (selected) colors.onAccentSoft else colors.inkSecondary
    val weight = if (selected) ArdoiseIntegers.weightSemibold else ArdoiseIntegers.weightMedium
    val row =
        modifier
            .fillMaxWidth()
            .height(ArdoiseDimens.navRowHeight)
            .ardoiseFocusRing(colors, shape)
            .clip(shape)
            .background(container)
            .hoverable(source)
            .selectable(
                selected = selected,
                interactionSource = source,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
    if (compact) {
        CompactNavRow(text, row) {
            Icon(
                icon,
                contentDescription = text,
                modifier = Modifier.size(ArdoiseDimens.iconSmall),
                tint = secondary,
            )
            if (badge != null) NavBadge(badge, selected)
        }
        return
    }
    Row(
        modifier = row.padding(horizontal = ArdoiseDimens.space3),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space3),
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(ArdoiseDimens.iconSmall),
            tint = secondary,
        )
        Text(
            text = text,
            modifier = Modifier.weight(1f),
            style = ArdoiseTheme.textStyles.subtext.withWeight(weight),
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (count != null) {
            Text(
                text = count,
                style = ArdoiseTheme.textStyles.subtext.withWeight(ArdoiseIntegers.weightMedium),
                color = secondary,
                maxLines = 1,
            )
        }
    }
}

/**
 * "Device" row at the bottom of the menu (`.nav.dev`): small icon, secondary text, [state] ("Up to
 * date") on the right in caption. A single click, without a selected state: it opens the devices
 * screen. [compact]: the icon alone, [text] and [state] in its name and its tooltip. [warning]:
 * [state] in warning (`.nav.dev.warn`, "To update"). [stateDescription]: [state] in full for a
 * screen reader and the name of the compact row, when [state] is too short to be understood alone
 * (a time).
 */
@Composable
fun ArdoiseDeviceRow(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    state: String? = null,
    compact: Boolean = false,
    warning: Boolean = false,
    stateDescription: String? = null,
) {
    val colors = ArdoiseTheme.colors
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val shape = ArdoiseShapes.small
    val said = stateDescription ?: state
    val row =
        modifier
            .fillMaxWidth()
            .semantics { stateDescription?.let { this.stateDescription = it } }
            .height(ArdoiseDimens.navRowHeight)
            .ardoiseFocusRing(colors, shape)
            .clip(shape)
            .background(if (hovered) colors.hover else Color.Transparent)
            .hoverable(source)
            .clickable(
                interactionSource = source,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
    if (compact) {
        val name = if (said != null) "$text · $said" else text
        CompactNavRow(name, row) {
            Icon(
                icon,
                contentDescription = name,
                modifier = Modifier.size(ArdoiseDimens.iconXs),
                tint = colors.inkSecondary,
            )
        }
        return
    }
    Row(
        modifier = row.padding(horizontal = ArdoiseDimens.space3),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space3),
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(ArdoiseDimens.iconXs),
            tint = colors.inkSecondary,
        )
        Text(
            text = text,
            modifier = Modifier.weight(1f),
            style = ArdoiseTheme.textStyles.subtext.withWeight(ArdoiseIntegers.weightMedium),
            color = colors.inkSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (state != null) {
            Text(
                text = state,
                style = ArdoiseTheme.textStyles.caption.withWeight(ArdoiseIntegers.weightMedium),
                color = if (warning) colors.warning else colors.inkSecondary,
                maxLines = 1,
            )
        }
    }
}

/** A row of the collapsed menu: [icon] centred, [text] as the tooltip. */
@Composable
private fun CompactNavRow(text: String, modifier: Modifier, icon: @Composable BoxScope.() -> Unit) {
    ArdoiseTooltip(text) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) { icon() }
    }
}

/**
 * The badge of a collapsed row: [text] in caption semibold, accent background (on-accent-soft on a
 * [selected] row, whose background is already accent-soft), at the top right of the icon. The
 * number is already in the name of the row: the badge is not read on its own.
 */
@Composable
private fun BoxScope.NavBadge(text: String, selected: Boolean) {
    val colors = ArdoiseTheme.colors
    Box(
        modifier =
            Modifier.align(Alignment.Center)
                .offset(x = ArdoiseDimens.space3, y = -ArdoiseDimens.space2)
                .clearAndSetSemantics {}
                .heightIn(min = ArdoiseDimens.iconXs)
                .widthIn(min = ArdoiseDimens.iconXs)
                .clip(ArdoisePillShape)
                .background(if (selected) colors.onAccentSoft else colors.accent)
                .padding(horizontal = ArdoiseDimens.space1),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = ArdoiseTheme.textStyles.caption.withWeight(ArdoiseIntegers.weightSemibold),
            color = if (selected) colors.accentSoft else colors.onAccent,
            maxLines = 1,
        )
    }
}

/**
 * Header of a section of the menu (`.lblhead` + `.cap`): text in capitals (section caption,
 * ink-secondary, announced as a heading) and, on the right, small buttons ([actions], usually
 * [ArdoiseMiniButton]s).
 */
@Composable
fun ArdoiseNavSectionHeader(
    text: String,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val styles = ArdoiseTheme.textStyles
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .height(ArdoiseDimens.controlSm)
                .padding(start = ArdoiseDimens.space3, end = ArdoiseDimens.space1),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space1),
    ) {
        Text(
            text = if (styles.captionSectionAllCaps) text.toUpperCase(Locale.current) else text,
            modifier = Modifier.weight(1f).semantics { heading() },
            style = styles.captionSection,
            color = ArdoiseTheme.colors.inkSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        actions()
    }
}

/**
 * Section title of a column (`.cap`): text in capitals (section caption, ink-secondary, announced
 * as a heading) preceded by an [icon] of icon-xs. The margins around it are those of the column.
 */
@Composable
fun ArdoiseSectionCaption(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    val styles = ArdoiseTheme.textStyles
    val color = ArdoiseTheme.colors.inkSecondary
    Row(
        modifier = modifier.fillMaxWidth().semantics(mergeDescendants = true) { heading() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2),
    ) {
        if (icon != null) {
            Icon(
                icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(ArdoiseDimens.iconXs),
            )
        }
        Text(
            text = if (styles.captionSectionAllCaps) text.toUpperCase(Locale.current) else text,
            style = styles.captionSection,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Small square icon button of control-xs (`.mini`, and `.x` to close a tab): [label] is its
 * accessible name and its tooltip ([tooltip]: another tooltip, with the shortcut of the button). No
 * background at rest; on hover, hover background and icon in [hoverTint]. [tint]: the icon at rest
 * (ink-tertiary for a `.mini`, ink-secondary for a `.x`).
 */
@Composable
fun ArdoiseMiniButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = ArdoiseTheme.colors.inkTertiary,
    hoverTint: Color = ArdoiseTheme.colors.inkSecondary,
    tooltip: String = label,
) {
    val colors = ArdoiseTheme.colors
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val shape = ArdoiseShapes.small
    ArdoiseTooltip(tooltip) {
        Row(
            modifier =
                modifier
                    .size(ArdoiseDimens.controlXs)
                    .ardoiseFocusRing(colors, shape)
                    .clip(shape)
                    .background(if (hovered && enabled) colors.hover else Color.Transparent)
                    .hoverable(source)
                    .clickable(
                        enabled = enabled,
                        interactionSource = source,
                        indication = null,
                        role = Role.Button,
                        onClick = onClick,
                    )
                    .alpha(if (enabled) 1f else ArdoiseDimens.stateDisabled),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                icon,
                contentDescription = label,
                modifier = Modifier.size(ArdoiseDimens.iconXs),
                tint = if (hovered) hoverTint else tint,
            )
        }
    }
}
