package com.klaver.notes.desktop

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Surface
import androidx.compose.material.darkColors
import androidx.compose.material.lightColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

/** Nom de l'app (titre de la fenêtre) : nom propre, non traduit. */
const val APP_NAME = "Notes"

/** Tag du contenu racine, pour les tests d'interface. */
const val APP_ROOT_TAG = "app-root"

/**
 * Contenu de la fenêtre principale. Vide pour l'instant : thème par défaut, en attendant le design
 * system Ardoise (sous-étape 08) et l'écran principal (09).
 */
@Composable
fun NotesApp(darkTheme: Boolean) {
    MaterialTheme(colors = if (darkTheme) darkColors() else lightColors()) {
        Surface(modifier = Modifier.fillMaxSize().testTag(APP_ROOT_TAG)) {}
    }
}
