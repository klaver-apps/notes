package com.klaver.notes.desktop

import androidx.compose.runtime.staticCompositionLocalOf
import java.util.Locale

/**
 * The texts of the app, in English and in French, picked from the language of the session.
 *
 * Temporary home: the translations of Notes will be generated from the Android resources with the
 * design system (sous-étape 08); these texts then move there. Until then no text is written in a
 * screen: every one is here, in both languages.
 */
data class Strings(
    val devices: String,
    val back: String,
    val thisComputer: String,
    /** With the name of the computer. */
    val visibleAs: String,
    val notDiscoverable: String,
    /** With the port. */
    val portUnavailable: String,
    val identityUnavailable: String,
    val howToPair: String,
    val pairedDevices: String,
    val noPairedDevice: String,
    val connected: String,
    val notConnected: String,
    val forget: String,
    val cancel: String,
    /** With the name of the device. */
    val forgetQuestion: String,
    /** With the name of the device. */
    val pairingRequest: String,
    val pairingCompare: String,
    val pair: String,
    val refuse: String,
    val waitingForOtherDevice: String,
    val pairingDone: String,
    val pairingRefusedThere: String,
    val pairingFailed: String,
) {
    companion object {
        val English =
            Strings(
                devices = "Devices",
                back = "Back",
                thisComputer = "This computer",
                visibleAs = "Visible on the local network as “%s”",
                notDiscoverable =
                    "Not announced on the local network. On the phone, add this computer by its " +
                        "address.",
                portUnavailable =
                    "Synchronisation unavailable: port %d is in use (is Notes already running?)",
                identityUnavailable =
                    "Synchronisation unavailable: the identity of this computer can't be read.",
                howToPair =
                    "To pair a phone, open Notes on it, then Settings › Devices, and choose this " +
                        "computer. Both devices must be on the same Wi-Fi network. Pairing " +
                        "requests are only accepted while this screen is open.",
                pairedDevices = "Paired devices",
                noPairedDevice = "No paired device",
                connected = "Connected",
                notConnected = "Not connected",
                forget = "Forget",
                cancel = "Cancel",
                forgetQuestion = "Forget “%s”? It will no longer synchronise with this computer.",
                pairingRequest = "“%s” asks to be paired",
                pairingCompare = "Check that this code is also shown on the other device:",
                pair = "Pair",
                refuse = "Refuse",
                waitingForOtherDevice = "Waiting for the other device…",
                pairingDone = "Pairing done",
                pairingRefusedThere = "Pairing refused on the other device",
                pairingFailed = "Pairing interrupted",
            )

        val French =
            Strings(
                devices = "Appareils",
                back = "Retour",
                thisComputer = "Cet ordinateur",
                visibleAs = "Visible sur le réseau local sous le nom « %s »",
                notDiscoverable =
                    "Non annoncé sur le réseau local. Sur le téléphone, ajoute cet ordinateur " +
                        "par son adresse.",
                portUnavailable =
                    "Synchronisation indisponible : le port %d est occupé (Notes est-elle déjà " +
                        "lancée ?)",
                identityUnavailable =
                    "Synchronisation indisponible : l'identité de cet ordinateur est illisible.",
                howToPair =
                    "Pour appairer un téléphone, ouvre Notes dessus, puis Réglages › Appareils, " +
                        "et choisis cet ordinateur. Les deux appareils doivent être sur le même " +
                        "réseau Wi-Fi. Les demandes d'appairage ne sont acceptées que tant que " +
                        "cet écran est ouvert.",
                pairedDevices = "Appareils appairés",
                noPairedDevice = "Aucun appareil appairé",
                connected = "Connecté",
                notConnected = "Non connecté",
                forget = "Oublier",
                cancel = "Annuler",
                forgetQuestion =
                    "Oublier « %s » ? Il ne se synchronisera plus avec cet ordinateur.",
                pairingRequest = "« %s » demande à être appairé",
                pairingCompare = "Vérifie que ce code est aussi affiché sur l'autre appareil :",
                pair = "Appairer",
                refuse = "Refuser",
                waitingForOtherDevice = "En attente de l'autre appareil…",
                pairingDone = "Appairage réussi",
                pairingRefusedThere = "Appairage refusé sur l'autre appareil",
                pairingFailed = "Appairage interrompu",
            )

        /** French for a session in French, English for every other language. */
        fun of(locale: Locale = Locale.getDefault()): Strings =
            if (locale.language == Locale.FRENCH.language) French else English
    }
}

/** The texts of the screens; English unless the window provides those of the session. */
val LocalStrings = staticCompositionLocalOf { Strings.English }
