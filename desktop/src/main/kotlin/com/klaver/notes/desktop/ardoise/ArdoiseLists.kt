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
 * En-tête de section au-dessus d'un groupe : caption en capitales
 * (`TextAppearance.Ardoise.Caption.Section`), ink-secondary, jamais l'accent ; annoncé comme titre.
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
 * Liste groupée en encart (ListGroup) : le modèle des réglages. Surface `surface`, radius-lg,
 * marges space-4, space-6 sous le groupe ; [header] au-dessus, [footer] (subtext) en dessous.
 * [choice] : les lignes forment un choix exclusif.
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
 * Séparateur entre deux lignes d'un groupe, aligné sur le texte : en retrait de space-4 des deux
 * côtés ; avec une icône de tête, aligné sur le texte au début (après l'icône) et jusqu'au bord de
 * fin (« Ardoise separators » de Commons).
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

/** L'élément de fin d'une ligne : un seul par ligne. */
sealed interface ArdoiseRowTrailing {
    /** Ouvre un écran. */
    data object Chevron : ArdoiseRowTrailing

    /** Choix exclusif dans un groupe `choice` (coche quand sélectionné). */
    data class Selected(val selected: Boolean) : ArdoiseRowTrailing

    /** Interrupteur : toute la ligne le bascule. */
    data class SwitchControl(val checked: Boolean, val onCheckedChange: (Boolean) -> Unit) :
        ArdoiseRowTrailing

    /** Case à cocher : toute la ligne la bascule. */
    data class CheckboxControl(val checked: Boolean, val onCheckedChange: (Boolean) -> Unit) :
        ArdoiseRowTrailing

    /** Un élément à soi, touchable seul (bouton d'icône, petit bouton), comme dans Commons. */
    class Content(val content: @Composable () -> Unit) : ArdoiseRowTrailing
}

/**
 * Ligne de liste (ListRow) et ligne de réglage : row-min (row-min-two-line avec sous-titre), titre
 * en body, sous-titre et [value] en subtext ink-secondary, icône de tête en lead-tile, un seul
 * élément de fin. Un interrupteur ou une case est basculé par toute la ligne. [error] : la ligne
 * dit un échec (icône de tête et sous-titre en danger, titre en ink) ; [warning] : le sous-titre en
 * warning (un état qui demande d'agir, sans échec) ; [below] : sous le texte (une barre de
 * progression), comme dans Commons.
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

/** Le comportement de toute la ligne : bascule, choix exclusif ou simple clic. */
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

/** Ligne de réglage à interrupteur (`SettingsHolder` avec interrupteur sur Android). */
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

/** Ligne de réglage à valeur (titre, valeur actuelle, ouvre un choix au clic). */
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
 * Carte (Card) : `surface` (ou [containerColor], la couleur d'une note), radius-lg, padding
 * space-4, sans bordure ni ombre ; bord surface-edge en contraste élevé. [contentPadding] : sans
 * marge pour une image d'un bord à l'autre (carte d'une note), le contenu pose alors les siennes.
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

/**
 * Le titre d'une carte (headline) et son texte (subtext ink-secondary), pour les cartes simples.
 */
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
