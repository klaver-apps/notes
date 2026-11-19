package com.klaver.notes.desktop.ardoise

import androidx.compose.foundation.ContextMenuItem
import androidx.compose.foundation.ContextMenuRepresentation
import androidx.compose.foundation.ContextMenuState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.PlatformLocalization
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.window.rememberPopupPositionProviderAtPosition
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.copy
import com.klaver.notes.desktop.resources.desktop_cut
import com.klaver.notes.desktop.resources.desktop_paste
import com.klaver.notes.desktop.resources.select_all
import org.jetbrains.compose.resources.stringResource

/** Test tag of the menu of a right click in a text. */
const val ARDOISE_CONTEXT_MENU_TAG = "ardoise-context-menu"

/**
 * The menu that Compose opens on a right click in a text (cut, copy, paste, select all), drawn as
 * the menus of Ardoise ([ArdoiseDropdownMenu]) instead of the bare grey menu of Compose. Given to
 * the whole app by [ArdoiseTheme] (`LocalContextMenuRepresentation`), as the words of the items
 * ([ardoiseTextMenuLocalization]).
 */
object ArdoiseContextMenuRepresentation : ContextMenuRepresentation {
    @OptIn(ExperimentalComposeUiApi::class)
    @Composable
    override fun Representation(state: ContextMenuState, items: () -> List<ContextMenuItem>) {
        val status = state.status as? ContextMenuState.Status.Open ?: return
        val close = { state.status = ContextMenuState.Status.Closed }
        // The items of this opening (what can be cut or pasted is read when the menu opens)
        val entries = remember(status) { items() }
        if (entries.isEmpty()) return
        Popup(
            popupPositionProvider = rememberPopupPositionProviderAtPosition(status.rect.center),
            onDismissRequest = close,
            properties = PopupProperties(focusable = true),
        ) {
            ArdoiseContextMenu(entries.map { ArdoiseMenuItem(it.label, it.onClick) }, close)
        }
    }
}

/** The panel of the menu: the surface, the edge, the shadow and the items of [ArdoiseMenuPanel]. */
@Composable
private fun ArdoiseContextMenu(items: List<ArdoiseMenuItem>, onDismissRequest: () -> Unit) {
    val focusManager = LocalFocusManager.current
    Surface(
        modifier =
            Modifier.testTag(ARDOISE_CONTEXT_MENU_TAG)
                .ardoiseSurfaceEdge(ArdoiseShapes.medium)
                // Up and down go from one item to the next, as in the other menus
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.DirectionDown -> focusManager.moveFocus(FocusDirection.Next)
                        Key.DirectionUp -> focusManager.moveFocus(FocusDirection.Previous)
                        else -> false
                    }
                },
        shape = ArdoiseShapes.medium,
        color = ArdoiseTheme.colors.surfaceRaised,
        shadowElevation = ArdoiseTheme.floatElevation,
    ) {
        Column(
            modifier =
                Modifier.width(IntrinsicSize.Max)
                    .widthIn(min = ArdoiseDimens.menuMinWidth, max = ArdoiseDimens.menuMaxWidth)
                    .padding(vertical = ArdoiseDimens.space2)
        ) {
            ArdoiseMenuItems(listOf(items), onDismissRequest)
        }
    }
}

/**
 * The words of the menu of a text in the language of the app (Compose has them in English only):
 * "Copy" and "Select all" of Commons, "Cut" and "Paste" of the PC.
 */
@Composable
internal fun ardoiseTextMenuLocalization(): PlatformLocalization {
    val copy = stringResource(Res.string.copy)
    val cut = stringResource(Res.string.desktop_cut)
    val paste = stringResource(Res.string.desktop_paste)
    val selectAll = stringResource(Res.string.select_all)
    return remember(copy, cut, paste, selectAll) {
        object : PlatformLocalization {
            override val copy = copy
            override val cut = cut
            override val paste = paste
            override val selectAll = selectAll
        }
    }
}
