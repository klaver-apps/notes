package com.klaver.notes.presentation.view.note.document.crop

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.provider.Settings
import androidx.compose.ui.geometry.Offset
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.klaver.commons.compose.theme.AppTheme
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.PagePoint
import com.klaver.notes.shared.model.PageQuad
import com.klaver.notes.shared.model.PageSettings
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.unstickComposeUiDispatchers
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.SQLiteMode

/**
 * Images of the crop of a page (sous-étape 11, design M3 B), always dark: in the light theme of the
 * phone as in the dark one. The photo of a sheet taken in landscape, turned upright, with its frame
 * and its handles; a corner held, the loupe in the opposite corner.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class CropScreenScreenshotTest {

    companion object {
        private const val FOLDER = "CropScreenScreenshotTest"

        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }

        /**
         * The sheet on the photo (landscape, as the sensor gives it: the phone held upright), from
         * 0 to 1: its top on the left of the photo.
         */
        private val SHEET =
            listOf(
                PagePoint(0.12, 0.18),
                PagePoint(0.86, 0.14),
                PagePoint(0.89, 0.84),
                PagePoint(0.10, 0.80),
            )

        /** The frame the camera found: a little off the sheet, to be dragged. */
        private val FOUND =
            PageQuad(
                PagePoint(0.14, 0.20),
                PagePoint(0.85, 0.17),
                PagePoint(0.86, 0.80),
                PagePoint(0.16, 0.78),
            )
    }

    @Before
    fun setUp() {
        // The dispatcher of Compose left waiting by a test before (see ComposeUiDispatcherTest)
        unstickComposeUiDispatchers()
        Settings.Global.putFloat(
            ApplicationProvider.getApplicationContext<Context>().contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            0f,
        )
    }

    /** A photo of a sheet with lines on a wooden floor, in landscape. */
    private fun photo(): Bitmap {
        val width = 1200
        val height = 900
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {
            drawColor(android.graphics.Color.rgb(107, 78, 57))
            val plank = Paint().apply { color = android.graphics.Color.rgb(94, 67, 49) }
            for (line in 0 until 9) {
                drawRect(line * width / 9f, 0f, line * width / 9f + 30f, height.toFloat(), plank)
            }
            val corners = SHEET.map { (it.x * width).toFloat() to (it.y * height).toFloat() }
            val sheet =
                Path().apply {
                    moveTo(corners[0].first, corners[0].second)
                    corners.drop(1).forEach { lineTo(it.first, it.second) }
                    close()
                }
            drawPath(sheet, Paint().apply { color = android.graphics.Color.rgb(244, 241, 234) })
            val ink = Paint().apply { color = android.graphics.Color.rgb(85, 85, 92) }
            // The title, then the lines across the photo: upright once turned by a quarter
            // (the bottom of the photo is the left of the page)
            drawRect(width * 0.2f, height * 0.4f, width * 0.24f, height * 0.72f, ink)
            for (line in 0 until 16) {
                val x = width * (0.3f + line * 0.034f)
                val start = if (line % 4 == 3) 0.5f else 0.28f
                drawRect(x, height * start, x + 6f, height * 0.72f, ink)
            }
        }
        return bitmap
    }

    private fun crop(): PageCrop {
        val page =
            NotePage(
                id = "page".padEnd(32, '0'),
                original = NoteFile("photo.jpg", "", "image/jpeg"),
                processed = "page.jpg",
                settings = PageSettings(quad = FOUND, rotation = 90),
            )
        return PageCrop(page, number = 3).apply { photo = photo() }
    }

    private fun capture(name: String, crop: PageCrop = crop()) {
        captureRoboImage("$FOLDER/$name.png") {
            AppTheme(systemBars = false, dark = true) {
                PageCropScreen(
                    crop = crop,
                    title = "Crop page 3",
                    onDetect = {},
                    onCancel = {},
                    onApply = {},
                )
            }
        }
    }

    @Test fun cropLight() = capture("00_crop_light")

    @Test @Config(qualifiers = "+night") fun cropDark() = capture("01_crop_dark")

    /** A corner held at the bottom left: the loupe at the top right. */
    private fun held(name: String) {
        val crop = crop()
        crop.state.onTouchDown(Offset(150f, 1500f), cornerIndex = 3)
        crop.state.startCornerDrag(3)
        capture(name, crop)
    }

    @Test fun cornerHeldLight() = held("02_corner_held_light")

    @Test @Config(qualifiers = "+night") fun cornerHeldDark() = held("03_corner_held_dark")
}
