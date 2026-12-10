package com.klaver.notes.desktop

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Sous-étape 24b: the scale the desktop asks of the X11 applications that "scale themselves" (KDE,
 * XWayland), read from its XSETTINGS.
 */
class DesktopScaleTest {
    private fun scale(vararg settings: Pair<String, Any>, awtScale: Double = 1.0) =
        DesktopScale.fromXSettings(settings.toMap()::get, awtScale)

    @Test
    fun theScaleOfKdeIsReadFromTheUnscaledDpi() {
        // Values measured on the laptop: screen at 1.15, X11 applications scaling themselves
        assertEquals(
            1.15f,
            scale("Gdk/UnscaledDPI" to 113049, "Gdk/WindowScalingFactor" to 1),
            0.001f,
        )
        assertEquals(1.25f, scale("Gdk/UnscaledDPI" to 120 * 1024), 0.001f)
        // GTK multiplies the two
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
        // KWin scales up the X11 applications: 96 dpi
        assertEquals(1f, scale("Gdk/UnscaledDPI" to 98304, "Gdk/WindowScalingFactor" to 1))
        // No desktop setting (another desktop, no XSETTINGS)
        assertEquals(1f, scale())
        // Almost 1: rounded
        assertEquals(1f, scale("Gdk/UnscaledDPI" to 98500))
    }

    @Test
    fun whatAwtAlreadyAppliesIsNotAppliedTwice() {
        // GDK_SCALE=2: AWT already scales ×2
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
