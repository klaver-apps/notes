package com.klaver.notes.presentation.view.note.document

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.klaver.commons.compose.theme.AppTheme
import com.klaver.commons.compose.theme.ardoise.ArdoiseTheme
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.document.ocr.TextReading
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.PageSettings
import com.klaver.notes.shared.model.PageTextRef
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
 * Images of the band of the pages while their text is read (sous-étape 12, design M10 B), in light
 * and in dark: "1 · text to read again", "2 · reading the text", "3 · processing…" under the pages,
 * then "Text: 1 page of 3", "Cancel" and the bar under the band.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class TextReadingScreenshotTest {

    companion object {
        private const val FOLDER = "TextReadingScreenshotTest"

        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }
    }

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private val folder: File
        get() = File(context.cacheDir, "reading-images").apply { mkdirs() }

    @Before
    fun setUp() {
        // The dispatcher of Compose left waiting by a test before (see ComposeUiDispatcherTest)
        unstickComposeUiDispatchers()
        // The wheels stand still (they would turn for ever)
        Settings.Global.putFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            0f,
        )
    }

    /** A page of paper: a title at its top, then lines of text. */
    private fun paper(name: String, lines: Int): String {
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
        File(folder, name).outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        return name
    }

    private fun capture(name: String) {
        val cropped = paper("invoice1-cropped.png", 14)
        val pages =
            listOf(
                // Worked again on the computer: its text is to read again (D25)
                NotePage(
                    id = "invoice1".padEnd(32, '0'),
                    original = NoteFile("invoice1.jpg", "", "image/jpeg"),
                    processed = cropped,
                    text = PageTextRef("invoice1.json", source = "invoice1.png"),
                ),
                NotePage(
                    id = "invoice2".padEnd(32, '0'),
                    original = NoteFile("invoice2.jpg", "", "image/jpeg"),
                    processed = paper("invoice2.png", 16),
                    settings = PageSettings(),
                ),
                NotePage(
                    id = "letter".padEnd(32, '0'),
                    original = NoteFile(paper("letter.png", 9), "", "image/png"),
                    settings = PageSettings(),
                ),
            )
        captureRoboImage("$FOLDER/$name.png") {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                AppTheme(systemBars = false) {
                    Box(Modifier.background(ArdoiseTheme.colors.bg)) {
                        DocumentPagesHeader(
                            pages = pages,
                            work =
                                mapOf(
                                    pages[1].id to PageWork.READING,
                                    pages[2].id to PageWork.PROCESSING,
                                ),
                            images = { page ->
                                (page.processed ?: page.original?.localName)?.let {
                                    File(folder, it)
                                }
                            },
                            ink = documentInk(null),
                            onOpen = {},
                            onMove = { _, _ -> },
                            onAddPages = {},
                            onScan = {},
                            onImport = {},
                            reading = TextReading(done = 1, total = 3),
                        )
                    }
                }
            }
        }
    }

    @Test fun readingLight() = capture("00_reading_light")

    @Test @Config(qualifiers = "+night") fun readingDark() = capture("01_reading_dark")
}
