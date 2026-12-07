package com.klaver.notes.desktop.ardoise

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.cancel
import com.klaver.notes.desktop.resources.close
import com.klaver.notes.desktop.resources.status_error
import com.klaver.notes.desktop.resources.status_info
import com.klaver.notes.desktop.resources.status_success
import com.klaver.notes.desktop.resources.status_warning
import com.klaver.notes.desktop.resources.undo
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** Durée minimale d'un snackbar avec action (comme le Compose de Commons). */
const val SNACKBAR_WITH_ACTION_MILLIS = 10_000L

/** Durée d'un snackbar sans action. */
const val SNACKBAR_WITHOUT_ACTION_MILLIS = 4_000L

/** Hôte de snackbar Ardoise (Snackbar) : à placer au-dessus de la barre d'outils et du FAB. */
@Composable
fun ArdoiseSnackbarHost(state: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(hostState = state, modifier = modifier) { data -> ArdoiseSnackbar(data) }
}

/** Un snackbar d'un [SnackbarHostState]. */
@Composable
fun ArdoiseSnackbar(data: SnackbarData) {
    ArdoiseSnackbar(
        message = data.visuals.message,
        actionLabel = data.visuals.actionLabel,
        onAction = data::performAction,
        onDismiss = if (data.visuals.withDismissAction) data::dismiss else null,
    )
}

/**
 * Snackbar (Snackbar) : inverse-surface, radius-md, message en subtext inverse-ink, action en
 * inverse-accent, bouton fermer si [onDismiss], marges space-4.
 */
@Composable
fun ArdoiseSnackbar(
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
    onDismiss: (() -> Unit)? = null,
) {
    val colors = ArdoiseTheme.colors
    Snackbar(
        modifier = modifier.padding(ArdoiseDimens.space4).ardoiseSurfaceEdge(ArdoiseShapes.medium),
        action =
            actionLabel?.let { label ->
                {
                    TextButton(onClick = onAction) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.inverseAccent,
                        )
                    }
                }
            },
        dismissAction =
            onDismiss?.let { dismiss ->
                {
                    ArdoiseIconButton(
                        ArdoiseIcons.Close,
                        stringResource(Res.string.close),
                        dismiss,
                        tint = colors.inverseInk,
                    )
                }
            },
        shape = ArdoiseShapes.medium,
        containerColor = colors.inverseSurface,
        contentColor = colors.inverseInk,
        actionContentColor = colors.inverseAccent,
        dismissActionContentColor = colors.inverseInk,
    ) {
        Text(text = message, style = MaterialTheme.typography.bodyMedium)
    }
}

/**
 * Affiche « [message] · Annuler » après une action réversible (« Courses » supprimée), au moins
 * [SNACKBAR_WITH_ACTION_MILLIS]. [onUndo] est appelé si la personne choisit « Annuler ».
 */
suspend fun SnackbarHostState.showUndoSnackbar(
    message: String,
    onUndo: () -> Unit,
    timeoutMillis: Long = SNACKBAR_WITH_ACTION_MILLIS,
) {
    val result =
        withTimeoutOrNull(timeoutMillis) {
            showSnackbar(
                message = message,
                actionLabel = getString(Res.string.undo),
                withDismissAction = true,
                duration = SnackbarDuration.Indefinite,
            )
        }
    if (result == null) currentSnackbarData?.dismiss()
    else if (result == SnackbarResult.ActionPerformed) onUndo()
}

/** Affiche un message bref sans action ([SNACKBAR_WITHOUT_ACTION_MILLIS]). */
suspend fun SnackbarHostState.showMessageSnackbar(message: String) {
    withTimeoutOrNull(SNACKBAR_WITHOUT_ACTION_MILLIS) {
        showSnackbar(message = message, duration = SnackbarDuration.Indefinite)
    }
    currentSnackbarData?.dismiss()
}

/**
 * Dialogue de confirmation (Dialog), seulement pour l'irréversible : [title] est la question,
 * [message] la conséquence, [confirmLabel] le verbe (jamais « OK »). [destructive] : confirmation
 * en danger, le clic sur le voile ne ferme pas ; Échap annule toujours.
 */
@Composable
fun ArdoiseConfirmationDialog(
    title: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    message: String? = null,
    destructive: Boolean = false,
    icon: ImageVector? = null,
    cancelLabel: String = stringResource(Res.string.cancel),
) {
    Dialog(
        onDismissRequest = onCancel,
        properties =
            DialogProperties(
                dismissOnClickOutside = !destructive,
                scrimColor = ArdoiseTheme.colors.scrim,
            ),
    ) {
        ArdoiseDialogContent(
            title,
            confirmLabel,
            onConfirm,
            onCancel,
            message,
            destructive,
            icon,
            cancelLabel,
        )
    }
}

/** Le contenu d'un dialogue de confirmation, sans fenêtre (galerie, tests). */
@Composable
fun ArdoiseDialogContent(
    title: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    message: String? = null,
    destructive: Boolean = false,
    icon: ImageVector? = null,
    cancelLabel: String = stringResource(Res.string.cancel),
    modifier: Modifier = Modifier,
) {
    val colors = ArdoiseTheme.colors
    DialogSurface(title, modifier) {
        Column(modifier = Modifier.padding(ArdoiseDimens.space6)) {
            if (icon != null) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = if (destructive) colors.danger else colors.inkSecondary,
                    modifier =
                        Modifier.align(Alignment.CenterHorizontally)
                            .padding(bottom = ArdoiseDimens.space4),
                )
            }
            Text(
                text = title,
                style = ArdoiseTheme.textStyles.title,
                modifier =
                    Modifier.align(
                        if (icon != null) Alignment.CenterHorizontally else Alignment.Start
                    ),
                textAlign = if (icon != null) TextAlign.Center else TextAlign.Start,
            )
            if (message != null) {
                Text(
                    text = message,
                    style = ArdoiseTheme.textStyles.body,
                    color = colors.inkSecondary,
                    modifier =
                        Modifier.padding(top = ArdoiseDimens.space4)
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = ArdoiseDimens.space6),
                horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2, Alignment.End),
            ) {
                ArdoiseButton(
                    text = cancelLabel,
                    onClick = onCancel,
                    variant = ArdoiseButtonVariant.Plain,
                )
                ArdoiseButton(
                    text = confirmLabel,
                    onClick = onConfirm,
                    variant =
                        if (destructive) ArdoiseButtonVariant.DangerPlain
                        else ArdoiseButtonVariant.Plain,
                )
            }
        }
    }
}

/** Le cadre d'un dialogue : surface-raised, radius-xl, ombre shadow-float. */
@Composable
private fun DialogSurface(title: String, modifier: Modifier, content: @Composable () -> Unit) {
    val colors = ArdoiseTheme.colors
    Surface(
        modifier =
            modifier
                .widthIn(min = DIALOG_MIN_WIDTH, max = DIALOG_MAX_WIDTH)
                .ardoiseSurfaceEdge(ArdoiseShapes.extraLarge)
                .semantics { paneTitle = title },
        shape = ArdoiseShapes.extraLarge,
        color = colors.surfaceRaised,
        contentColor = colors.ink,
        shadowElevation = ArdoiseTheme.floatElevation,
        content = content,
    )
}

/**
 * Dialogue au contenu libre (un champ à remplir, des choix), dans le cadre du dialogue de
 * confirmation : titre, [content], puis « Annuler » et [confirmLabel] (absent : seulement
 * [dismissLabel], pour un dialogue dont les choix s'appliquent aussitôt), et [neutralLabel] à part
 * au début (« Effacer » d'un lien), avec [neutralIcon]. [confirmFilled] : [confirmLabel] en bouton
 * plein, les autres boutons alors écrits en encre, tous petits (`.ddlg .dact .dbtn.s` d'« Exporter
 * en PDF », P5 B de la maquette des documents). Échap et le voile ferment.
 */
@Composable
fun ArdoiseDialog(
    title: String,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    confirmLabel: String? = null,
    onConfirm: () -> Unit = {},
    confirmEnabled: Boolean = true,
    dismissLabel: String = stringResource(Res.string.cancel),
    neutralLabel: String? = null,
    onNeutral: () -> Unit = {},
    neutralIcon: ImageVector? = null,
    confirmFilled: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(scrimColor = ArdoiseTheme.colors.scrim),
    ) {
        DialogSurface(title, modifier) {
            Column(modifier = Modifier.padding(ArdoiseDimens.space6)) {
                Text(text = title, style = ArdoiseTheme.textStyles.title)
                Column(
                    modifier =
                        Modifier.padding(top = ArdoiseDimens.space4).weight(1f, fill = false),
                    content = content,
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = ArdoiseDimens.space6),
                    horizontalArrangement =
                        Arrangement.spacedBy(ArdoiseDimens.space2, Alignment.End),
                ) {
                    val size =
                        if (confirmFilled) ArdoiseButtonSize.Small else ArdoiseButtonSize.Medium
                    if (neutralLabel != null) {
                        // À part, au début, comme le bouton neutre d'un dialogue d'Android
                        TextButtons(ink = confirmFilled) {
                            ArdoiseButton(
                                text = neutralLabel,
                                onClick = onNeutral,
                                variant = ArdoiseButtonVariant.Plain,
                                size = size,
                                icon = neutralIcon,
                            )
                        }
                        Spacer(Modifier.weight(1f))
                    }
                    TextButtons(ink = confirmFilled) {
                        ArdoiseButton(
                            text = dismissLabel,
                            onClick = onDismissRequest,
                            variant = ArdoiseButtonVariant.Plain,
                            size = size,
                        )
                    }
                    if (confirmLabel != null) {
                        ArdoiseButton(
                            text = confirmLabel,
                            onClick = onConfirm,
                            variant =
                                if (confirmFilled) ArdoiseButtonVariant.Filled
                                else ArdoiseButtonVariant.Plain,
                            size = size,
                            enabled = confirmEnabled,
                        )
                    }
                }
            }
        }
    }
}

/** Les boutons texte d'un dialogue, en encre à côté d'un bouton plein ([ink]). */
@Composable
private fun TextButtons(ink: Boolean, content: @Composable () -> Unit) {
    if (ink) ArdoiseInkButtons(content) else content()
}

/** Largeurs d'un dialogue de Material 3 (AlertDialog), qu'Ardoise ne redéfinit pas. */
private val DIALOG_MIN_WIDTH = 280.dp
private val DIALOG_MAX_WIDTH = 560.dp

/**
 * Écran ou zone vide (EmptyState) : icône icon-empty en ink-secondary, phrase en headline,
 * explication en subtext, puis un bouton tonal pour la première action.
 */
@Composable
fun ArdoiseEmptyState(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val colors = ArdoiseTheme.colors
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = ArdoiseDimens.space4, vertical = ArdoiseDimens.space8),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space3),
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = colors.inkSecondary,
            modifier = Modifier.size(ArdoiseDimens.iconEmpty),
        )
        Text(
            text = title,
            style = ArdoiseTheme.textStyles.headline,
            color = colors.ink,
            textAlign = TextAlign.Center,
        )
        if (description != null) {
            Text(
                text = description,
                style = ArdoiseTheme.textStyles.subtext,
                color = colors.inkSecondary,
                textAlign = TextAlign.Center,
            )
        }
        if (actionLabel != null && onAction != null) {
            ArdoiseButton(
                text = actionLabel,
                onClick = onAction,
                variant = ArdoiseButtonVariant.Tonal,
            )
        }
    }
}

/** Ton d'un bandeau : toujours une icône, jamais la couleur seule (comme Commons). */
enum class ArdoiseBannerTone {
    Info,
    Warning,
    Danger,
    Success,
}

/**
 * Bandeau (Banner) : un message dans le contenu, qui dure tant que la situation dure. Radius-md,
 * fond tonal selon le ton, une seule action utile. Le `ArdoiseBanner` de Commons, avec les jetons
 * du PC.
 */
@Composable
fun ArdoiseBanner(
    message: String,
    tone: ArdoiseBannerTone,
    modifier: Modifier = Modifier,
    title: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val colors = ArdoiseTheme.colors
    val styles = ArdoiseTheme.textStyles
    val (container, content) =
        when (tone) {
            ArdoiseBannerTone.Info -> colors.surfaceHigh to colors.ink
            ArdoiseBannerTone.Warning -> colors.warningSoft to colors.onWarningSoft
            ArdoiseBannerTone.Danger -> colors.dangerSoft to colors.onDangerSoft
            ArdoiseBannerTone.Success -> colors.surfaceHigh to colors.ink
        }
    val (icon, label) =
        when (tone) {
            ArdoiseBannerTone.Info -> ArdoiseIcons.Info to Res.string.status_info
            ArdoiseBannerTone.Warning -> ArdoiseIcons.Warning to Res.string.status_warning
            ArdoiseBannerTone.Danger -> ArdoiseIcons.Error to Res.string.status_error
            ArdoiseBannerTone.Success -> ArdoiseIcons.CheckCircle to Res.string.status_success
        }
    val iconTint = if (tone == ArdoiseBannerTone.Success) colors.success else content
    Surface(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = ArdoiseDimens.space4)
                .ardoiseSurfaceEdge(ArdoiseShapes.medium)
                .semantics { liveRegion = LiveRegionMode.Polite },
        shape = ArdoiseShapes.medium,
        color = container,
        contentColor = content,
    ) {
        Row(
            modifier = Modifier.padding(ArdoiseDimens.space4),
            horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space3),
        ) {
            Icon(icon, contentDescription = stringResource(label), tint = iconTint)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space1),
            ) {
                if (title != null) Text(text = title, style = styles.bodyEmphasis)
                Text(text = message, style = styles.subtext)
                if (actionLabel != null && onAction != null) {
                    TextButton(onClick = onAction) {
                        Text(text = actionLabel, style = styles.label, color = colors.accent)
                    }
                }
            }
        }
    }
}

/**
 * Indicateur de progression (ProgressIndicator) : circulaire (icon) ou linéaire, déterminé si
 * [progress] est fourni. [label] dit ce qui charge. Le linéaire est l'accent posé sur sa piste,
 * comme `.ar-progress-linear` d'Ardoise : sans l'écart ni le point d'arrêt de Material 3 (comme
 * Commons).
 */
@Composable
fun ArdoiseProgressIndicator(
    label: String,
    modifier: Modifier = Modifier,
    linear: Boolean = false,
    progress: (() -> Float)? = null,
) {
    val colors = ArdoiseTheme.colors
    val semanticsModifier = modifier.semantics { contentDescription = label }
    when {
        linear && progress != null ->
            LinearProgressIndicator(
                progress = progress,
                modifier =
                    semanticsModifier.fillMaxWidth().height(ArdoiseProgressDefaults.linearHeight),
                color = colors.accent,
                trackColor = colors.surfaceHigh,
                gapSize = 0.dp,
                drawStopIndicator = {},
            )
        linear ->
            LinearProgressIndicator(
                modifier =
                    semanticsModifier.fillMaxWidth().height(ArdoiseProgressDefaults.linearHeight),
                color = colors.accent,
                trackColor = colors.surfaceHigh,
                gapSize = 0.dp,
            )
        progress != null ->
            CircularProgressIndicator(
                progress = progress,
                modifier = semanticsModifier.size(ArdoiseDimens.icon),
                color = colors.accent,
                trackColor = colors.surfaceHigh,
                strokeWidth = ArdoiseProgressDefaults.stroke,
            )
        else ->
            CircularProgressIndicator(
                modifier = semanticsModifier.size(ArdoiseDimens.icon),
                color = colors.accent,
                strokeWidth = ArdoiseProgressDefaults.stroke,
            )
    }
}
