package com.klaver.notes.desktop.ardoise

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import io.github.takahirom.roborazzi.captureRoboImage
import java.util.Locale
import org.junit.After
import org.junit.Before
import org.junit.Test

/**
 * Images de référence de la galerie d'Ardoise (rendu hors écran, en français) : une image par
 * section, en clair et en sombre, et les tokens en contraste élevé. `./gradlew
 * :desktop:recordRoborazziJvm` pour les enregistrer, `./gradlew :desktop:verifyRoborazziJvm` pour
 * vérifier.
 */
@OptIn(ExperimentalTestApi::class)
class ArdoiseGalleryScreenshotTest {
    private lateinit var defaultLocale: Locale

    @Before
    fun setLocale() {
        defaultLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
    }

    @After fun restoreLocale() = Locale.setDefault(defaultLocale)

    @Test fun foundations() = both(ArdoiseGallerySection.Foundations)

    @Test fun buttons() = both(ArdoiseGallerySection.Buttons)

    @Test fun bars() = both(ArdoiseGallerySection.Bars)

    @Test fun lists() = both(ArdoiseGallerySection.Lists)

    @Test fun chipsCards() = both(ArdoiseGallerySection.ChipsCards)

    @Test fun fields() = both(ArdoiseGallerySection.Fields)

    @Test fun feedback() = both(ArdoiseGallerySection.Feedback)

    @Test fun icons() = both(ArdoiseGallerySection.Icons)

    @Test fun navigation() = both(ArdoiseGallerySection.Navigation)

    @Test fun tabs() = both(ArdoiseGallerySection.Tabs)

    @Test fun toolbar() = both(ArdoiseGallerySection.Toolbar)

    @Test fun tags() = both(ArdoiseGallerySection.Tags)

    /** Le survol (souris sur une ligne du menu, un onglet inactif, un bouton, la puce d'ajout). */
    @Test
    fun hover() {
        hoverCapture(ArdoiseGallerySection.Navigation, "gallery-nav-1", darkTheme = false)
        hoverCapture(ArdoiseGallerySection.Navigation, "gallery-nav-1", darkTheme = true)
        hoverCapture(ArdoiseGallerySection.Tabs, "gallery-tab-1", darkTheme = false)
        hoverCapture(ArdoiseGallerySection.Tabs, "gallery-tab-1", darkTheme = true)
        hoverCapture(ArdoiseGallerySection.Toolbar, "gallery-toolbtn", darkTheme = false)
        hoverCapture(ArdoiseGallerySection.Toolbar, "gallery-toolbtn", darkTheme = true)
        hoverCapture(ArdoiseGallerySection.Tags, "gallery-addchip", darkTheme = false)
        hoverCapture(ArdoiseGallerySection.Tags, "gallery-addchip", darkTheme = true)
    }

    @Test
    fun foundationsHighContrast() {
        capture(ArdoiseGallerySection.Foundations, darkTheme = false, highContrast = true)
        capture(ArdoiseGallerySection.Foundations, darkTheme = true, highContrast = true)
    }

    private fun hoverCapture(section: ArdoiseGallerySection, tag: String, darkTheme: Boolean) =
        runDesktopComposeUiTest(width = WIDTH, height = HEIGHT) {
            setContent { ArdoiseTheme(darkTheme = darkTheme) { GallerySection(section) } }
            onNodeWithTag(tag).performMouseInput { moveTo(center) }
            waitForIdle()
            val theme = if (darkTheme) "dark" else "light"
            onNodeWithTag(section.tag)
                .captureRoboImage("ArdoiseGallery_${section.name}_hover_$theme.png")
        }

    private fun both(section: ArdoiseGallerySection) {
        capture(section, darkTheme = false)
        capture(section, darkTheme = true)
    }

    private fun capture(
        section: ArdoiseGallerySection,
        darkTheme: Boolean,
        highContrast: Boolean = false,
    ) =
        runDesktopComposeUiTest(width = WIDTH, height = HEIGHT) {
            setContent {
                ArdoiseTheme(darkTheme = darkTheme, highContrast = highContrast) {
                    GallerySection(section)
                }
            }
            val theme = (if (darkTheme) "dark" else "light") + if (highContrast) "_hc" else ""
            onNodeWithTag(section.tag).captureRoboImage("ArdoiseGallery_${section.name}_$theme.png")
        }

    private companion object {
        const val WIDTH = 520
        const val HEIGHT = 1400
    }
}
