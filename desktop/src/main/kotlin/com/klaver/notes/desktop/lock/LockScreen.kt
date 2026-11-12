package com.klaver.notes.desktop.lock

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.klaver.notes.desktop.ardoise.ArdoiseButton
import com.klaver.notes.desktop.ardoise.ArdoiseDialog
import com.klaver.notes.desktop.ardoise.ArdoiseDimens
import com.klaver.notes.desktop.ardoise.ArdoiseIcons
import com.klaver.notes.desktop.ardoise.ArdoiseTheme
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.desktop_auth_failed
import com.klaver.notes.desktop.resources.desktop_lock_screen_message
import com.klaver.notes.desktop.resources.desktop_lock_screen_title
import com.klaver.notes.desktop.resources.desktop_no_auth_agent
import com.klaver.notes.desktop.resources.desktop_password_unavailable_title
import com.klaver.notes.desktop.resources.desktop_polkit_missing
import com.klaver.notes.desktop.resources.desktop_polkit_not_installed
import com.klaver.notes.desktop.resources.desktop_unlock
import com.klaver.notes.desktop.resources.ok
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Tags for the tests. */
const val LOCK_SCREEN_TAG = "lock-screen"
const val UNLOCK_BUTTON_TAG = "unlock-button"
const val LOCK_PROBLEM_TAG = "lock-problem"

/**
 * What the window shows while the app is locked (Android hides the screen and shows the prompt of
 * the system): nothing of the notes, the lock and "Unlock", which asks for the password of the
 * session in the dialog of the system. The prompt is not shown by itself: the dialog would come
 * back each time the window gets the focus.
 */
@Composable
fun LockScreen(lock: NotesLock) {
    val scope = rememberCoroutineScope()
    val authenticating by lock.authenticating.collectAsState()
    val focus = remember { FocusRequester() }
    // Enter or Space unlock: the button has the keyboard
    LaunchedEffect(Unit) {
        try {
            focus.requestFocus()
        } catch (_: IllegalStateException) {
            // Not laid out
        }
    }
    Box(
        modifier = Modifier.fillMaxSize().testTag(LOCK_SCREEN_TAG),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier =
                Modifier.widthIn(max = ArdoiseDimens.readingMaxWidth).padding(ArdoiseDimens.space6),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space3),
        ) {
            Icon(
                ArdoiseIcons.Lock,
                contentDescription = null,
                tint = ArdoiseTheme.colors.inkSecondary,
                modifier = Modifier.size(ArdoiseDimens.iconEmpty),
            )
            Text(
                text = stringResource(Res.string.desktop_lock_screen_title),
                style = ArdoiseTheme.textStyles.headline,
                color = ArdoiseTheme.colors.ink,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = stringResource(Res.string.desktop_lock_screen_message),
                style = ArdoiseTheme.textStyles.subtext,
                color = ArdoiseTheme.colors.inkSecondary,
                textAlign = TextAlign.Center,
            )
            ArdoiseButton(
                text = stringResource(Res.string.desktop_unlock),
                onClick = { scope.launch { lock.unlockApp() } },
                icon = ArdoiseIcons.Lock,
                loading = authenticating != null,
                modifier =
                    Modifier.padding(top = ArdoiseDimens.space3)
                        .focusRequester(focus)
                        .testTag(UNLOCK_BUTTON_TAG),
            )
        }
    }
}

/**
 * Why the password of the session could not be asked ([NotesLock.problems]): a dialog, as Android
 * says that the phone has no screen lock.
 */
@Composable
fun LockProblemDialog(lock: NotesLock) {
    var problem by remember { mutableStateOf<LockProblem?>(null) }
    LaunchedEffect(lock) { lock.problems.collect { problem = it } }
    val current = problem ?: return
    val message =
        when (current) {
            LockProblem.NOT_INSTALLED -> Res.string.desktop_polkit_not_installed
            LockProblem.NO_POLKIT -> Res.string.desktop_polkit_missing
            LockProblem.NO_AGENT -> Res.string.desktop_no_auth_agent
            LockProblem.FAILED -> Res.string.desktop_auth_failed
        }
    ArdoiseDialog(
        title = stringResource(Res.string.desktop_password_unavailable_title),
        onDismissRequest = { problem = null },
        dismissLabel = stringResource(Res.string.ok),
        modifier = Modifier.testTag(LOCK_PROBLEM_TAG),
    ) {
        Text(
            text = stringResource(message),
            style = ArdoiseTheme.textStyles.body,
            color = ArdoiseTheme.colors.inkSecondary,
        )
    }
}
