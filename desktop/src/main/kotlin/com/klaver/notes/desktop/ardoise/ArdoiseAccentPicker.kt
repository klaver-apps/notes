package com.klaver.notes.desktop.ardoise

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.accent_amber
import com.klaver.notes.desktop.resources.accent_coral
import com.klaver.notes.desktop.resources.accent_lavender
import com.klaver.notes.desktop.resources.accent_mint
import com.klaver.notes.desktop.resources.accent_ocean
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Tag of each swatch of [ArdoiseAccentPicker] (tests): the prefix, then the name of the accent. */
const val ACCENT_SWATCH_TAG = "accent-"

/** Label of each accent (Commons `AccentChoice.labelRes`). */
val ArdoiseAccent.label: StringResource
    get() =
        when (this) {
            ArdoiseAccent.Mint -> Res.string.accent_mint
            ArdoiseAccent.Ocean -> Res.string.accent_ocean
            ArdoiseAccent.Lavender -> Res.string.accent_lavender
            ArdoiseAccent.Coral -> Res.string.accent_coral
            ArdoiseAccent.Amber -> Res.string.accent_amber
        }

/**
 * The choice of the accent (AccentPicker, `ArdoiseChoices.kt` of Commons): the presets of the
 * design (the PC has no accent of the wallpaper). Each swatch (accent-swatch, touch-min) shows the
 * color it gives in the current theme; the selection is a ring in ink and a check in on-accent.
 */
@Composable
fun ArdoiseAccentPicker(
    selected: ArdoiseAccent,
    onSelect: (ArdoiseAccent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ArdoiseTheme.colors
    Row(
        modifier =
            modifier.fillMaxWidth().selectableGroup().padding(vertical = ArdoiseDimens.space3),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        ArdoiseAccent.entries.forEach { accent ->
            val roles = accent.roles(colors.isDark, colors.isHighContrast)
            val isSelected = accent == selected
            val source = remember { MutableInteractionSource() }
            Column(
                modifier =
                    Modifier.widthIn(min = ArdoiseDimens.touchMin)
                        .ardoiseFocusRing(colors, CircleShape)
                        .selectable(
                            selected = isSelected,
                            interactionSource = source,
                            // The state layer is drawn on the round swatch below, not on the whole
                            // column (as Commons)
                            indication = null,
                            role = Role.RadioButton,
                            onClick = { onSelect(accent) },
                        )
                        .testTag(ACCENT_SWATCH_TAG + accent.name),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space1),
            ) {
                Box(
                    modifier =
                        Modifier.size(ArdoiseDimens.touchMin)
                            .clip(CircleShape)
                            .indication(source, LocalIndication.current)
                            .then(
                                if (isSelected) {
                                    Modifier.border(
                                        ArdoiseDimens.controlBorder,
                                        colors.ink,
                                        CircleShape,
                                    )
                                } else Modifier
                            ),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier =
                            Modifier.size(ArdoiseDimens.accentSwatch - ArdoiseDimens.space1)
                                .clip(CircleShape)
                                .background(roles.accent),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isSelected) {
                            Icon(
                                ArdoiseIcons.Check,
                                contentDescription = null,
                                tint = roles.onAccent,
                                modifier = Modifier.size(ArdoiseDimens.iconSmall),
                            )
                        }
                    }
                }
                Text(
                    text = stringResource(accent.label),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.inkSecondary,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
