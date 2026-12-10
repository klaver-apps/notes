package com.klaver.notes.shared

/** Platform the shared code runs on. */
enum class Platform {
    ANDROID,
    DESKTOP,
}

/** Current platform, provided by each target (`androidMain`, `jvmMain`). */
expect val currentPlatform: Platform
