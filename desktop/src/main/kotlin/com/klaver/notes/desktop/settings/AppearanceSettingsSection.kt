package com.klaver.notes.desktop.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.klaver.notes.desktop.ardoise.ArdoiseAccentPicker
import com.klaver.notes.desktop.ardoise.ArdoiseDialog
import com.klaver.notes.desktop.ardoise.ArdoiseDimens
import com.klaver.notes.desktop.ardoise.ArdoiseIcons
import com.klaver.notes.desktop.ardoise.ArdoiseListDivider
import com.klaver.notes.desktop.ardoise.ArdoiseListGroup
import com.klaver.notes.desktop.ardoise.ArdoiseListRow
import com.klaver.notes.desktop.ardoise.ArdoiseRadioRow
import com.klaver.notes.desktop.ardoise.ArdoiseRowTrailing
import com.klaver.notes.desktop.ardoise.ArdoiseSegmentedControl
import com.klaver.notes.desktop.ardoise.ArdoiseThemeMode
import com.klaver.notes.desktop.ardoise.ArdoiseValueRow
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.accent_color
import com.klaver.notes.desktop.resources.appearance
import com.klaver.notes.desktop.resources.color_customization
import com.klaver.notes.desktop.resources.desktop_language_session
import com.klaver.notes.desktop.resources.language
import com.klaver.notes.desktop.resources.theme_mode
import com.klaver.notes.desktop.resources.theme_mode_auto
import com.klaver.notes.desktop.resources.theme_mode_dark
import com.klaver.notes.desktop.resources.theme_mode_light
import java.text.Collator
import org.jetbrains.compose.resources.stringResource

/** Tags for the tests. */
const val APPEARANCE_ROW_TAG = "settings-appearance"
const val LANGUAGE_ROW_TAG = "settings-language"
const val LANGUAGE_OPTION_TAG = "settings-language-"
const val THEME_MODE_TAG = "settings-theme-mode"

/**
 * "Look & feel" (Android: the row "Appearance", which opens the screen of Commons with the theme
 * and the accent), and the language of the app, proper to the PC.
 */
object AppearanceSettingsSection : SettingsSection {
    const val APPEARANCE_PAGE = "appearance"

    override val slot = SettingsSlot.APPEARANCE

    @Composable
    override fun Content(context: SettingsContext) {
        var languageDialog by remember { mutableStateOf(false) }
        val language by context.settings.flow(AppSettings.Language).collectAsState("")
        ArdoiseListGroup(header = stringResource(Res.string.color_customization)) {
            ArdoiseListRow(
                title = stringResource(Res.string.appearance),
                leadingIcon = ArdoiseIcons.Palette,
                trailing = ArdoiseRowTrailing.Chevron,
                onClick = { context.openPage(APPEARANCE_PAGE) },
                modifier = Modifier.testTag(APPEARANCE_ROW_TAG),
            )
            ArdoiseListDivider(hasLeadingIcon = true)
            ArdoiseValueRow(
                title = stringResource(Res.string.language),
                value = languageName(language),
                leadingIcon = ArdoiseIcons.Translate,
                onClick = { languageDialog = true },
                modifier = Modifier.testTag(LANGUAGE_ROW_TAG),
            )
        }
        if (languageDialog) {
            LanguageDialog(
                selected = language,
                onSelect = { tag ->
                    languageDialog = false
                    context.settings.set(AppSettings.Language, tag)
                },
                onDismiss = { languageDialog = false },
            )
        }
    }

    override val pages: Map<String, SettingsPage> = mapOf(APPEARANCE_PAGE to AppearancePage)
}

/** The language [tag] as the list shows it; empty: the one of the session. */
@Composable
private fun languageName(tag: String): String =
    if (tag.isEmpty() || tag !in AppLanguage.tags)
        stringResource(Res.string.desktop_language_session)
    else AppLanguage.displayName(tag)

@Composable
private fun LanguageDialog(selected: String, onSelect: (String) -> Unit, onDismiss: () -> Unit) {
    ArdoiseDialog(title = stringResource(Res.string.language), onDismissRequest = onDismiss) {
        Column(
            modifier =
                Modifier.heightIn(max = LANGUAGE_LIST_MAX_HEIGHT)
                    .verticalScroll(rememberScrollState())
                    .selectableGroup()
        ) {
            val collator = remember { Collator.getInstance() }
            val names = remember { AppLanguage.tags.associateWith(AppLanguage::displayName) }
            (listOf("") + AppLanguage.tags.sortedWith(compareBy(collator) { names.getValue(it) }))
                .forEach { tag ->
                    ArdoiseRadioRow(
                        text = languageName(tag),
                        selected =
                            tag == selected || tag.isEmpty() && selected !in AppLanguage.tags,
                        onClick = { onSelect(tag) },
                        modifier = Modifier.testTag(LANGUAGE_OPTION_TAG + tag),
                    )
                }
        }
    }
}

private val LANGUAGE_LIST_MAX_HEIGHT = 420.dp

/** The screen "Appearance" (Commons `AppearanceActivity`): the theme, then the accent. */
private object AppearancePage : SettingsPage {
    @Composable override fun title() = stringResource(Res.string.appearance)

    @Composable
    override fun Content(context: SettingsContext) {
        val settings = context.settings
        val theme by
            settings.flow(AppSettings.ThemeMode).collectAsState(settings[AppSettings.ThemeMode])
        val accent by settings.flow(AppSettings.Accent).collectAsState(settings[AppSettings.Accent])
        val themeLabel = stringResource(Res.string.theme_mode)
        ArdoiseListGroup(header = themeLabel) {
            ArdoiseSegmentedControl(
                options =
                    listOf(
                        stringResource(Res.string.theme_mode_auto),
                        stringResource(Res.string.theme_mode_dark),
                        stringResource(Res.string.theme_mode_light),
                    ),
                selectedIndex = THEME_MODES.indexOf(theme).coerceAtLeast(0),
                onSelect = { settings.set(AppSettings.ThemeMode, THEME_MODES[it]) },
                label = themeLabel,
                modifier = Modifier.padding(ArdoiseDimens.space3).testTag(THEME_MODE_TAG),
            )
        }
        ArdoiseListGroup(header = stringResource(Res.string.accent_color)) {
            ArdoiseAccentPicker(
                selected = accent,
                onSelect = { settings.set(AppSettings.Accent, it) },
            )
        }
    }
}

/** The order of Commons: automatic, dark, light. */
private val THEME_MODES =
    listOf(ArdoiseThemeMode.System, ArdoiseThemeMode.Dark, ArdoiseThemeMode.Light)
