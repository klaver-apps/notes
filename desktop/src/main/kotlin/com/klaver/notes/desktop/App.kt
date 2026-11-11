package com.klaver.notes.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.material.darkColors
import androidx.compose.material.lightColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.klaver.notes.desktop.sync.DevicesScreen
import com.klaver.notes.desktop.sync.SyncService

/** Nom de l'app (titre de la fenêtre) : nom propre, non traduit. */
const val APP_NAME = "Notes"

/** Tag du contenu racine, pour les tests d'interface. */
const val APP_ROOT_TAG = "app-root"

/** Tag du bouton qui ouvre l'écran des appareils. */
const val OPEN_DEVICES_TAG = "open-devices"

/**
 * Contenu de la fenêtre principale. Presque vide pour l'instant : thème par défaut, en attendant le
 * design system Ardoise (sous-étape 08) et l'écran principal (09). Seul écran : les appareils
 * appairés (sous-étape 05), ouvert par un bouton quand la synchro est là.
 *
 * @param sync la synchro de l'app ; `null` quand elle est coupée (`--no-sync`)
 * @param showDevices ouvre directement l'écran des appareils
 */
@Composable
fun NotesApp(
    darkTheme: Boolean,
    sync: SyncService? = null,
    strings: Strings = Strings.English,
    showDevices: Boolean = false,
) {
    MaterialTheme(colors = if (darkTheme) darkColors() else lightColors()) {
        CompositionLocalProvider(LocalStrings provides strings) {
            Surface(modifier = Modifier.fillMaxSize().testTag(APP_ROOT_TAG)) {
                if (sync != null) SyncScreens(sync, showDevices)
            }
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
        Box(Modifier.fillMaxSize().padding(8.dp), contentAlignment = Alignment.TopEnd) {
            TextButton(
                onClick = { showDevices = true },
                modifier = Modifier.testTag(OPEN_DEVICES_TAG),
            ) {
                Text(LocalStrings.current.devices)
            }
        }
    }
}
