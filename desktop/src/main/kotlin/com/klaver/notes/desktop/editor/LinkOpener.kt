package com.klaver.notes.desktop.editor

import androidx.compose.runtime.staticCompositionLocalOf
import com.klaver.notes.desktop.AppLog
import java.awt.Desktop
import java.io.IOException
import java.net.URI
import java.net.URISyntaxException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Opens the web addresses of the links of the notes (the browser of the system). */
fun interface LinkOpener {
    /** Opens [url]; `false` if it can't be opened (not an address, nothing to open it with). */
    suspend fun open(url: String): Boolean
}

/**
 * The browser of the session: by the desktop of Java when it can, else `xdg-open` (what the
 * desktops of Linux use to open an address with the application chosen by the user).
 */
object SystemLinkOpener : LinkOpener {
    override suspend fun open(url: String): Boolean =
        withContext(Dispatchers.IO) {
            val uri =
                try {
                    URI(browsableUrl(url.trim()))
                } catch (_: URISyntaxException) {
                    return@withContext false
                }
            if (uri.scheme.isNullOrEmpty()) return@withContext false
            try {
                if (
                    Desktop.isDesktopSupported() &&
                        Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)
                ) {
                    Desktop.getDesktop().browse(uri)
                } else {
                    ProcessBuilder("xdg-open", uri.toString())
                        .redirectErrorStream(true)
                        .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                        .start()
                }
                true
            } catch (e: IOException) {
                AppLog.warning("Ouverture d'un lien impossible", e)
                false
            } catch (e: UnsupportedOperationException) {
                AppLog.warning("Ouverture d'un lien impossible", e)
                false
            }
        }
}

/** How the editor opens the web addresses: the browser of the system, or a fake in the tests. */
val LocalLinkOpener = staticCompositionLocalOf<LinkOpener> { SystemLinkOpener }
