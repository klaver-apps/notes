package com.klaver.notes.presentation.view.note.document.scan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.RoborazziComposeCaptureOption
import com.github.takahirom.roborazzi.RoborazziComposeOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.klaver.commons.compose.theme.AppTheme
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.PageSettings
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.unstickComposeUiDispatchers
import java.util.concurrent.TimeUnit
import org.fairscan.imageprocessing.ImageSize
import org.fairscan.imageprocessing.Point
import org.fairscan.imageprocessing.Quad
import org.junit.Assert.fail
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowLooper

/**
 * Images of the camera of a document (sous-étape 10, design M2 C and M11), always dark: in the
 * light theme of the phone as in the dark one. A page detected on a picture standing for the
 * preview, three pages taken (the last one processed now); the first photo to take, the torch on;
 * the access refused, once and for good.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
@OptIn(ExperimentalRoborazziApi::class)
class CameraScreenScreenshotTest {

    companion object {
        private const val FOLDER = "CameraScreenScreenshotTest"

        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }

        /** The sheet on the picture of the preview, from 0 to 1. */
        private val SHEET =
            listOf(Point(0.2, 0.13), Point(0.78, 0.17), Point(0.82, 0.86), Point(0.16, 0.83))

        private val ANALYSIS_SIZE = ImageSize(300, 400)

        /** Frames of 16 ms at most for the frame of the page to be drawn. */
        private const val MAX_FRAMES = 60

        private val DETECTED =
            LiveAnalysisState(
                ANALYSIS_SIZE,
                SHEET.map { Point(it.x * 300, it.y * 400) }
                    .let { Quad(it[0], it[1], it[2], it[3]) },
            )
    }

    @Before
    fun setUp() {
        // The dispatcher of Compose left waiting by a test before (see ComposeUiDispatcherTest)
        unstickComposeUiDispatchers()
        // The wheel of the page being processed stands still (it would turn for ever)
        Settings.Global.putFloat(
            ApplicationProvider.getApplicationContext<Context>().contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            0f,
        )
    }

    /** The view of the screen captured, and where the preview is in it. */
    private var shownIn: android.view.View? = null
    private var previewBounds: androidx.compose.ui.geometry.Rect? = null

    /**
     * Whether the frame of the page is drawn on the preview: a point of the wooden floor, left of
     * the sheet, is under the shade around the page (design M2 C, MA5 of 21d).
     */
    private fun frameDrawn(): Boolean {
        val view = shownIn ?: return false
        val preview = previewBounds ?: return false
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val pixel =
            bitmap.getPixel(
                (preview.left + preview.width * 0.05f).toInt(),
                (preview.top + preview.height * 0.47f).toInt(),
            )
        // The plank there (0xFF5E4331) under the shade of 18 %: 0xFF4D3728
        return android.graphics.Color.red(pixel) < (0x5E + 0x4D) / 2
    }

    /**
     * A21 of 21b: the frame of the page is drawn by an effect of `AnalysisOverlay`, after the first
     * composition. Frames of the clock of the looper (the clock of Compose under Robolectric, no
     * real time) until it is drawn, before the capture: never an image without it.
     */
    private fun untilTheFrameIsDrawn() {
        repeat(MAX_FRAMES + 1) { frame ->
            if (frameDrawn()) return
            if (frame < MAX_FRAMES) {
                Snapshot.sendApplyNotifications()
                ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS)
            }
        }
        fail("The frame of the page is not drawn after $MAX_FRAMES frames")
    }

    /** A sheet with lines on a wooden floor, as the camera would show it. */
    @Composable
    private fun FakePreview(modifier: Modifier) {
        Canvas(modifier) {
            drawRect(Color(0xFF6B4E39))
            for (plank in 0 until 9) {
                drawRect(
                    Color(if (plank % 2 == 0) 0xFF5E4331 else 0xFF735540),
                    topLeft = Offset(0f, size.height * plank / 9f),
                    size = androidx.compose.ui.geometry.Size(size.width, size.height / 18f),
                )
            }
            val corners = SHEET.map {
                Offset(it.x.toFloat() * size.width, it.y.toFloat() * size.height)
            }
            val sheet =
                Path().apply {
                    moveTo(corners[0].x, corners[0].y)
                    corners.drop(1).forEach { lineTo(it.x, it.y) }
                    close()
                }
            drawPath(sheet, Color(0xFFF4F1EA))
            for (line in 0 until 14) {
                val t = 0.12f + line * 0.055f
                val left = lerp(corners[0], corners[3], t)
                val right = lerp(corners[1], corners[2], t)
                drawLine(
                    Color(0xFF55555C),
                    lerp(left, right, 0.1f),
                    lerp(left, right, if (line % 4 == 3) 0.55f else 0.9f),
                    strokeWidth = 4f,
                )
            }
        }
    }

    private fun lerp(a: Offset, b: Offset, t: Float) =
        Offset(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)

    /** A page of paper, small for the band, [scale] times bigger shown alone. */
    private fun paper(lines: Int, scale: Int = 1): ImageBitmap {
        val bitmap = Bitmap.createBitmap(84 * scale, 119 * scale, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {
            scale(scale.toFloat(), scale.toFloat())
            drawColor(android.graphics.Color.rgb(250, 249, 245))
            val paint = Paint().apply { color = android.graphics.Color.rgb(70, 70, 78) }
            drawRect(8f, 10f, 52f, 15f, paint)
            for (line in 0 until lines) {
                val top = 24f + line * 7f
                drawRect(8f, top, if (line % 4 == 3) 44f else 76f, top + 2f, paint)
            }
        }
        return bitmap.asImageBitmap()
    }

    private fun taken(id: String, processing: Boolean = false) =
        TakenPage(
            NotePage(
                id.padEnd(32, '0'),
                original = NoteFile("$id.jpg", "", "image/jpeg"),
                processed = if (processing) null else "$id-page.jpg",
                settings = PageSettings(rotation = 90),
            ),
            image = null,
            processing = processing,
        )

    private fun capture(
        name: String,
        access: CameraAccessUi = CameraAccessUi.GRANTED,
        analysis: LiveAnalysisState = DETECTED,
        torch: Boolean = false,
        pages: List<TakenPage> =
            listOf(taken("one"), taken("two"), taken("three", processing = true)),
        processedPage: TakenPage? = null,
    ) {
        val images =
            pages.mapIndexed { index, page -> page.page.id to paper(10 + index * 3) }.toMap()
        val frameShown = access == CameraAccessUi.GRANTED && analysis.stableQuad != null
        val big = paper(18, scale = 6)
        val options = RoborazziComposeOptions {
            addOption(
                object : RoborazziComposeCaptureOption {
                    override fun beforeCapture() {
                        if (frameShown) untilTheFrameIsDrawn()
                    }

                    override fun afterCapture() = Unit
                }
            )
        }
        captureRoboImage("$FOLDER/$name.png", roborazziComposeOptions = options) {
            shownIn = LocalView.current
            AppTheme(systemBars = false, dark = true) {
                CameraScreen(
                    title = "Bail de l’appartement",
                    access = access,
                    liveAnalysis = analysis,
                    captureState = CaptureState.Idle,
                    cameraError = false,
                    torch = torch,
                    pages = pages,
                    preview = {
                        FakePreview(
                            it.fillMaxSize().onGloballyPositioned { coordinates ->
                                previewBounds = coordinates.boundsInRoot()
                            }
                        )
                    },
                    onClose = {},
                    onTorch = {},
                    onCapture = {},
                    onFocus = {},
                    onImport = {},
                    onFinish = {},
                    onAllow = {},
                    onOpenSettings = {},
                    bandImage = { images[it.page.id] },
                    processedPage = processedPage,
                    processedImage = { big },
                )
            }
        }
    }

    @Test fun detectedLight() = capture("00_detected_light")

    @Test @Config(qualifiers = "+night") fun detectedDark() = capture("01_detected_dark")

    private fun firstPhoto(name: String) =
        capture(
            name,
            analysis = LiveAnalysisState(ANALYSIS_SIZE, null),
            torch = true,
            pages = emptyList(),
        )

    @Test fun firstPhotoTorchLight() = firstPhoto("02_first_photo_torch_light")

    @Test
    @Config(qualifiers = "+night")
    fun firstPhotoTorchDark() = firstPhoto("03_first_photo_torch_dark")

    @Test fun refusedLight() = capture("04_refused_light", access = CameraAccessUi.REFUSED)

    @Test
    @Config(qualifiers = "+night")
    fun refusedDark() = capture("05_refused_dark", access = CameraAccessUi.REFUSED)

    @Test
    fun refusedForGoodLight() =
        capture("06_refused_for_good_light", access = CameraAccessUi.REFUSED_FOR_GOOD)

    @Test
    @Config(qualifiers = "+night")
    fun refusedForGoodDark() =
        capture("07_refused_for_good_dark", access = CameraAccessUi.REFUSED_FOR_GOOD)

    /**
     * A4 of 21e (10.2): the page just processed, big over the preview a moment, before it goes into
     * the band (the last one of the band).
     */
    private fun processedPage(name: String) =
        capture(
            name,
            analysis = LiveAnalysisState(ANALYSIS_SIZE, null),
            pages = listOf(taken("one"), taken("two")),
            processedPage = taken("two"),
        )

    @Test fun processedPageLight() = processedPage("08_processed_page_light")

    @Test
    @Config(qualifiers = "+night")
    fun processedPageDark() = processedPage("09_processed_page_dark")
}
