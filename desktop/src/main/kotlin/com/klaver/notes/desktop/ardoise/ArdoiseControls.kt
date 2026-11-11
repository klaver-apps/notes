package com.klaver.notes.desktop.ardoise

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxColors
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonColors
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

/**
 * Couleurs de l'interrupteur : éteint surface-high et bord line-strong, allumé accent avec une
 * coche.
 */
@Composable
fun ardoiseSwitchColors(): SwitchColors {
    val colors = ArdoiseTheme.colors
    val disabled = colors.inkTertiary.copy(alpha = ArdoiseDimens.stateDisabled)
    return SwitchDefaults.colors(
        checkedThumbColor = colors.onAccent,
        checkedTrackColor = colors.accent,
        checkedIconColor = colors.accent,
        checkedBorderColor = colors.accent,
        uncheckedThumbColor = colors.lineStrong,
        uncheckedTrackColor = colors.surfaceHigh,
        uncheckedBorderColor = colors.lineStrong,
        uncheckedIconColor = colors.surfaceHigh,
        disabledCheckedTrackColor = disabled,
        disabledUncheckedBorderColor = disabled,
        disabledUncheckedThumbColor = disabled,
    )
}

/**
 * La coche du pouce, toujours affichée quand l'interrupteur est allumé (l'état ne tient pas qu'à la
 * couleur).
 */
fun ardoiseSwitchThumb(checked: Boolean): (@Composable () -> Unit)? =
    if (checked) {
        {
            Icon(
                ArdoiseIcons.Check,
                contentDescription = null,
                modifier = Modifier.size(SwitchDefaults.IconSize),
            )
        }
    } else null

/** Interrupteur Ardoise (Switch). */
@Composable
fun ArdoiseSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier.ardoiseFocusRing(ArdoiseTheme.colors, ArdoisePillShape),
        enabled = enabled,
        thumbContent = ardoiseSwitchThumb(checked),
        colors = ardoiseSwitchColors(),
    )
}

/** Couleurs de la case à cocher : bord line-strong, coche on-accent sur accent. */
@Composable
fun ardoiseCheckboxColors(): CheckboxColors {
    val colors = ArdoiseTheme.colors
    return CheckboxDefaults.colors(
        checkedColor = colors.accent,
        uncheckedColor = colors.lineStrong,
        checkmarkColor = colors.onAccent,
        disabledCheckedColor = colors.inkTertiary,
        disabledUncheckedColor = colors.inkTertiary,
    )
}

/** Case à cocher Ardoise (Checkbox). */
@Composable
fun ArdoiseCheckbox(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Checkbox(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled,
        colors = ardoiseCheckboxColors(),
    )
}

/** Couleurs du bouton radio : anneau line-strong, accent quand sélectionné. */
@Composable
fun ardoiseRadioButtonColors(): RadioButtonColors {
    val colors = ArdoiseTheme.colors
    return RadioButtonDefaults.colors(
        selectedColor = colors.accent,
        unselectedColor = colors.lineStrong,
        disabledSelectedColor = colors.inkTertiary,
        disabledUnselectedColor = colors.inkTertiary,
    )
}

/**
 * Une option radio (Radio) : toute la ligne (touch-min) est sélectionnable. Dans un
 * `selectableGroup()`.
 */
@Composable
fun ArdoiseRadioRow(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = ArdoiseDimens.touchMin)
                .selectable(
                    selected = selected,
                    enabled = enabled,
                    role = Role.RadioButton,
                    onClick = onClick,
                )
                .padding(horizontal = ArdoiseDimens.space5),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space3),
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            enabled = enabled,
            colors = ardoiseRadioButtonColors(),
        )
        Text(
            text = text,
            style = ArdoiseTheme.textStyles.body,
            color = if (enabled) ArdoiseTheme.colors.ink else ArdoiseTheme.colors.inkTertiary,
        )
    }
}

/**
 * Puce de filtre (Chip, `Widget.Ardoise.Chip.Filter`) : control-sm, radius-sm, bord line-strong,
 * libellé en label ; sélectionnée en accent-soft avec une coche.
 */
@Composable
fun ArdoiseChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    val colors = ArdoiseTheme.colors
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(text = text, style = MaterialTheme.typography.labelLarge) },
        modifier =
            modifier
                .heightIn(min = ArdoiseDimens.controlSm)
                .ardoiseFocusRing(colors, ArdoiseShapes.small),
        leadingIcon =
            when {
                selected -> {
                    {
                        Icon(
                            ArdoiseIcons.Check,
                            contentDescription = null,
                            modifier = Modifier.size(FilterChipDefaults.IconSize),
                        )
                    }
                }
                icon != null -> {
                    {
                        Icon(
                            icon,
                            contentDescription = null,
                            modifier = Modifier.size(FilterChipDefaults.IconSize),
                        )
                    }
                }
                else -> null
            },
        shape = ArdoiseShapes.small,
        colors =
            FilterChipDefaults.filterChipColors(
                selectedContainerColor = colors.accentSoft,
                selectedLabelColor = colors.onAccentSoft,
                selectedLeadingIconColor = colors.onAccentSoft,
                labelColor = colors.ink,
                iconColor = colors.inkSecondary,
            ),
        border =
            FilterChipDefaults.filterChipBorder(
                enabled = true,
                selected = selected,
                borderColor = colors.lineStrong,
                selectedBorderColor = colors.accentSoft,
            ),
    )
}

/**
 * Puce d'information (`Widget.Ardoise.Chip.Assist` : pièce jointe, rappel, étiquette) :
 * surface-high, ink, sans bordure, radius-sm, icône icon-small en ink-secondary.
 */
@Composable
fun ArdoiseInfoChip(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    onClick: () -> Unit = {},
) {
    val colors = ArdoiseTheme.colors
    AssistChip(
        onClick = onClick,
        label = { Text(text = text, style = MaterialTheme.typography.labelLarge) },
        modifier = modifier.heightIn(min = ArdoiseDimens.controlSm),
        leadingIcon =
            icon?.let {
                {
                    Icon(
                        it,
                        contentDescription = null,
                        modifier = Modifier.size(ArdoiseDimens.iconSmall),
                    )
                }
            },
        shape = ArdoiseShapes.small,
        colors =
            AssistChipDefaults.assistChipColors(
                containerColor = colors.surfaceHigh,
                labelColor = colors.ink,
                leadingIconContentColor = colors.inkSecondary,
            ),
        border = null,
    )
}

/**
 * Contrôle segmenté (SegmentedControl) : choix exclusif entre 2 et 4 options courtes. Piste
 * surface-high en pilule, segment actif accent-soft, control-md.
 */
@Composable
fun ArdoiseSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
) {
    val colors = ArdoiseTheme.colors
    SingleChoiceSegmentedButtonRow(
        modifier = modifier.fillMaxWidth().semantics { contentDescription = label }
    ) {
        options.forEachIndexed { index, option ->
            SegmentedButton(
                selected = index == selectedIndex,
                onClick = { if (index != selectedIndex) onSelect(index) },
                shape =
                    SegmentedButtonDefaults.itemShape(
                        index = index,
                        count = options.size,
                        baseShape = ArdoisePillShape,
                    ),
                colors =
                    SegmentedButtonDefaults.colors(
                        activeContainerColor = colors.accentSoft,
                        activeContentColor = colors.onAccentSoft,
                        activeBorderColor = colors.surfaceHigh,
                        inactiveContainerColor = colors.surfaceHigh,
                        inactiveContentColor = colors.ink,
                        inactiveBorderColor = colors.surfaceHigh,
                    ),
                icon = {},
                label = { Text(text = option, style = MaterialTheme.typography.labelLarge) },
            )
        }
    }
}
