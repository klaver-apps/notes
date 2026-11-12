package com.klaver.notes.desktop.lock

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.klaver.notes.desktop.ardoise.ArdoiseDialog
import com.klaver.notes.desktop.ardoise.ArdoiseDimens
import com.klaver.notes.desktop.ardoise.ArdoiseIcons
import com.klaver.notes.desktop.ardoise.ArdoiseListDivider
import com.klaver.notes.desktop.ardoise.ArdoiseListGroup
import com.klaver.notes.desktop.ardoise.ArdoiseRadioRow
import com.klaver.notes.desktop.ardoise.ArdoiseSwitchRow
import com.klaver.notes.desktop.ardoise.ArdoiseTopAppBar
import com.klaver.notes.desktop.ardoise.ArdoiseTopBarNavigation
import com.klaver.notes.desktop.ardoise.ArdoiseValueRow
import com.klaver.notes.desktop.ardoise.NotesIcons
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.desktop_app_lock
import com.klaver.notes.desktop.resources.desktop_app_lock_summary
import com.klaver.notes.desktop.resources.desktop_lock_delay
import com.klaver.notes.desktop.resources.desktop_lock_delay_hour
import com.klaver.notes.desktop.resources.desktop_lock_delay_immediately
import com.klaver.notes.desktop.resources.desktop_lock_delay_minutes
import com.klaver.notes.desktop.resources.desktop_lock_footer
import com.klaver.notes.desktop.resources.security
import com.klaver.notes.desktop.resources.settings
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Tags for the tests. */
const val APP_LOCK_SWITCH_TAG = "app-lock-switch"
const val LOCK_DELAY_TAG = "lock-delay"
const val LOCK_DELAY_OPTION_TAG = "lock-delay-"

/**
 * The section "Security" of the settings (sous-étape 13), for the screen of the settings of the
 * sous-étape 14: the lock of the app with the password of the session (Android: "Lock app with
 * device biometric or PIN") and its delay; the footer says how the hidden notes lock. Turning the
 * lock on asks for the password first ([NotesLock.setAppLock]).
 */
@Composable
fun LockSettingsSection(lock: NotesLock, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val settings by lock.settings.collectAsState()
    val authenticating by lock.authenticating.collectAsState()
    var delayDialog by remember { mutableStateOf(false) }
    ArdoiseListGroup(
        modifier = modifier,
        header = stringResource(Res.string.security),
        footer = stringResource(Res.string.desktop_lock_footer),
    ) {
        ArdoiseSwitchRow(
            title = stringResource(Res.string.desktop_app_lock),
            subtitle = stringResource(Res.string.desktop_app_lock_summary),
            checked = settings.appLock,
            onCheckedChange = { enabled -> scope.launch { lock.setAppLock(enabled) } },
            leadingIcon = ArdoiseIcons.Lock,
            enabled = authenticating == null,
            modifier = Modifier.testTag(APP_LOCK_SWITCH_TAG),
        )
        ArdoiseListDivider(hasLeadingIcon = true)
        ArdoiseValueRow(
            title = stringResource(Res.string.desktop_lock_delay),
            value = delayText(settings.delay),
            onClick = { delayDialog = true },
            enabled = settings.appLock,
            leadingIcon = NotesIcons.Schedule,
            modifier = Modifier.testTag(LOCK_DELAY_TAG),
        )
    }
    if (delayDialog) {
        ArdoiseDialog(
            title = stringResource(Res.string.desktop_lock_delay),
            onDismissRequest = { delayDialog = false },
        ) {
            Column(modifier = Modifier.selectableGroup()) {
                LockDelay.entries.forEach { delay ->
                    ArdoiseRadioRow(
                        text = delayText(delay),
                        selected = delay == settings.delay,
                        onClick = {
                            delayDialog = false
                            scope.launch { lock.setDelay(delay) }
                        },
                        modifier = Modifier.testTag(LOCK_DELAY_OPTION_TAG + delay.name),
                    )
                }
            }
        }
    }
}

@Composable
private fun delayText(delay: LockDelay): String =
    when (delay) {
        LockDelay.IMMEDIATELY -> stringResource(Res.string.desktop_lock_delay_immediately)
        LockDelay.HOUR_1 -> stringResource(Res.string.desktop_lock_delay_hour)
        else -> {
            val minutes = (delay.millis / 60_000).toInt()
            pluralStringResource(Res.plurals.desktop_lock_delay_minutes, minutes, minutes)
        }
    }

/**
 * **Provisional** screen of the settings, with the section "Security" only, until the screen of the
 * sous-étape 14 (which takes [LockSettingsSection] and replaces this one).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProvisionalSettingsScreen(lock: NotesLock, onBack: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize()) {
        ArdoiseTopAppBar(
            title = stringResource(Res.string.settings),
            navigation = ArdoiseTopBarNavigation.Back,
            onNavigate = onBack,
        )
        Box(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter,
        ) {
            LockSettingsSection(
                lock,
                modifier =
                    Modifier.widthIn(max = ArdoiseDimens.readingMaxWidth)
                        .padding(top = ArdoiseDimens.space4),
            )
        }
    }
}
