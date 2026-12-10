package com.klaver.notes.desktop.ardoise

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.toUpperCase
import androidx.compose.ui.unit.dp

/**
 * Section header above a group: caption in capitals (`TextAppearance.Ardoise.Caption.Section`),
 * ink-secondary, never the accent; announced as a heading.
 */
@Composable
fun ArdoiseSectionHeader(text: String, modifier: Modifier = Modifier) {
    val styles = ArdoiseTheme.textStyles
    Text(
        text = if (styles.captionSectionAllCaps) text.toUpperCase(Locale.current) else text,
        modifier =
            modifier
                .padding(
                    start = ArdoiseDimens.space4,
                    end = ArdoiseDimens.space4,
                    bottom = ArdoiseDimens.space2,
                )
                .semantics { heading() },
        style = styles.captionSection,
        color = ArdoiseTheme.colors.inkSecondary,
    )
}

/**
 * Inset grouped list (ListGroup): the model of the settings. `surface` surface, radius-lg, space-4
 * margins, space-6 under the group; [header] above, [footer] (subtext) below. [choice]: the rows
 * form an exclusive choice.
 */
@Composable
fun ArdoiseListGroup(
    modifier: Modifier = Modifier,
    header: String? = null,
    footer: String? = null,
    choice: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = ArdoiseDimens.space4)
                .padding(bottom = ArdoiseDimens.space6)
    ) {
        if (header != null) ArdoiseSectionHeader(text = header)
        Surface(
            shape = ArdoiseShapes.large,
            color = ArdoiseTheme.colors.surface,
            modifier = Modifier.fillMaxWidth().ardoiseSurfaceEdge(ArdoiseShapes.large),
        ) {
            Column(
                modifier = if (choice) Modifier.selectableGroup() else Modifier,
                content = content,
            )
        }
        if (footer != null) {
            Text(
                text = footer,
                modifier =
                    Modifier.padding(horizontal = ArdoiseDimens.space4)
                        .padding(top = ArdoiseDimens.space2),
                style = ArdoiseTheme.textStyles.subtext,
                color = ArdoiseTheme.colors.inkSecondary,
            )
        }
    }
}

/**
 * Separator between two rows of a group, aligned on the text: inset by space-4 on both sides; with
 * a leading icon, aligned on the text at the start (after the icon) and up to the end edge
 * (Commons' "Ardoise separators").
 */
@Composable
fun ArdoiseListDivider(modifier: Modifier = Modifier, hasLeadingIcon: Boolean = false) {
    val start =
        if (hasLeadingIcon) ArdoiseDimens.space4 + ArdoiseDimens.leadTile + ArdoiseDimens.space3
        else ArdoiseDimens.space4
    val end = if (hasLeadingIcon) 0.dp else ArdoiseDimens.space4
    HorizontalDivider(
        modifier = modifier.padding(start = start, end = end),
        thickness = ArdoiseDimens.lineWidth,
        color = ArdoiseTheme.colors.line,
    )
}

/** The trailing element of a row: only one per row. */
sealed interface ArdoiseRowTrailing {
    /** Opens a screen. */
    data object Chevron : ArdoiseRowTrailing

    /** Exclusive choice in a `choice` group (check mark when selected). */
    data class Selected(val selected: Boolean) : ArdoiseRowTrailing

    /** Switch: the whole row toggles it. */
    data class SwitchControl(val checked: Boolean, val onCheckedChange: (Boolean) -> Unit) :
        ArdoiseRowTrailing

    /** Checkbox: the whole row toggles it. */
    data class CheckboxControl(val checked: Boolean, val onCheckedChange: (Boolean) -> Unit) :
        ArdoiseRowTrailing

    /** An element of its own, touchable alone (icon button, small button), as in Commons. */
    class Content(val content: @Composable () -> Unit) : ArdoiseRowTrailing
}

/**
 * List row (ListRow) and settings row: row-min (row-min-two-line with a subtitle), title in body,
 * subtitle and [value] in subtext ink-secondary, leading icon in lead-tile, a single trailing
 * element. A switch or a checkbox is toggled by the whole row. [error]: the row tells of a failure
 * (leading icon and subtitle in danger, title in ink); [warning]: the subtitle in warning (a state
 * that asks for action, without failure); [below]: under the text (a progress bar), as in Commons.
 */
@Composable
fun ArdoiseListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    value: String? = null,
    leadingIcon: ImageVector? = null,
    trailing: ArdoiseRowTrailing? = null,
    destructive: Boolean = false,
    enabled: Boolean = true,
    error: Boolean = false,
    warning: Boolean = false,
    below: (@Composable ColumnScope.() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val colors = ArdoiseTheme.colors
    val styles = ArdoiseTheme.textStyles
    val titleColor =
        when {
            !enabled -> colors.inkTertiary
            destructive -> colors.danger
            else -> colors.ink
        }
    val secondaryColor = if (enabled) colors.inkSecondary else colors.inkTertiary
    val subtitleColor =
        when {
            error && enabled -> colors.danger
            warning && enabled -> colors.warning
            else -> secondaryColor
        }
    val minHeight = if (subtitle != null) ArdoiseDimens.rowMinTwoLine else ArdoiseDimens.rowMin
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = minHeight)
                .ardoiseFocusRing(colors, RectangleShape)
                .rowInteraction(trailing, enabled, onClick)
                .padding(horizontal = ArdoiseDimens.space4, vertical = ArdoiseDimens.space2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space3),
    ) {
        if (leadingIcon != null) {
            Box(
                modifier = Modifier.size(ArdoiseDimens.leadTile),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    leadingIcon,
                    contentDescription = null,
                    tint = if (destructive || error) colors.danger else colors.inkSecondary,
                    modifier = Modifier.size(ArdoiseDimens.icon),
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = styles.body, color = titleColor)
            if (subtitle != null)
                Text(text = subtitle, style = styles.subtext, color = subtitleColor)
            below?.invoke(this)
        }
        if (value != null) Text(text = value, style = styles.subtext, color = secondaryColor)
        RowTrailing(trailing, enabled)
    }
}

/** The behaviour of the whole row: toggle, exclusive choice or simple click. */
private fun Modifier.rowInteraction(
    trailing: ArdoiseRowTrailing?,
    enabled: Boolean,
    onClick: (() -> Unit)?,
) =
    this then
        when (trailing) {
            is ArdoiseRowTrailing.SwitchControl ->
                Modifier.toggleable(
                    trailing.checked,
                    enabled = enabled,
                    role = Role.Switch,
                    onValueChange = trailing.onCheckedChange,
                )
            is ArdoiseRowTrailing.CheckboxControl ->
                Modifier.toggleable(
                    trailing.checked,
                    enabled = enabled,
                    role = Role.Checkbox,
                    onValueChange = trailing.onCheckedChange,
                )
            is ArdoiseRowTrailing.Selected ->
                Modifier.selectable(
                    trailing.selected,
                    enabled = enabled,
                    role = Role.RadioButton,
                    onClick = { onClick?.invoke() },
                )
            else ->
                if (onClick != null) Modifier.clickable(enabled = enabled, onClick = onClick)
                else Modifier
        }

@Composable
private fun RowTrailing(trailing: ArdoiseRowTrailing?, enabled: Boolean) {
    val colors = ArdoiseTheme.colors
    when (trailing) {
        ArdoiseRowTrailing.Chevron ->
            Icon(ArdoiseIcons.ChevronRight, contentDescription = null, tint = colors.inkSecondary)
        is ArdoiseRowTrailing.Selected ->
            if (trailing.selected)
                Icon(ArdoiseIcons.Check, contentDescription = null, tint = colors.accent)
        is ArdoiseRowTrailing.SwitchControl ->
            Switch(
                checked = trailing.checked,
                onCheckedChange = null,
                enabled = enabled,
                thumbContent = ardoiseSwitchThumb(trailing.checked),
                colors = ardoiseSwitchColors(),
            )
        is ArdoiseRowTrailing.CheckboxControl ->
            Checkbox(
                checked = trailing.checked,
                onCheckedChange = null,
                enabled = enabled,
                colors = ardoiseCheckboxColors(),
            )
        is ArdoiseRowTrailing.Content -> trailing.content()
        null -> Unit
    }
}

/** Settings row with a switch (`SettingsHolder` with a switch on Android). */
@Composable
fun ArdoiseSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true,
) =
    ArdoiseListRow(
        title = title,
        modifier = modifier,
        subtitle = subtitle,
        leadingIcon = leadingIcon,
        trailing = ArdoiseRowTrailing.SwitchControl(checked, onCheckedChange),
        enabled = enabled,
    )

/** Settings row with a value (title, current value, opens a choice on click). */
@Composable
fun ArdoiseValueRow(
    title: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true,
) =
    ArdoiseListRow(
        title = title,
        modifier = modifier,
        subtitle = value,
        leadingIcon = leadingIcon,
        enabled = enabled,
        onClick = onClick,
    )

/**
 * Card (Card): `surface` (or [containerColor], the colour of a note), radius-lg, space-4 padding,
 * without border nor shadow; surface-edge border in high contrast. [contentPadding]: without margin
 * for an image from edge to edge (card of a note), the content then sets its own.
 */
@Composable
fun ArdoiseCard(
    modifier: Modifier = Modifier,
    containerColor: Color = ArdoiseTheme.colors.surface,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(ArdoiseDimens.space4),
    contentColor: Color = ArdoiseTheme.colors.ink,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = ArdoiseTheme.colors
    val shape = ArdoiseShapes.large
    val cardColors =
        CardDefaults.cardColors(containerColor = containerColor, contentColor = contentColor)
    val border =
        when {
            selected ->
                androidx.compose.foundation.BorderStroke(ArdoiseDimens.controlBorder, colors.accent)
            colors.isHighContrast ->
                androidx.compose.foundation.BorderStroke(
                    ArdoiseDimens.lineWidth,
                    colors.surfaceEdge,
                )
            else -> null
        }
    val inner: @Composable ColumnScope.() -> Unit = {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
    if (onClick != null) {
        Card(
            onClick = onClick,
            modifier = modifier.ardoiseFocusRing(colors, shape),
            shape = shape,
            colors = cardColors,
            border = border,
            content = inner,
        )
    } else {
        Card(
            modifier = modifier,
            shape = shape,
            colors = cardColors,
            border = border,
            content = inner,
        )
    }
}

/** The title of a card (headline) and its text (subtext ink-secondary), for simple cards. */
@Composable
fun ArdoiseCardText(title: String?, body: String?, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space1)) {
        if (title != null)
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = ArdoiseTheme.colors.ink,
            )
        if (body != null)
            Text(
                text = body,
                style = ArdoiseTheme.textStyles.subtext,
                color = ArdoiseTheme.colors.inkSecondary,
            )
    }
}
