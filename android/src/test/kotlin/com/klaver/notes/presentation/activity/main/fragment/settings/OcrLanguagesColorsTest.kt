package com.klaver.notes.presentation.activity.main.fragment.settings

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.core.view.children
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.klaver.commons.compose.theme.AppTheme
import com.klaver.commons.compose.theme.ardoise.ArdoiseTheme
import com.klaver.notes.R
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.document.ocr.OcrLanguageCatalog
import com.klaver.notes.presentation.viewmodel.main.fragment.OcrDownload
import com.klaver.notes.presentation.viewmodel.main.fragment.OcrLanguagesState
import com.klaver.notes.test.FakeAndroidKeyStore
import java.util.Locale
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

    /**
     * MA19 of 21d (design M7 A, M10 B, `.prog`, and `.ar-progress-linear` of the shared design):
     * the bar of a download is the accent on the track, without the gap nor the stop point of
     * Material 3.
     */
    @Test
    fun theBarOfADownloadIsTheAccentOnItsTrackAlone() {
        var accent = Color.Unspecified
        var track = Color.Unspecified
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val amharic = OcrLanguageCatalog.of("amh")!!
        activity.setContent {
            AppTheme(systemBars = false, dark = false) {
                accent = ArdoiseTheme.colors.accent
                track = ArdoiseTheme.colors.surfaceHigh
                OcrLanguagesScreen(
                    OcrLanguagesState(
                        loaded = true,
                        downloads =
                            mapOf(
                                "amh" to
                                    OcrDownload.Running(
                                        received = amharic.bytes * 45 / 100,
                                        total = amharic.bytes,
                                    )
                            ),
                    ),
                    remember { SnackbarHostState() },
                    {},
                    {},
                    {},
                )
            }
        }
        ShadowLooper.idleMainLooper()
        val name = ocrLanguageName("amh", Locale.getDefault())
        val label = activity.getString(R.string.ocr_language_downloading, name)
        val root =
            generateSequence(listOf<android.view.View>(activity.window.decorView)) { views ->
                    views
                        .flatMap { (it as? android.view.ViewGroup)?.children?.toList().orEmpty() }
                        .takeIf { it.isNotEmpty() }
                }
                .flatten()
                .filterIsInstance<ViewRootForTest>()
                .first()
        fun SemanticsNode.all(): List<SemanticsNode> = listOf(this) + children.flatMap { it.all() }
        val bar =
            root.semanticsOwner.unmergedRootSemanticsNode
                .all()
                .first {
                    it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) ==
                        true
                }
                .boundsInRoot
        val view = activity.window.decorView
        val shown =
            Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also {
                view.draw(Canvas(it))
            }
        fun near(pixel: Int, color: Color): Boolean {
            val argb = color.toArgb()
            return abs(android.graphics.Color.red(pixel) - android.graphics.Color.red(argb)) +
                abs(android.graphics.Color.green(pixel) - android.graphics.Color.green(argb)) +
                abs(android.graphics.Color.blue(pixel) - android.graphics.Color.blue(argb)) < 12
        }
        // Along the middle of the bar, its rounded ends left out: the accent, then the track
        val y = bar.center.y.toInt()
        val margin = (1 * activity.resources.displayMetrics.density).toInt()
        var trackSeen = false
        var accentAfterTrack = 0
        var others = 0
        for (x in bar.left.toInt() + margin until bar.right.toInt() - margin) {
            val pixel = shown.getPixel(x, y)
            when {
                near(pixel, accent) -> if (trackSeen) accentAfterTrack++
                near(pixel, track) -> trackSeen = true
                else -> others++
            }
        }
        assertEquals("pixels of the accent after the track (a stop point)", 0, accentAfterTrack)
        // The end of the bar is smoothed over a pixel or two; a gap is 4 dp
        assertTrue("pixels neither of the bar nor of its track (a gap): $others", others <= 2)
        assertTrue("the track drawn", trackSeen)
    }
}
