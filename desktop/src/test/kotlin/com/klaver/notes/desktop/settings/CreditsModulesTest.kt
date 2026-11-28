package com.klaver.notes.desktop.settings

import com.klaver.notes.shared.credits.CreditApp
import com.klaver.notes.shared.credits.Credits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Every Maven module of the Linux app (`runtimeClasspath`, given by `desktop/build.gradle.kts`) is
 * a component of the credits of `:shared` (sous-étape 20b): a new dependency is added to
 * `Credits.kt`, with its license, or this test fails.
 */
class CreditsModulesTest {
    private val modules =
        System.getProperty("notes.runtimeModules").orEmpty().split(',').filter { it.isNotBlank() }

    @Test
    fun everyModuleOfTheAppIsInTheCredits() {
        assertTrue("modules given by the build: $modules", "org.apache.pdfbox:pdfbox" in modules)
        assertEquals(emptyList<String>(), Credits.uncovered(CreditApp.DESKTOP, modules))
    }

    @Test
    fun everyModuleOfTheCreditsIsInTheApp() {
        assertEquals(emptyList<String>(), Credits.unused(CreditApp.DESKTOP, modules))
    }
}
