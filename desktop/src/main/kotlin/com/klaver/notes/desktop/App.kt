package com.klaver.notes.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.klaver.notes.desktop.ardoise.ArdoiseButton
import com.klaver.notes.desktop.ardoise.ArdoiseButtonVariant
import com.klaver.notes.desktop.ardoise.ArdoiseDimens
import com.klaver.notes.desktop.ardoise.ArdoiseTheme
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.sync_devices
import com.klaver.notes.desktop.sync.DevicesScreen
import com.klaver.notes.desktop.sync.SyncService
import org.jetbrains.compose.resources.stringResource

/** Nom de l'app (titre de la fenêtre) : nom propre, non traduit. */
const val APP_NAME = "Notes"

/** Tag du contenu racine, pour les tests d'interface. */
const val APP_ROOT_TAG = "app-root"

/** Tag du bouton qui ouvre l'écran des appareils. */
const val OPEN_DEVICES_TAG = "open-devices"

/**
 * Contenu de la fenêtre principale, dans le thème Ardoise (sous-étape 08). Presque vide pour
 * l'instant, en attendant l'écran principal (09). Seul écran : les appareils appairés (sous-étape
 * 05), ouvert par un bouton quand la synchro est là. Les textes suivent la langue de la session
 * (chaînes générées depuis Notes Android).
 *
 * @param sync la synchro de l'app ; `null` quand elle est coupée (`--no-sync`)
 * @param showDevices ouvre directement l'écran des appareils
 */
@Composable
fun NotesApp(darkTheme: Boolean, sync: SyncService? = null, showDevices: Boolean = false) {
    ArdoiseTheme(darkTheme = darkTheme) {
        Surface(
            modifier = Modifier.fillMaxSize().testTag(APP_ROOT_TAG),
            color = ArdoiseTheme.colors.bg,
            contentColor = ArdoiseTheme.colors.ink,
        ) {
            if (sync != null) SyncScreens(sync, showDevices)
        }
    }
}

@Composable
private fun SyncScreens(sync: SyncService, showDevicesAtStart: Boolean) {
    var showDevices by remember { mutableStateOf(showDevicesAtStart) }
    if (showDevices) {
        val state by sync.state.collectAsState()
        // Les demandes d'appairage ne sont acceptées que tant que cet écran est ouvert
        DisposableEffect(sync) {
            sync.setPairingOpen(true)
            onDispose { sync.setPairingOpen(false) }
        }
        DevicesScreen(
            state = state,
            onAcceptPairing = { sync.acceptPairing() },
            onRejectPairing = { sync.rejectPairing() },
            onForget = { sync.forget(it) },
            onBack = { showDevices = false },
        )
    } else {
        Box(
            Modifier.fillMaxSize().padding(ArdoiseDimens.space2),
            contentAlignment = Alignment.TopEnd,
        ) {
            ArdoiseButton(
                text = stringResource(Res.string.sync_devices),
                onClick = { showDevices = true },
                modifier = Modifier.testTag(OPEN_DEVICES_TAG),
                variant = ArdoiseButtonVariant.Plain,
            )
        }
    }
}
