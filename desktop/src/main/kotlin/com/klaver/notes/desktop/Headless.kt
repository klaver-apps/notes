package com.klaver.notes.desktop

import java.util.concurrent.CountDownLatch
import sun.misc.Signal

/**
 * Mode sans fenêtre (`--headless`) : l'app tourne en fond jusqu'à SIGTERM ou SIGINT, puis s'arrête
 * proprement (code de sortie 0). La synchro (sous-étapes 05 et 07) et la barre système (16) s'y
 * brancheront.
 */
class HeadlessRunner {
    private val stopRequested = CountDownLatch(1)

    /** Demande l'arrêt ; appelé par les signaux, ou directement. */
    fun requestStop() = stopRequested.countDown()

    /** Installe les gestionnaires de SIGTERM et SIGINT, puis bloque jusqu'à l'arrêt. */
    fun run() {
        for (name in listOf("TERM", "INT")) {
            try {
                Signal.handle(Signal(name)) {
                    AppLog.info("Signal SIG$name reçu, arrêt demandé")
                    requestStop()
                }
            } catch (e: IllegalArgumentException) {
                // Signal réservé par la JVM ou le système : l'arrêt par défaut de la JVM s'applique
                AppLog.warning("Signal SIG$name non intercepté", e)
            }
        }
        AppLog.info("Démarré sans fenêtre (pid ${ProcessHandle.current().pid()})")
        stopRequested.await()
        AppLog.info("Arrêt du mode sans fenêtre")
    }
}
