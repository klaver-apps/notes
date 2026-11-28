package com.klaver.notes.credits

import com.klaver.notes.shared.credits.CreditApp
import com.klaver.notes.shared.credits.Credits
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

/**
 * Every Maven module of the APK (`debugRuntimeClasspath`, given by `android/build.gradle.kts`) is a
 * component of the credits of `:shared` (sous-étape 20b): a new dependency is added to
 * `Credits.kt`, with its license, or this test fails.
 */
class CreditsModulesTest {

    private val modules =
        System.getProperty("notes.runtimeModules").orEmpty().split(',').filter { it.isNotBlank() }

    @Test
    fun everyModuleOfTheApkIsInTheCredits() {
        assertThat(modules)
            .describedAs("modules given by the build")
            .contains("androidx.room:room-runtime")
        assertThat(Credits.uncovered(CreditApp.ANDROID, modules)).isEmpty()
    }

    @Test
    fun everyModuleOfTheCreditsIsInTheApk() {
        assertThat(Credits.unused(CreditApp.ANDROID, modules)).isEmpty()
    }
}
