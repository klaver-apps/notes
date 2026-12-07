package com.klaver.notes.desktop.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.klaver.notes.desktop.ardoise.ArdoiseDimens
import com.klaver.notes.desktop.ardoise.ArdoiseTopAppBar
import com.klaver.notes.desktop.ardoise.ArdoiseTopBarNavigation
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.settings
import org.jetbrains.compose.resources.stringResource

/** Tags for the tests. */
const val SETTINGS_SCREEN_TAG = "settings-screen"
const val SETTINGS_LIST_TAG = "settings-list"

/**
 * The screen of the settings (Android: `SettingsFragment`), opened from the menu on the left of the
 * window: the sections of [SettingsContext.sections] shown, in the order of their slots, in a
 * column of reading width. "Back" only when [onBack] is given.
 */
@Composable
fun SettingsScreen(context: SettingsContext, onBack: (() -> Unit)?) {
    val shown =
        context.sections
            .withIndex()
            .filter { it.value.isShown(context) }
            .sortedWith(compareBy({ it.value.slot }, { it.index }))
            .map { it.value }
    SettingsScaffold(stringResource(Res.string.settings), onBack) {
        shown.forEach { section -> section.Content(context) }
    }
}

/**
 * A screen opened from a section ([SettingsSection.pages], [SettingsContext.openPage]): "Back"
 * leads to the settings. Nothing but the bar if no section has the page [id].
 */
@Composable
fun SettingsPageScreen(id: String, context: SettingsContext, onBack: () -> Unit) {
    val page = context.sections.firstNotNullOfOrNull { it.pages[id] }
    SettingsScaffold(page?.title().orEmpty(), onBack) { page?.Content(context) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsScaffold(
    title: String,
    onBack: (() -> Unit)?,
    content: @Composable () -> Unit,
) {
    val scroll = rememberScrollState()
    Column(modifier = Modifier.fillMaxSize().testTag(SETTINGS_SCREEN_TAG)) {
        // The colour `bar` and a line under it once the content goes under it
        ArdoiseTopAppBar(
            title = title,
            navigation = if (onBack != null) ArdoiseTopBarNavigation.Back else null,
            onNavigate = { onBack?.invoke() },
            scrolled = scroll.canScrollBackward,
        )
        Box(
            modifier =
                Modifier.fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(scroll)
                    .testTag(SETTINGS_LIST_TAG),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier =
                    Modifier.widthIn(max = ArdoiseDimens.readingMaxWidth)
                        .padding(top = ArdoiseDimens.space4)
            ) {
                content()
            }
        }
    }
}
