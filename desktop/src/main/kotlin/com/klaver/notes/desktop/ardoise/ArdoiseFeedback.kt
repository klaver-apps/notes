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

/** Minimum duration of a snackbar with an action (as in Commons' Compose). */
const val SNACKBAR_WITH_ACTION_MILLIS = 10_000L

/** Duration of a snackbar without an action. */
const val SNACKBAR_WITHOUT_ACTION_MILLIS = 4_000L

/** Snackbar host of the design (Snackbar): to be placed above the toolbar and the FAB. */
@Composable
fun ArdoiseSnackbarHost(state: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(hostState = state, modifier = modifier) { data -> ArdoiseSnackbar(data) }
}

/** A snackbar of a [SnackbarHostState]. */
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
 * Snackbar (Snackbar): inverse-surface, radius-md, message in subtext inverse-ink, action in
 * inverse-accent, close button if [onDismiss], space-4 margins.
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
 * Shows "[message] · Undo" after a reversible action ("Courses" deleted), for at least
 * [SNACKBAR_WITH_ACTION_MILLIS]. [onUndo] is called if the person chooses "Undo".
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

/** Shows a short message without an action ([SNACKBAR_WITHOUT_ACTION_MILLIS]). */
suspend fun SnackbarHostState.showMessageSnackbar(message: String) {
    withTimeoutOrNull(SNACKBAR_WITHOUT_ACTION_MILLIS) {
        showSnackbar(message = message, duration = SnackbarDuration.Indefinite)
    }
    currentSnackbarData?.dismiss()
}

/**
 * Confirmation dialog (Dialog), only for what cannot be undone: [title] is the question, [message]
 * the consequence, [confirmLabel] the verb (never "OK"). [destructive]: confirmation in danger
 * colour, a click on the scrim does not close it; Escape always cancels.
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

/** The content of a confirmation dialog, without a window (gallery, tests). */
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

/** The frame of a dialog: surface-raised, radius-xl, shadow-float shadow. */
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
 * Dialog with free content (a field to fill in, choices), in the frame of the confirmation dialog:
 * title, [content], then "Cancel" and [confirmLabel] (absent: only [dismissLabel], for a dialog
 * whose choices apply at once), and [neutralLabel] apart at the start ("Clear" of a link), with
 * [neutralIcon]. [confirmFilled]: [confirmLabel] as a filled button, the other buttons then written
 * in ink, all small (`.ddlg .dact .dbtn.s` of "Export as PDF", P5 B of the documents mockup).
 * Escape and the scrim close it.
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
                        // Apart, at the start, like the neutral button of an Android dialog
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

/** The text buttons of a dialog, in ink next to a filled button ([ink]). */
@Composable
private fun TextButtons(ink: Boolean, content: @Composable () -> Unit) {
    if (ink) ArdoiseInkButtons(content) else content()
}

/** Widths of a Material 3 dialog (AlertDialog), which the design does not redefine. */
private val DIALOG_MIN_WIDTH = 280.dp
private val DIALOG_MAX_WIDTH = 560.dp

/**
 * Empty screen or area (EmptyState): icon-empty icon in ink-secondary, sentence in headline,
 * explanation in subtext, then a tonal button for the first action.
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

/** Tone of a banner: always an icon, never the colour alone (as in Commons). */
enum class ArdoiseBannerTone {
    Info,
    Warning,
    Danger,
    Success,
}

/**
 * Banner (Banner): a message in the content, which lasts as long as the situation lasts. Radius-md,
 * tonal background according to the tone, a single useful action. Commons' `ArdoiseBanner`, with
 * the tokens of the computer.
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
 * Progress indicator (ProgressIndicator): circular (icon) or linear, determinate if [progress] is
 * given. [label] says what is loading. The linear one is the accent laid on its track, like The
 * design's `.ar-progress-linear`: without the gap nor the stop point of Material 3 (as in Commons).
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
