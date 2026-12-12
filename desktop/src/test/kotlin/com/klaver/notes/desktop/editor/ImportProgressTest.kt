package com.klaver.notes.desktop.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.klaver.notes.desktop.ardoise.ArdoiseTheme
import io.github.takahirom.roborazzi.captureRoboImage
import java.util.Locale
import kotlin.math.abs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The bar "Adding files" of the attachments of a note (A10 of the final review of
 * `archive/document-scanning`): the linear progress bar of the design (the accent on its track,
 * without the gap nor the stop point of Material 3), its text from the resources of the app. Image:
 * `desktop/src/screenshots/ImportProgress_*`.
 */
@OptIn(ExperimentalTestApi::class)
class ImportProgressTest {
    private lateinit var defaultLocale: Locale

    @Before
    fun setUp() {
        defaultLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
    }

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
    }

    @Test
    fun theBarIsTheOneOfArdoiseAndItsTextComesFromTheResources() {
        for (dark in listOf(false, true)) check(dark)
    }

    private fun check(dark: Boolean) = runDesktopComposeUiTest {
        var accent = Color.Unspecified
        var track = Color.Unspecified
        mainClock.autoAdvance = false
        setContent {
            ArdoiseTheme(darkTheme = dark) {
                accent = ArdoiseTheme.colors.accent
                track = ArdoiseTheme.colors.surfaceHigh
                Box(
                    Modifier.testTag(TAG).width(BAR_WIDTH).background(ArdoiseTheme.colors.surface)
                ) {
                    ImportProgress(2 to 5, ArdoiseTheme.colors.ink)
                }
            }
        }
        // Shown once it lasts
        mainClock.advanceTimeBy(1_000)
        val theme = if (dark) "dark" else "light"
        onNodeWithText("Ajout des fichiers · 2/5").assertIsDisplayed()
        val pixels =
            onNodeWithContentDescription("Ajout des fichiers").captureToImage().toPixelMap()
        fun Color.near(other: Color) =
            abs(red - other.red) + abs(green - other.green) + abs(blue - other.blue) < NEAR
        // Along the middle of the bar, its rounded ends left out: the accent, then the track
        val y = pixels.height / 2
        var trackSeen = false
        var accentAfterTrack = 0
        var others = 0
        for (x in END_MARGIN until pixels.width - END_MARGIN) {
            val pixel = pixels[x, y]
            when {
                pixel.near(accent) -> if (trackSeen) accentAfterTrack++
                pixel.near(track) -> trackSeen = true
                else -> others++
            }
        }
        assertEquals(
            "pixels of the accent after the track (a stop point), $theme",
            0,
            accentAfterTrack,
        )
        assertTrue(
            "pixels neither of the bar nor of its track (a gap): $others, $theme",
            others <= 2,
        )
        assertTrue("the track drawn, $theme", trackSeen)
        onNodeWithTag(TAG).captureRoboImage("ImportProgress_$theme.png")
    }

    private companion object {
        const val TAG = "import-progress"
        val BAR_WIDTH = 360.dp
        const val END_MARGIN = 1
        const val NEAR = 0.05f
    }
}
