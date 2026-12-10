package com.klaver.notes.presentation.activity.main.fragment.settings

import android.content.Context
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.klaver.commons.compose.components.ardoise.ArdoiseButton
import com.klaver.commons.compose.components.ardoise.ArdoiseButtonVariant
import com.klaver.commons.compose.components.ardoise.ArdoiseDropdownMenu
import com.klaver.commons.compose.components.ardoise.ArdoiseListDivider
import com.klaver.commons.compose.components.ardoise.ArdoiseListGroup
import com.klaver.commons.compose.components.ardoise.ArdoiseListRow
import com.klaver.commons.compose.components.ardoise.ArdoiseMenuItem
import com.klaver.commons.compose.components.ardoise.ArdoiseProgressIndicator
import com.klaver.commons.compose.components.ardoise.ArdoiseRowTrailing
import com.klaver.commons.compose.components.ardoise.ArdoiseSnackbarHost
import com.klaver.commons.compose.theme.ardoise.ArdoiseTheme
import com.klaver.notes.R
import com.klaver.notes.data.document.ocr.OcrDownloadFailure
import com.klaver.notes.data.document.ocr.OcrLanguage
import com.klaver.notes.data.document.ocr.OcrLanguageCatalog
import com.klaver.notes.data.document.ocr.OcrLanguages
import com.klaver.notes.presentation.viewmodel.main.fragment.OcrDownload
import com.klaver.notes.presentation.viewmodel.main.fragment.OcrLanguagesState
import java.text.Collator
import java.util.Locale

/** The name of the language [code] as a title, in [locale]: "Allemand", "German". */
fun ocrLanguageName(code: String, locale: Locale): String =
    OcrLanguage.displayName(code, locale).replaceFirstChar { it.titlecase(locale) }

/**
 * The languages [codes] in one line, for the row of the settings: "Français, anglais, allemand"
 * (the embedded ones first, then by name; the first name only as a title).
 */
fun ocrLanguagesSummary(codes: Collection<String>, locale: Locale): String {
    val collator = Collator.getInstance(locale)
    val embedded = OcrLanguages.EMBEDDED.filter { it in codes }
    val others =
        (codes - OcrLanguages.EMBEDDED.toSet()).sortedWith { a, b ->
            collator.compare(OcrLanguage.displayName(a, locale), OcrLanguage.displayName(b, locale))
        }
    return (embedded + others)
        .joinToString(", ") { OcrLanguage.displayName(it, locale) }
        .replaceFirstChar { it.titlecase(locale) }
}

/**
 * The screen "Recognition languages" (sous-étape 16 of `archive/document-scanning`, design M7 A,
 * M11): a short description, then three groups. "In the app": French and English, included, never
 * deleted; "Downloaded": each with its size and a menu ⋮ to delete it; "To download": each with its
 * size and a button to download it, a bar and "Cancel" while it comes, the failure and "Try again"
 * on its row when it failed (and a message at the bottom, [snackbar]). Every language here is read.
 *
 * Composed under the top bar of the main screen (its title, its back arrow).
 */
@Composable
fun OcrLanguagesScreen(
    state: OcrLanguagesState,
    snackbar: SnackbarHostState,
    onDownload: (String) -> Unit,
    onCancel: (String) -> Unit,
    onDelete: (String) -> Unit,
) {
    val colors = ArdoiseTheme.colors
    val spacing = ArdoiseTheme.spacing
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val (embedded, downloaded, available) =
        remember(state.downloaded, locale) {
            val collator = Collator.getInstance(locale)
            fun List<String>.byName() = sortedWith { a, b ->
                collator.compare(
                    OcrLanguage.displayName(a, locale),
                    OcrLanguage.displayName(b, locale),
                )
            }
            Triple(
                // As the design: French, then English
                OcrLanguages.EMBEDDED,
                state.downloaded.toList().byName(),
                OcrLanguageCatalog.DOWNLOADABLE.map { it.code }
                    .filterNot { it in state.downloaded }
                    .byName(),
            )
        }
    Box(Modifier.fillMaxSize().background(colors.bg)) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = spacing.s4)) {
            item(key = "intro") {
                Text(
                    stringResource(R.string.ocr_languages_intro),
                    style = ArdoiseTheme.textStyles.subtext,
                    color = colors.inkSecondary,
                    modifier =
                        Modifier.padding(horizontal = spacing.screen)
                            .padding(top = spacing.s2, bottom = spacing.s4),
                )
            }
            item(key = "embedded") {
                ArdoiseListGroup(header = stringResource(R.string.ocr_languages_in_app)) {
                    embedded.forEachIndexed { index, code ->
                        if (index > 0) ArdoiseListDivider(hasLeadingIcon = true)
                        ArdoiseListRow(
                            title = ocrLanguageName(code, locale),
                            subtitle = stringResource(R.string.ocr_language_included),
                            leadingIcon = painterResource(R.drawable.translate),
                            trailing =
                                ArdoiseRowTrailing.Content {
                                    Icon(
                                        painterResource(R.drawable.checked_circle),
                                        contentDescription = null,
                                        // Grey as the design (M7 A), never of the accent (A20)
                                        tint = colors.inkSecondary,
                                    )
                                },
                        )
                    }
                }
            }
            if (state.loaded && downloaded.isNotEmpty()) {
                item(key = "downloaded") {
                    ArdoiseListGroup(header = stringResource(R.string.ocr_languages_downloaded)) {
                        downloaded.forEachIndexed { index, code ->
                            if (index > 0) ArdoiseListDivider(hasLeadingIcon = true)
                            DownloadedRow(code, locale, onDelete)
                        }
                    }
                }
            }
            if (state.loaded && available.isNotEmpty()) {
                item(key = "available") {
                    ArdoiseListGroup(header = stringResource(R.string.ocr_languages_to_download)) {
                        available.forEachIndexed { index, code ->
                            if (index > 0) ArdoiseListDivider(hasLeadingIcon = true)
                            AvailableRow(
                                code,
                                locale,
                                state.downloads[code],
                                onDownload,
                                onCancel,
                            )
                        }
                    }
                }
            }
        }
        ArdoiseSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).fillMaxWidth())
    }
}

@Composable
private fun DownloadedRow(code: String, locale: Locale, onDelete: (String) -> Unit) {
    val context = LocalContext.current
    val name = ocrLanguageName(code, locale)
    var menu by rememberSaveable(code) { mutableStateOf(false) }
    ArdoiseListRow(
        title = name,
        subtitle = OcrLanguageCatalog.of(code)?.let { context.languageSize(it.bytes) },
        leadingIcon = painterResource(R.drawable.translate),
        trailing =
            ArdoiseRowTrailing.Content {
                Box {
                    IconButton(onClick = { menu = true }) {
                        Icon(
                            painterResource(R.drawable.more_vert),
                            contentDescription =
                                stringResource(R.string.ocr_language_options, name),
                            tint = ArdoiseTheme.colors.inkSecondary,
                        )
                    }
                    ArdoiseDropdownMenu(
                        expanded = menu,
                        onDismissRequest = { menu = false },
                        groups =
                            listOf(
                                listOf(
                                    ArdoiseMenuItem(
                                        label = stringResource(com.klaver.commons.R.string.delete),
                                        onClick = { onDelete(code) },
                                        icon = painterResource(R.drawable.delete),
                                        destructive = true,
                                    )
                                )
                            ),
                    )
                }
            },
    )
}

@Composable
private fun AvailableRow(
    code: String,
    locale: Locale,
    download: OcrDownload?,
    onDownload: (String) -> Unit,
    onCancel: (String) -> Unit,
) {
    val context = LocalContext.current
    val name = ocrLanguageName(code, locale)
    val language = OcrLanguageCatalog.of(code) ?: return
    when (download) {
        is OcrDownload.Running ->
            ArdoiseListRow(
                title = name,
                subtitle =
                    stringResource(
                        R.string.ocr_language_progress,
                        context.languageSize(download.received),
                        context.languageSize(download.total),
                    ),
                leadingIcon = painterResource(R.drawable.translate),
                below = {
                    ArdoiseProgressIndicator(
                        label = stringResource(R.string.ocr_language_downloading, name),
                        linear = true,
                        progress = {
                            if (download.total <= 0) 0f
                            else (download.received.toFloat() / download.total).coerceIn(0f, 1f)
                        },
                        modifier = Modifier.padding(top = ArdoiseTheme.spacing.s2),
                    )
                },
                trailing =
                    ArdoiseRowTrailing.Content {
                        IconButton(onClick = { onCancel(code) }) {
                            Icon(
                                painterResource(R.drawable.close),
                                contentDescription =
                                    stringResource(R.string.ocr_language_cancel, name),
                                tint = ArdoiseTheme.colors.inkSecondary,
                            )
                        }
                    },
            )
        is OcrDownload.Failed ->
            ArdoiseListRow(
                title = name,
                subtitle = stringResource(download.failure.messageResId),
                leadingIcon = painterResource(R.drawable.error),
                error = true,
                trailing =
                    ArdoiseRowTrailing.Content {
                        ArdoiseButton(
                            text = stringResource(R.string.retry),
                            onClick = { onDownload(code) },
                            variant = ArdoiseButtonVariant.Secondary,
                        )
                    },
            )
        null ->
            ArdoiseListRow(
                title = name,
                subtitle = context.languageSize(language.bytes),
                leadingIcon = painterResource(R.drawable.translate),
                trailing =
                    ArdoiseRowTrailing.Content {
                        IconButton(onClick = { onDownload(code) }) {
                            Icon(
                                painterResource(R.drawable.download),
                                contentDescription =
                                    stringResource(R.string.ocr_language_download, name),
                                tint = ArdoiseTheme.colors.inkSecondary,
                            )
                        }
                    },
                onClick = { onDownload(code) },
            )
    }
}

/** What a failure says on the row of its language (design M11). */
val OcrDownloadFailure.messageResId: Int
    get() =
        when (this) {
            OcrDownloadFailure.NETWORK -> R.string.ocr_download_failed_network
            OcrDownloadFailure.WRONG_FILE -> R.string.ocr_download_failed_file
            OcrDownloadFailure.STORAGE -> R.string.ocr_download_failed_storage
        }

/** A size as the phone says it: "1.6 MB". */
private fun Context.languageSize(bytes: Long): String = Formatter.formatShortFileSize(this, bytes)
