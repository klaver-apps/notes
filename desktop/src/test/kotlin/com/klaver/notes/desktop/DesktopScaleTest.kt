package com.klaver.notes.desktop

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Sous-étape 24b : l'échelle que le bureau demande aux applications X11 qui « se mettent à
 * l'échelle elles-mêmes » (KDE, XWayland), lue dans ses XSETTINGS.
 */
class DesktopScaleTest {
    private fun scale(vararg settings: Pair<String, Any>, awtScale: Double = 1.0) =
        DesktopScale.fromXSettings(settings.toMap()::get, awtScale)

    @Test
    fun theScaleOfKdeIsReadFromTheUnscaledDpi() {
        // Valeurs relevées sur le laptop : écran à 1,15, applications X11 à l'échelle d'elles-mêmes
        assertEquals(
            1.15f,
            scale("Gdk/UnscaledDPI" to 113049, "Gdk/WindowScalingFactor" to 1),
            0.001f,
        )
        assertEquals(1.25f, scale("Gdk/UnscaledDPI" to 120 * 1024), 0.001f)
        // GTK multiplie les deux
        assertEquals(
            2.5f,
            scale("Gdk/UnscaledDPI" to 120 * 1024, "Gdk/WindowScalingFactor" to 2),
            0.001f,
        )
    }

    @Test
    fun theXftDpiServesWithoutTheUnscaledDpi() {
        assertEquals(1.5f, scale("Xft/DPI" to 144 * 1024), 0.001f)
    }

    @Test
    fun nothingChangesWhenTheDesktopEnlargesTheWindowItself() {
        // KWin agrandit les applications X11 : 96 dpi
        assertEquals(1f, scale("Gdk/UnscaledDPI" to 98304, "Gdk/WindowScalingFactor" to 1))
        // Aucun réglage du bureau (autre bureau, pas de XSETTINGS)
        assertEquals(1f, scale())
        // Presque 1 : arrondi
        assertEquals(1f, scale("Gdk/UnscaledDPI" to 98500))
    }

    @Test
    fun whatAwtAlreadyAppliesIsNotAppliedTwice() {
        // GDK_SCALE=2 : AWT agrandit déjà ×2
        assertEquals(
            1f,
            scale("Gdk/UnscaledDPI" to 98304, "Gdk/WindowScalingFactor" to 2, awtScale = 2.0),
        )
        assertEquals(1.25f, scale("Gdk/UnscaledDPI" to 240 * 1024, awtScale = 2.0), 0.001f)
    }

    @Test
    fun strangeValuesAreIgnored() {
        assertEquals(1f, scale("Gdk/UnscaledDPI" to "beaucoup"))
        assertEquals(1f, scale("Gdk/UnscaledDPI" to 0))
        assertEquals(1f, scale("Gdk/UnscaledDPI" to 96 * 1024 * 10))
        assertEquals(1f, scale("Gdk/UnscaledDPI" to 40 * 1024))
    }
}
