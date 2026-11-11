package com.klaver.notes.shared

/** Plateforme sur laquelle tourne le code commun. */
enum class Platform {
    ANDROID,
    DESKTOP,
}

/** Plateforme courante, fournie par chaque cible (`androidMain`, `jvmMain`). */
expect val currentPlatform: Platform
