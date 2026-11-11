package com.klaver.notes.desktop

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.klaver.notes.desktop.ardoise.ArdoiseTheme

/** Nom de l'app (titre de la fenêtre) : nom propre, non traduit. */
const val APP_NAME = "Notes"

/** Tag du contenu racine, pour les tests d'interface. */
const val APP_ROOT_TAG = "app-root"

/**
 * Contenu de la fenêtre principale, dans le thème Ardoise (sous-étape 08). Vide pour l'instant, en
 * attendant l'écran principal (09).
 */
@Composable
fun NotesApp(darkTheme: Boolean) {
    ArdoiseTheme(darkTheme = darkTheme) {
        Surface(
            modifier = Modifier.fillMaxSize().testTag(APP_ROOT_TAG),
            color = ArdoiseTheme.colors.bg,
            contentColor = ArdoiseTheme.colors.ink,
        ) {}
    }
}
