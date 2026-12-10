package com.klaver.notes.desktop.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.klaver.notes.desktop.ardoise.ArdoiseDimens
import com.klaver.notes.desktop.ardoise.ArdoiseIcons
import com.klaver.notes.desktop.ardoise.ArdoiseListDivider
import com.klaver.notes.desktop.ardoise.ArdoiseListGroup
import com.klaver.notes.desktop.ardoise.ArdoiseListRow
import com.klaver.notes.desktop.ardoise.ArdoiseProgressIndicator
import com.klaver.notes.desktop.ardoise.ArdoiseRowTrailing
import com.klaver.notes.desktop.ardoise.ArdoiseTheme
import com.klaver.notes.desktop.editor.LocalLinkOpener
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.app_name
import com.klaver.notes.desktop.resources.credits_and_licenses
import com.klaver.notes.desktop.resources.credits_author
import com.klaver.notes.desktop.resources.credits_components
import com.klaver.notes.desktop.resources.credits_copyright
import com.klaver.notes.desktop.resources.credits_free_software
import com.klaver.notes.desktop.resources.credits_license
import com.klaver.notes.desktop.resources.credits_notice
import com.klaver.notes.desktop.resources.credits_origin
import com.klaver.notes.desktop.resources.credits_read_full_text
import com.klaver.notes.desktop.resources.credits_source_code
import com.klaver.notes.desktop.resources.loading_progress
import com.klaver.notes.desktop.resources.website
import com.klaver.notes.shared.credits.CreditApp
import com.klaver.notes.shared.credits.CreditLicense
import com.klaver.notes.shared.credits.CreditedComponent
import com.klaver.notes.shared.credits.Credits
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/** Tags for the tests. */
const val CREDITS_ROW_TAG = "settings-credits"
const val CREDITS_LICENSE_ROW_TAG = "credits-license"
const val CREDITS_SOURCE_ROW_TAG = "credits-source"
const val CREDITS_COMPONENT_ROW_TAG = "credits-component-"
const val CREDITS_TEXT_TAG = "credits-text-"

/**
 * "Credits and licenses" (sous-étape 20b of `archive/document-scanning`; Android: the screen of
 * Commons `CreditsActivity`): a row at the end of the settings, which opens the page of the
 * credits, then the full text of a license or what a component asks for. Everything comes from the
 * credits of `:shared` ([Credits], the same as Android and `CONTRIBUTORS.md`), the components of
 * the Linux app only; the texts are resources (`credits/`, `creditTexts` of
 * `desktop/build.gradle.kts`).
 */
object CreditsSettingsSection : SettingsSection {
    const val CREDITS_PAGE = "credits"
    const val APP_LICENSE_PAGE = "credits/license"

    fun componentPage(component: CreditedComponent) = "credits/${component.id}"

    override val slot = SettingsSlot.CREDITS

    @Composable
    override fun Content(context: SettingsContext) {
        ArdoiseListGroup {
            ArdoiseListRow(
                title = stringResource(Res.string.credits_and_licenses),
                leadingIcon = ArdoiseIcons.Info,
                trailing = ArdoiseRowTrailing.Chevron,
                onClick = { context.openPage(CREDITS_PAGE) },
                modifier = Modifier.testTag(CREDITS_ROW_TAG),
            )
        }
    }

    override val pages: Map<String, SettingsPage> =
        mapOf(CREDITS_PAGE to CreditsPage(), APP_LICENSE_PAGE to AppLicensePage) +
            Credits.of(CreditApp.DESKTOP).associate { componentPage(it) to ComponentPage(it) }
}

/** The page of the credits; [sourceUrl] is that of [Credits] (another in the tests). */
class CreditsPage(private val sourceUrl: String = Credits.SOURCE_URL) : SettingsPage {
    @Composable override fun title() = stringResource(Res.string.credits_and_licenses)

    @Composable
    override fun Content(context: SettingsContext) {
        val appName = stringResource(Res.string.app_name)
        val license = Credits.license.title
        ArdoiseListGroup {
            Column(modifier = Modifier.padding(ArdoiseDimens.space4)) {
                Text(
                    appName,
                    style = ArdoiseTheme.textStyles.headline,
                    color = ArdoiseTheme.colors.ink,
                )
                Paragraph(stringResource(Res.string.credits_copyright))
                Paragraph(stringResource(Res.string.credits_origin))
                Paragraph(stringResource(Res.string.credits_free_software, appName, license))
            }
        }
        val opener = LocalLinkOpener.current
        val scope = rememberCoroutineScope()
        ArdoiseListGroup {
            ArdoiseListRow(
                title = license,
                subtitle = stringResource(Res.string.credits_read_full_text),
                trailing = ArdoiseRowTrailing.Chevron,
                onClick = { context.openPage(CreditsSettingsSection.APP_LICENSE_PAGE) },
                modifier = Modifier.testTag(CREDITS_LICENSE_ROW_TAG),
            )
            // No link while the address of the sources doesn't exist
            if (sourceUrl.isNotBlank()) {
                ArdoiseListDivider()
                ArdoiseListRow(
                    title = stringResource(Res.string.credits_source_code),
                    subtitle = sourceUrl,
                    trailing = ArdoiseRowTrailing.Chevron,
                    onClick = { scope.launch { opener.open(sourceUrl) } },
                    modifier = Modifier.testTag(CREDITS_SOURCE_ROW_TAG),
                )
            }
        }
        ArdoiseListGroup(header = stringResource(Res.string.credits_components)) {
            Credits.of(CreditApp.DESKTOP).forEachIndexed { index, component ->
                if (index > 0) ArdoiseListDivider()
                ArdoiseListRow(
                    title = component.name,
                    subtitle =
                        (listOf(component.author) + component.licenses.map { it.title })
                            .joinToString(" · "),
                    trailing = ArdoiseRowTrailing.Chevron,
                    onClick = { context.openPage(CreditsSettingsSection.componentPage(component)) },
                    modifier = Modifier.testTag(CREDITS_COMPONENT_ROW_TAG + component.id),
                )
            }
        }
    }
}

/** The full text of the license of Notes (the GPL v3). */
private object AppLicensePage : SettingsPage {
    @Composable override fun title() = Credits.license.title

    @Composable override fun Content(context: SettingsContext) = LicenseText(Credits.license)
}

/** A component: its author, site and licenses, its notice, then the text of each license. */
private class ComponentPage(private val component: CreditedComponent) : SettingsPage {
    @Composable override fun title() = component.name

    @Composable
    override fun Content(context: SettingsContext) {
        ArdoiseListGroup {
            ArdoiseListRow(
                title = stringResource(Res.string.credits_author),
                subtitle = component.author,
            )
            ArdoiseListDivider()
            ArdoiseListRow(title = stringResource(Res.string.website), subtitle = component.url)
            ArdoiseListDivider()
            ArdoiseListRow(
                title = stringResource(Res.string.credits_license),
                subtitle = component.licenses.joinToString(", ") { it.title },
            )
        }
        Credits.noticePath(component)?.let { path ->
            TextGroup(stringResource(Res.string.credits_notice), path)
        }
        component.licenses.forEach { LicenseText(it) }
    }
}

@Composable
private fun LicenseText(license: CreditLicense) {
    Credits.licensePath(license)?.let { path -> TextGroup(license.title, path) }
}

/** The text of the resource [path], under [header], selectable (to copy). */
@Composable
private fun TextGroup(header: String, path: String) {
    val text by
        produceState<String?>(null, path) {
            value = withContext(Dispatchers.IO) { creditText(path) }
        }
    ArdoiseListGroup(header = header) {
        val shown = text
        if (shown == null) {
            ArdoiseProgressIndicator(
                label = stringResource(Res.string.loading_progress),
                modifier = Modifier.padding(ArdoiseDimens.space4),
            )
        } else {
            SelectionContainer {
                Text(
                    text = shown.trimEnd(),
                    style = ArdoiseTheme.textStyles.subtext,
                    color = ArdoiseTheme.colors.ink,
                    modifier =
                        Modifier.fillMaxWidth()
                            .padding(ArdoiseDimens.space4)
                            .testTag(CREDITS_TEXT_TAG + path),
                )
            }
        }
    }
}

@Composable
private fun Paragraph(text: String) {
    Text(
        text = text,
        style = ArdoiseTheme.textStyles.body,
        color = ArdoiseTheme.colors.inkSecondary,
        modifier = Modifier.padding(top = ArdoiseDimens.space2),
    )
}

/** The text of the credits at [path] (`credits/…`), from the resources of the app. */
fun creditText(path: String): String =
    checkNotNull(CreditsSettingsSection::class.java.getResourceAsStream("/$path")) {
            "No resource /$path"
        }
        .bufferedReader()
        .use { it.readText() }
