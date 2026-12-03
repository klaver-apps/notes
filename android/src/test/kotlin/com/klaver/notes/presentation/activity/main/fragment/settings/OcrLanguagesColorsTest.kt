package com.klaver.notes.presentation.activity.main.fragment.settings

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.klaver.commons.compose.theme.AppTheme
import com.klaver.commons.compose.theme.ardoise.ArdoiseTheme
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.presentation.viewmodel.main.fragment.OcrLanguagesState
import com.klaver.notes.test.FakeAndroidKeyStore
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowLooper

/**
 * The colours of the screen "Recognition languages" against the design (21b, A20, design M7 A): the
 * icons at the end of the rows (the check of an included language, the menu of a downloaded one,
 * the download) are grey (`ink-2`), never of the accent nor white.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class OcrLanguagesColorsTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }
    }

    @Test
    fun theIconsAtTheEndOfTheRowsAreGrey() {
        var accent = Color.Unspecified
        var ink = Color.Unspecified
        var inkSecondary = Color.Unspecified
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.setContent {
            AppTheme(systemBars = false, dark = true) {
                accent = ArdoiseTheme.colors.accent
                ink = ArdoiseTheme.colors.ink
                inkSecondary = ArdoiseTheme.colors.inkSecondary
                OcrLanguagesScreen(
                    OcrLanguagesState(loaded = true, downloaded = setOf("deu")),
                    remember { SnackbarHostState() },
                    {},
                    {},
                    {},
                )
            }
        }
        ShadowLooper.idleMainLooper()
        val view = activity.window.decorView
        val shown =
            Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also {
                view.draw(Canvas(it))
            }
        fun count(color: Color, fromX: Int = 0): Int {
            val argb = color.toArgb()
            var count = 0
            for (y in 0 until shown.height) for (x in fromX until shown.width) {
                val pixel = shown.getPixel(x, y)
                val distance =
                    abs(android.graphics.Color.red(pixel) - android.graphics.Color.red(argb)) +
                        abs(
                            android.graphics.Color.green(pixel) - android.graphics.Color.green(argb)
                        ) +
                        abs(android.graphics.Color.blue(pixel) - android.graphics.Color.blue(argb))
                if (distance < 24) count++
            }
            return count
        }
        assertEquals("pixels of the accent", 0, count(accent))
        // The icons at the end of the rows: the last 72 dp of the screen
        val end = shown.width - (72 * activity.resources.displayMetrics.density).toInt()
        assertEquals("white pixels in the icons at the end of the rows", 0, count(ink, end))
        assertTrue("the icons drawn grey", count(inkSecondary, end) > 0)
    }
}
