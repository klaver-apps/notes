package com.klaver.notes.desktop

import java.util.concurrent.CountDownLatch
import sun.misc.Signal

/**
 * Mode without a window (`--headless`): the app runs in the background until SIGTERM or SIGINT,
 * then stops cleanly (exit code 0). The sync (sous-étapes 05 and 07) and the system tray (16) will
 * plug into it.
 */
class HeadlessRunner {
    private val stopRequested = CountDownLatch(1)

    /** Asks for the stop; called by the signals, or directly. */
    fun requestStop() = stopRequested.countDown()

    /** Installs the handlers of SIGTERM and SIGINT, then blocks until the stop. */
    fun run() {
        for (name in listOf("TERM", "INT")) {
            try {
                Signal.handle(Signal(name)) {
                    AppLog.info("Signal SIG$name reçu, arrêt demandé")
                    requestStop()
                }
            } catch (e: IllegalArgumentException) {
                // Signal reserved by the JVM or the system: the default stop of the JVM applies
                AppLog.warning("Signal SIG$name non intercepté", e)
            }
        }
        AppLog.info("Démarré sans fenêtre (pid ${ProcessHandle.current().pid()})")
        stopRequested.await()
        AppLog.info("Arrêt du mode sans fenêtre")
    }
}
