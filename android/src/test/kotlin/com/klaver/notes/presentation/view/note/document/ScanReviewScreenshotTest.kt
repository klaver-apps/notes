package com.klaver.notes.presentation.view.note.document

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.provider.Settings
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.klaver.commons.compose.theme.AppTheme
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.PageColorMode
import com.klaver.notes.shared.model.PageSettings
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.unstickComposeUiDispatchers
import java.io.File
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.SQLiteMode

/**
 * Images of the review of the pages at the end of a scan (sous-étape 11, design M4 A), in light and
 * in dark: the second page of three chosen, the third one still processed; the choice of the colour
 * mode open on a page in gray.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class ScanReviewScreenshotTest {

    companion object {
        private const val FOLDER = "ScanReviewScreenshotTest"

        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }
    }

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private val folder: File
        get() = File(context.cacheDir, "review-images").apply { mkdirs() }

    @Before
    fun setUp() {
        // The dispatcher of Compose left waiting by a test before (see ComposeUiDispatcherTest)
        unstickComposeUiDispatchers()
        // The wheel of the page being processed stands still (it would turn for ever)
        Settings.Global.putFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            0f,
        )
    }

    /** A page of paper: a title at its top, then lines of text. */
    private fun paper(name: String, lines: Int): File {
        val bitmap = Bitmap.createBitmap(420, 594, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {
            drawColor(android.graphics.Color.rgb(250, 249, 245))
            val paint = Paint().apply { color = android.graphics.Color.rgb(70, 70, 78) }
            drawRect(36f, 40f, 260f, 64f, paint)
            for (line in 0 until lines) {
                val top = 100f + line * 28f
                drawRect(36f, top, if (line % 4 == 3) 220f else 384f, top + 9f, paint)
            }
        }
        return File(folder, name).also { file ->
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun page(id: String, lines: Int, mode: PageColorMode? = null) =
        NotePage(
            id = id.padEnd(32, '0'),
            original = NoteFile("$id.jpg", "", "image/jpeg"),
            processed = paper("$id.png", lines).name,
            settings = PageSettings(rotation = 90, colorMode = mode),
        )

    private val actions =
        object : PageViewerActions {
            override fun close() = Unit

            override fun share(page: NotePage) = Unit

            override fun rotate(page: NotePage, clockwise: Boolean) = Unit

            override fun crop(page: NotePage) = Unit

            override fun setColorMode(page: NotePage, mode: PageColorMode?) = Unit

            override fun delete(page: NotePage) = Unit

            override fun copy(text: String) = Unit
        }

    /** An imported PDF of two pages, drawn as a page of paper. */
    private val pdf =
        NotePage(
            id = "pdf".padEnd(32, '0'),
            kind = NotePageKind.PDF,
            original = NoteFile("a.pdf", "a.pdf", "application/pdf"),
            pageCount = 2,
        )

    private fun capture(name: String, colorModes: Boolean = false, withPdf: Boolean = false) {
        val pages =
            (if (withPdf) listOf(pdf) else emptyList()) +
                listOf(
                    page("one", 16),
                    page("two", 12, PageColorMode.GRAYSCALE),
                    page("three", 9),
                )
        captureRoboImage("$FOLDER/$name.png") {
            // The images of the pages are read at once (no other thread to wait for)
            CompositionLocalProvider(LocalInspectionMode provides true) {
                AppTheme(systemBars = false) {
                    ScanReview(
                        title = "Bail de l’appartement",
                        pages = pages,
                        startPageId = pages[pages.size - 2].id,
                        work = mapOf(pages.last().id to PageWork.PROCESSING),
                        images =
                            object : PageImages {
                                override fun image(page: NotePage) =
                                    page.processed?.let { File(folder, it) }

                                override fun pdfPage(page: NotePage, index: Int, maxSide: Int) =
                                    paper("pdf-$index.png", 6).let { file ->
                                        android.graphics.BitmapFactory.decodeFile(file.path)
                                            .asImageBitmap()
                                    }
                            },
                        actions = actions,
                        onMove = { _, _ -> },
                        onAdd = {},
                        onScanAgain = {},
                        onDone = {},
                        colorModesShown = colorModes,
                    )
                }
            }
        }
    }

    @Test fun reviewLight() = capture("00_review_light")

    @Test @Config(qualifiers = "+night") fun reviewDark() = capture("01_review_dark")

    /** A13 of 21b: the small badge "PDF" in the corner of the tile of an imported PDF. */
    @Test fun reviewWithAPdfLight() = capture("04_review_pdf_light", withPdf = true)

    @Test
    @Config(qualifiers = "+night")
    fun reviewWithAPdfDark() = capture("05_review_pdf_dark", withPdf = true)

    @Test fun colorModesLight() = capture("02_color_modes_light", colorModes = true)

    @Test
    @Config(qualifiers = "+night")
    fun colorModesDark() = capture("03_color_modes_dark", colorModes = true)
}
