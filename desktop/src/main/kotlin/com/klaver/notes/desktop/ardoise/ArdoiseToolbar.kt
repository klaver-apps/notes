package com.klaver.notes.desktop.ardoise

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics

/*
 * Barre d'outils de l'éditeur et sélecteur grille / liste de la colonne des notes (maquette,
 * classes `.edbar`, `.ibtn`, `.ibtn.on`, `.ibtn.fmt`, `.vsep`, `.seg`). Les boutons de 32 dp
 * (control-sm) sont ceux de la souris ; `ArdoiseIconButton` reste le bouton tactile de 48 dp.
 */

/** Trait de 1 dp en bas d'un élément, dans [color] (bord bas des barres d'onglets et d'outils). */
internal fun Modifier.ardoiseBottomLine(color: Color): Modifier = drawBehind {
    val width = ArdoiseDimens.lineWidth.toPx()
    drawRect(color, Offset(0f, size.height - width), Size(size.width, width))
}

/** La forme d'un [ArdoiseToolButton] : ronde (`.ibtn`) ou aux coins radius-sm (`.ibtn.fmt`). */
enum class ArdoiseToolButtonShape {
    /** Bouton d'action : rond, icône ink-secondary. */
    Round,
    /** Bouton de mise en forme du texte : coins radius-sm, icône ink. */
    Format,
}

/**
 * Bouton icône de la barre d'outils, carré de control-sm. [label] est son nom accessible et son
 * infobulle. [selected] : `null` pour une action simple ; `true` / `false` pour un bouton à deux
 * états (gras, italique), actif en accent-soft avec l'icône [selectedIcon] et annoncé comme
 * sélectionné. [open] : le popup du bouton (menu, rangée, dialogue) est ouvert, fond discret
 * [openColor] (hover sans couleur donnée), sans l'accent d'un bouton allumé. Survol : fond hover.
 * [tooltip] `false` : pas d'infobulle, [label] reste son nom (« − » et « + » du zoom des documents,
 * P17 de 21c).
 */
@Composable
fun ArdoiseToolButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: ArdoiseToolButtonShape = ArdoiseToolButtonShape.Round,
    selected: Boolean? = null,
    selectedIcon: ImageVector = icon,
    enabled: Boolean = true,
    open: Boolean = false,
    openColor: Color = Color.Unspecified,
    tooltip: Boolean = true,
) {
    val colors = ArdoiseTheme.colors
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val active = selected == true
    val buttonShape: Shape =
        if (shape == ArdoiseToolButtonShape.Round) ArdoisePillShape else ArdoiseShapes.small
    val container =
        when {
            active -> colors.accentSoft
            open -> openColor.takeOrElse { colors.hover }
            hovered && enabled -> colors.hover
            else -> Color.Transparent
        }
    val tint =
        when {
            active -> colors.onAccentSoft
            shape == ArdoiseToolButtonShape.Format -> colors.ink
            else -> colors.inkSecondary
        }
    val button: @Composable () -> Unit = {
        Box(
            modifier =
                modifier
                    .size(ArdoiseDimens.controlSm)
                    .ardoiseFocusRing(colors, buttonShape)
                    .clip(buttonShape)
                    .background(container)
                    .hoverable(source)
                    .clickable(
                        enabled = enabled,
                        interactionSource = source,
                        indication = null,
                        role = Role.Button,
                        onClick = onClick,
                    )
                    .then(
                        if (selected != null) Modifier.semantics { this.selected = active }
                        else Modifier
                    )
                    .semantics { this[ToolButtonOpenKey] = open }
                    .alpha(if (enabled) 1f else ArdoiseDimens.stateDisabled),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (active) selectedIcon else icon,
                contentDescription = label,
                modifier = Modifier.size(ArdoiseDimens.iconSmall),
                tint = tint,
            )
        }
    }
    if (tooltip) ArdoiseTooltip(label, content = button) else button()
}

/** Pour les tests : le popup d'un [ArdoiseToolButton] (menu, rangée, dialogue) est-il ouvert ? */
val ToolButtonOpenKey = SemanticsPropertyKey<Boolean>("ToolButtonOpen")

/** Séparateur vertical d'une barre d'outils (`.vsep`) : trait line de la hauteur d'une icône. */
@Composable
fun ArdoiseToolbarSeparator(modifier: Modifier = Modifier) {
    Box(
        modifier
            .padding(horizontal = ArdoiseDimens.space1)
            .width(ArdoiseDimens.lineWidth)
            .height(ArdoiseDimens.iconSmall)
            .background(ArdoiseTheme.colors.line)
    )
}

/**
 * Barre d'outils de l'éditeur (`.edbar`) : toolbar-height, boutons à la suite avec un écart de
 * space-1, trait line en bas. Le fond est celui de son parent (la couleur de la note).
 */
@Composable
fun ArdoiseToolbar(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .height(ArdoiseDimens.toolbarHeight)
                .ardoiseBottomLine(ArdoiseTheme.colors.line)
                .padding(horizontal = ArdoiseDimens.space3),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space1),
        content = content,
    )
}

/** Une option d'un [ArdoiseIconSegmented] : son icône et son nom (accessible et infobulle). */
data class ArdoiseIconSegment(val icon: ImageVector, val label: String)

/**
 * Sélecteur segmenté à boutons icônes (`.seg`, grille / liste) : piste surface-high en pilule,
 * segment actif accent-soft, chaque bouton carré de control-sm. [label] nomme le groupe. Un clic
 * sur le segment déjà actif ne fait rien.
 */
@Composable
fun ArdoiseIconSegmented(
    segments: List<ArdoiseIconSegment>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
) {
    val colors = ArdoiseTheme.colors
    Row(
        modifier =
            modifier
                .clip(ArdoisePillShape)
                .background(colors.surfaceHigh)
                .padding(ArdoiseDimens.space1)
                .selectableGroup()
                .semantics { contentDescription = label },
        horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space1),
    ) {
        segments.forEachIndexed { index, segment ->
            val source = remember { MutableInteractionSource() }
            val hovered by source.collectIsHoveredAsState()
            val isSelected = index == selectedIndex
            ArdoiseTooltip(segment.label) {
                Box(
                    modifier =
                        Modifier.size(ArdoiseDimens.controlSm)
                            .ardoiseFocusRing(colors, ArdoisePillShape)
                            .clip(ArdoisePillShape)
                            .background(
                                when {
                                    isSelected -> colors.accentSoft
                                    hovered -> colors.hover
                                    else -> Color.Transparent
                                }
                            )
                            .hoverable(source)
                            .selectable(
                                selected = isSelected,
                                interactionSource = source,
                                indication = null,
                                role = Role.RadioButton,
                                onClick = { if (!isSelected) onSelect(index) },
                            ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        segment.icon,
                        contentDescription = segment.label,
                        modifier = Modifier.size(ArdoiseDimens.iconXs),
                        tint = if (isSelected) colors.onAccentSoft else colors.inkSecondary,
                    )
                }
            }
        }
    }
}
