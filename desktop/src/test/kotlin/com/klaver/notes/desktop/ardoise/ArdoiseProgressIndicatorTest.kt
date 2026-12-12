package com.klaver.notes.desktop.ardoise

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The linear progress bar follows `.ar-progress-linear` of the design: the accent laid on its
 * track, without the gap nor the stop point at the end of the track that Material 3 draws (MP24 of
 * 21d, the same gap as MA19 of Android, corrected in Commons `d5c30fab8`).
 */
@OptIn(ExperimentalTestApi::class)
class ArdoiseProgressIndicatorTest {
    @Test
    fun theLinearBarIsTheAccentOnItsTrackAlone() {
        for (dark in listOf(false, true)) assertAccentOnTrackAlone(dark)
    }

    private fun assertAccentOnTrackAlone(dark: Boolean) = runDesktopComposeUiTest {
        var accent = Color.Unspecified
        var track = Color.Unspecified
        setContent {
            ArdoiseTheme(darkTheme = dark) {
                accent = ArdoiseTheme.colors.accent
                track = ArdoiseTheme.colors.surfaceHigh
                Box(Modifier.width(BAR_WIDTH)) {
                    ArdoiseProgressIndicator(LABEL, linear = true, progress = { PROGRESS })
                }
            }
        }
        val pixels = onNodeWithContentDescription(LABEL).captureToImage().toPixelMap()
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
        val theme = if (dark) "dark" else "light"
        assertEquals(
            "pixels of the accent after the track (a stop point), $theme theme",
            0,
            accentAfterTrack,
        )
        // The end of the bar is smoothed over a pixel or two; a gap is 4 dp
        assertTrue(
            "pixels neither of the bar nor of its track (a gap): $others, $theme theme",
            others <= 2,
        )
        assertTrue("the track drawn, $theme theme", trackSeen)
    }

    private companion object {
        const val LABEL = "Loading"
        const val PROGRESS = 0.45f
        val BAR_WIDTH = 300.dp
        /** Pixels left out at each end (the rounded ends of the track, smoothed). */
        const val END_MARGIN = 1
        /** Sum of the differences of the three channels (0 to 1) under which two colours match. */
        const val NEAR = 0.05f
    }
}
