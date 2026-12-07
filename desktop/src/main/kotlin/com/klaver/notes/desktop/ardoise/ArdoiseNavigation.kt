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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.toUpperCase

/*
 * Composants du menu de navigation à gauche de l'app PC (maquette `archive/design/app-linux/maquette.html`,
 * classes `.nav`, `.nav.dev`, `.lblhead`, `.mini`). Ils reçoivent leurs textes en paramètre. Le PC
 * a une souris : l'état de survol est dessiné (fond `hover`), et les cibles suivent la maquette
 * (36 dp pour une ligne, 24 dp pour un petit bouton), pas les 48 dp du tactile.
 */

/** Le texte d'un style avec la graisse [weight] (un jeton d'`ArdoiseIntegers`). */
internal fun TextStyle.withWeight(weight: Int): TextStyle = copy(fontWeight = FontWeight(weight))

/**
 * Ligne du menu de navigation (`.nav`) : icône, texte, [count] (compteur) à droite. [selected] :
 * fond accent-soft, texte on-accent-soft en semibold, annoncée comme sélectionnée ; survol : fond
 * hover. Hauteur nav-row-height, radius-sm. [compact] (menu replié d'une fenêtre étroite) : l'icône
 * seule, centrée ; [text] est alors son nom accessible et son infobulle. [badge] : une pastille
 * pleine (accent) au coin de l'icône repliée, pour un nombre qui doit se voir même replié (les
 * onglets ouverts) ; sans effet sur la ligne dépliée.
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
 * Ligne « appareil » en bas du menu (`.nav.dev`) : petite icône, texte secondaire, [state] (« À
 * jour ») à droite en caption. Un seul clic, sans état sélectionné : elle ouvre l'écran des
 * appareils. [compact] : l'icône seule, [text] et [state] dans son nom et son infobulle. [warning]
 * : [state] en warning (`.nav.dev.warn`, « À mettre à jour »).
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
) {
    val colors = ArdoiseTheme.colors
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val shape = ArdoiseShapes.small
    val row =
        modifier
            .fillMaxWidth()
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
        val name = if (state != null) "$text · $state" else text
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

/** Une ligne du menu replié : [icon] centrée, [text] en infobulle. */
@Composable
private fun CompactNavRow(text: String, modifier: Modifier, icon: @Composable BoxScope.() -> Unit) {
    ArdoiseTooltip(text) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) { icon() }
    }
}

/**
 * La pastille d'une ligne repliée : [text] en caption semibold, fond accent (on-accent-soft sur une
 * ligne [selected], dont le fond est déjà accent-soft), en haut à droite de l'icône. Le nombre est
 * déjà dans le nom de la ligne : la pastille n'est pas lue à part.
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
 * En-tête d'une section du menu (`.lblhead` + `.cap`) : texte en capitales (caption de section,
 * ink-secondary, annoncé comme titre) et, à droite, des petits boutons ([actions], en général des
 * [ArdoiseMiniButton]).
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
 * Titre de section d'une colonne (`.cap`) : texte en capitales (caption de section, ink-secondary,
 * annoncé comme titre) précédé d'une [icon] de icon-xs. Les marges autour sont celles de la
 * colonne.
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
 * Petit bouton icône carré de control-xs (`.mini`, et `.x` pour fermer un onglet) : [label] est son
 * nom accessible et son infobulle ([tooltip] : une autre infobulle, avec le raccourci du bouton).
 * Sans fond au repos ; au survol, fond hover et icône en [hoverTint]. [tint] : l'icône au repos
 * (ink-tertiary pour un `.mini`, ink-secondary pour un `.x`).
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
