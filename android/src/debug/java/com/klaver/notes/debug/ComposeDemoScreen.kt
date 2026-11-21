package com.klaver.notes.debug

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.klaver.commons.compose.components.ardoise.ArdoiseButton
import com.klaver.commons.compose.components.ardoise.ArdoiseButtonVariant
import com.klaver.commons.compose.components.ardoise.ardoiseTopAppBarColors
import com.klaver.commons.compose.theme.AppTheme
import com.klaver.commons.compose.theme.ardoise.ArdoiseTheme
import com.klaver.notes.R

/**
 * Debug builds only, reached by no screen: shows that `:android` builds Compose on the Ardoise
 * theme of Commons, for the screens of the documents and the scan (feat/document-scanning, D18).
 * Checked by `ComposeDemoScreenTest` (Roborazzi, light and dark).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComposeDemoScreen() {
    AppTheme {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = ArdoiseTheme.colors.bg,
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.app_name)) },
                    colors = ardoiseTopAppBarColors(),
                )
            },
        ) { padding ->
            Column(
                modifier = Modifier.padding(padding).padding(ArdoiseTheme.spacing.screen),
                verticalArrangement = Arrangement.spacedBy(ArdoiseTheme.spacing.s4),
            ) {
                Text(
                    stringResource(R.string.new_note),
                    style = ArdoiseTheme.textStyles.body,
                    color = ArdoiseTheme.colors.ink,
                )
                ArdoiseButton(text = stringResource(R.string.add_images), onClick = {})
                ArdoiseButton(
                    text = stringResource(R.string.new_note),
                    onClick = {},
                    variant = ArdoiseButtonVariant.Tonal,
                )
            }
        }
    }
}
