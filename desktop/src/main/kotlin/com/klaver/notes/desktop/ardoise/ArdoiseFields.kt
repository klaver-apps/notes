package com.klaver.notes.desktop.ardoise

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.clear_search
import com.klaver.notes.desktop.resources.field_optional
import com.klaver.notes.desktop.resources.hide_password
import com.klaver.notes.desktop.resources.show_password
import org.jetbrains.compose.resources.stringResource

/**
 * Champ de saisie (TextField) : libellé fixe au-dessus (subtext ink-secondary, jamais flottant),
 * boîte control-lg sur `surface`, bord line-strong puis accent au focus, radius-md. [error]
 * s'affiche sous le champ avec l'icône `error` ; sinon [helper]. [password] ajoute le bouton
 * afficher / masquer.
 */
@Composable
fun ArdoiseTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    fieldModifier: Modifier = Modifier,
    placeholder: String? = null,
    helper: String? = null,
    error: String? = null,
    optional: Boolean = false,
    password: Boolean = false,
    singleLine: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Done,
    onImeAction: (() -> Unit)? = null,
) {
    val colors = ArdoiseTheme.colors
    val styles = ArdoiseTheme.textStyles
    var visible by rememberSaveable { mutableStateOf(false) }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space1),
    ) {
        Text(
            text = if (optional) stringResource(Res.string.field_optional, label) else label,
            style = styles.subtext,
            color = colors.inkSecondary,
        )
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier =
                fieldModifier
                    .fillMaxWidth()
                    .heightIn(
                        min =
                            if (singleLine) ArdoiseDimens.controlLg
                            else ArdoiseDimens.textFieldMultilineMinHeight
                    ),
            textStyle = styles.body,
            placeholder =
                placeholder?.let {
                    { Text(text = it, color = colors.placeholder, style = styles.body) }
                },
            isError = error != null,
            singleLine = singleLine,
            shape = ArdoiseShapes.medium,
            visualTransformation =
                if (password && !visible) PasswordVisualTransformation()
                else VisualTransformation.None,
            keyboardOptions =
                KeyboardOptions(
                    keyboardType = if (password) KeyboardType.Password else keyboardType,
                    imeAction = imeAction,
                ),
            keyboardActions = KeyboardActions(onAny = { onImeAction?.invoke() }),
            trailingIcon =
                if (password) {
                    {
                        ArdoiseIconButton(
                            icon =
                                if (visible) ArdoiseIcons.VisibilityOff
                                else ArdoiseIcons.Visibility,
                            label =
                                stringResource(
                                    if (visible) Res.string.hide_password
                                    else Res.string.show_password
                                ),
                            onClick = { visible = !visible },
                            tint = colors.inkSecondary,
                        )
                    }
                } else null,
            colors =
                OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = colors.surface,
                    unfocusedContainerColor = colors.surface,
                    errorContainerColor = colors.surface,
                    focusedBorderColor = colors.accent,
                    unfocusedBorderColor = colors.lineStrong,
                    errorBorderColor = colors.danger,
                    focusedTextColor = colors.ink,
                    unfocusedTextColor = colors.ink,
                    cursorColor = colors.accent,
                ),
        )
        val hint = error ?: helper
        if (hint != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space1),
            ) {
                if (error != null) {
                    Icon(
                        ArdoiseIcons.Error,
                        contentDescription = null,
                        tint = colors.danger,
                        modifier = Modifier.size(ArdoiseDimens.iconSmall),
                    )
                }
                Text(
                    text = hint,
                    style = styles.subtext,
                    color = if (error != null) colors.danger else colors.inkSecondary,
                )
            }
        }
    }
}

/**
 * Champ de recherche (SearchField) en pilule sur surface-high : loupe icon-small à gauche, bouton
 * pour effacer dès qu'il y a du texte. [placeholder] nomme le périmètre (« Rechercher dans les
 * notes »).
 */
@Composable
fun ArdoiseSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector = ArdoiseIcons.Search,
    onSearch: (() -> Unit)? = null,
) {
    val colors = ArdoiseTheme.colors
    val styles = ArdoiseTheme.textStyles
    TextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier.fillMaxWidth().heightIn(min = ArdoiseDimens.touchMin),
        textStyle = styles.body,
        placeholder = { Text(text = placeholder, color = colors.placeholder, style = styles.body) },
        leadingIcon = {
            Icon(
                leadingIcon,
                contentDescription = null,
                tint = colors.inkSecondary,
                modifier = Modifier.size(ArdoiseDimens.iconSmall),
            )
        },
        trailingIcon =
            if (query.isNotEmpty()) {
                {
                    ArdoiseIconButton(
                        icon = ArdoiseIcons.Cancel,
                        label = stringResource(Res.string.clear_search),
                        onClick = { onQueryChange("") },
                        tint = colors.inkSecondary,
                    )
                }
            } else null,
        singleLine = true,
        shape = ArdoisePillShape,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch?.invoke() }),
        colors =
            TextFieldDefaults.colors(
                focusedContainerColor = colors.surfaceHigh,
                unfocusedContainerColor = colors.surfaceHigh,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                focusedTextColor = colors.ink,
                unfocusedTextColor = colors.ink,
                cursorColor = colors.accent,
            ),
    )
}
