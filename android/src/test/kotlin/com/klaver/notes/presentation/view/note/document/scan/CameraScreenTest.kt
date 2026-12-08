package com.klaver.notes.presentation.view.note.document.scan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.core.view.children
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.klaver.commons.compose.theme.AppTheme
import com.klaver.commons.compose.theme.ardoise.ArdoiseTheme
import com.klaver.notes.R
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.PageSettings
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.unstickComposeUiDispatchers
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import org.fairscan.imageprocessing.ImageSize
import org.fairscan.imageprocessing.Point
import org.fairscan.imageprocessing.Quad
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowChoreographer
import org.robolectric.shadows.ShadowLooper

/**
 * The camera of a document as the user found it on the Pixel 7 (21b, A17, A19, A20): the shade of
 * the shutter that stayed on the preview after the first photo, close, the torch and the shutter
 * beside the preview instead of on it (design M2 C), the icon of "Page detected" and the wheel of
 * the band in the colour of the accent where the design has them white.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class CameraScreenTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }
    }

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        // The dispatcher of Compose left waiting by a test before (see ComposeUiDispatcherTest)
        unstickComposeUiDispatchers()
        // The animations of the phone on (the shade of the shutter is one)
        Settings.Global.putFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        )
    }

    /** The colours of the theme of the camera, read in the composition. */
    private var accent = Color.Unspecified
    private var ink = Color.Unspecified

    private fun page(id: String, processing: Boolean = false) =
        TakenPage(
            NotePage(
                id.padEnd(32, '0'),
                original = NoteFile("$id.jpg", "", "image/jpeg"),
                processed = if (processing) null else "$id-page.jpg",
                settings = PageSettings(),
            ),
            image = null,
            processing = processing,
        )

    @Composable
    private fun Camera(
        captureState: CaptureState = CaptureState.Idle,
        analysis: LiveAnalysisState = LiveAnalysisState(),
        pages: List<TakenPage> = listOf(page("one"), page("two")),
        bandImage: ImageBitmap? = null,
        onFinish: () -> Unit = {},
        onCapture: () -> Unit = {},
        processedPage: TakenPage? = null,
        processedImage: ImageBitmap? = null,
        onProcessedPageShown: (TakenPage) -> Unit = {},
    ) {
        accent = ArdoiseTheme.colors.accent
        ink = ArdoiseTheme.colors.ink
        CameraScreen(
            title = "Bail de l’appartement",
            access = CameraAccessUi.GRANTED,
            liveAnalysis = analysis,
            captureState = captureState,
            cameraError = false,
            torch = false,
            pages = pages,
            // A light preview (a sheet of paper filling the view), tagged to find its place
            preview = { Box(it.testTag("preview").background(Color(0xFFE9E6DF))) },
            onClose = {},
            onTorch = {},
            onCapture = onCapture,
            onFocus = {},
            onImport = {},
            onFinish = onFinish,
            onAllow = {},
            onOpenSettings = {},
            bandImage = { bandImage },
            processedPage = processedPage,
            onProcessedPageShown = onProcessedPageShown,
            processedImage = {
                if (processedAskedAt == 0L) processedAskedAt = System.nanoTime()
                processedImage
            },
        )
    }

    /** When the page processed was first composed (before its wait starts), on the real clock. */
    private var processedAskedAt = 0L

    private fun compose(content: @Composable () -> Unit): ComponentActivity {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.setContent { AppTheme(systemBars = false, dark = true) { content() } }
        ShadowLooper.idleMainLooper()
        return activity
    }

    /** Lets [millis] pass, on the clock of the looper and on the real one (delays of Compose). */
    private fun pass(millis: Long) {
        Snapshot.sendApplyNotifications()
        val end = System.nanoTime() + millis * 1_000_000
        do {
            ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS)
            Thread.sleep(16)
        } while (System.nanoTime() < end)
    }

    private fun descendants(view: View): Sequence<View> =
        sequenceOf(view) +
            if (view is ViewGroup) view.children.flatMap { descendants(it) } else emptySequence()

    private fun SemanticsNode.all(): List<SemanticsNode> =
        listOf(this) + children.flatMap { it.all() }

    private fun nodes(activity: ComponentActivity): List<SemanticsNode> =
        descendants(activity.window.decorView)
            .filterIsInstance<ViewRootForTest>()
            .first()
            .semanticsOwner
            .unmergedRootSemanticsNode
            .all()

    private fun List<SemanticsNode>.tagged(tag: String) = filter {
        it.config.getOrNull(SemanticsProperties.TestTag) == tag
    }

    private fun List<SemanticsNode>.said(description: String) = first { node ->
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(description) == true
    }

    private fun List<SemanticsNode>.written(text: String) = first { node ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true
    }

    private fun drawn(activity: ComponentActivity): Bitmap {
        val view = activity.window.decorView
        return Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also {
            view.draw(Canvas(it))
        }
    }

    /** How many pixels of [bitmap] in [area] are close to [color]. */
    private fun count(bitmap: Bitmap, area: Rect, color: Color): Int {
        val argb = color.toArgb()
        var count = 0
        for (y in
            area.top.toInt().coerceAtLeast(0) until
                area.bottom.toInt().coerceAtMost(bitmap.height)) {
            for (x in
                area.left.toInt().coerceAtLeast(0) until
                    area.right.toInt().coerceAtMost(bitmap.width)) {
                val pixel = bitmap.getPixel(x, y)
                val distance =
                    abs(android.graphics.Color.red(pixel) - android.graphics.Color.red(argb)) +
                        abs(
                            android.graphics.Color.green(pixel) - android.graphics.Color.green(argb)
                        ) +
                        abs(android.graphics.Color.blue(pixel) - android.graphics.Color.blue(argb))
                if (distance < 24) count++
            }
        }
        return count
    }

    /**
     * A17: the first photo taken (the camera of the Pixel 7 gives it within the 200 ms of the
     * shade) left the preview shaded until the next one. The shade is a short flash, gone a moment
     * after the shutter whenever the photo comes.
     */
    @Test
    fun theShadeOfTheShutterGoesAwayWhenThePhotoComesQuickly() {
        var state by mutableStateOf<CaptureState>(CaptureState.Idle)
        val activity = compose { Camera(captureState = state) }
        state = CaptureState.Capturing(Bitmap.createBitmap(30, 40, Bitmap.Config.ARGB_8888))
        // The shutter pressed: the frozen preview shows, shaded
        Snapshot.sendApplyNotifications()
        ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS)
        // The photo is there before the shade would have gone
        state = CaptureState.Idle
        pass(1500)
        assertFalse(
            "the preview is still shaded after the photo",
            nodes(activity).tagged(SHUTTER_SHADE_TAG).isNotEmpty(),
        )
    }

    /** A17: the shade is a short flash, even while the photo is still being taken. */
    @Test
    fun theShadeOfTheShutterIsShort() {
        val activity = compose {
            Camera(
                captureState =
                    CaptureState.Capturing(Bitmap.createBitmap(30, 40, Bitmap.Config.ARGB_8888))
            )
        }
        pass(1000)
        assertFalse(
            "the preview is still shaded a second after the shutter",
            nodes(activity).tagged(SHUTTER_SHADE_TAG).isNotEmpty(),
        )
    }

    /**
     * A19 (design M2 C): close, the torch and the shutter are on the preview, which stays whole:
     * the width of the screen, in 3:4 (the photo is in 4:3), never stretched.
     */
    @Test
    fun closeTheTorchAndTheShutterAreOnThePreview() {
        val activity = compose { Camera() }
        val nodes = nodes(activity)
        val preview = nodes.tagged("preview").single().boundsInRoot
        val width = activity.window.decorView.width.toFloat()
        assertEquals("the preview takes the width of the screen", width, preview.width, 1f)
        assertEquals("the preview is in 3:4", preview.width * 4 / 3, preview.height, 2f)
        for (label in listOf(R.string.close_camera, R.string.torch_on, R.string.take_photo)) {
            val button = nodes.said(context.getString(label)).boundsInRoot
            assertTrue(
                "${context.getString(label)} on the preview: $button, preview $preview",
                button.left >= preview.left - 0.5f &&
                    button.right <= preview.right + 0.5f &&
                    button.top >= preview.top - 0.5f &&
                    button.bottom <= preview.bottom + 0.5f,
            )
        }
        // The band and "Finish" stay under the preview, on the dark of the camera: readable on a
        // light page
        val finish = nodes.written(context.getString(R.string.scan_finish_count, 2)).boundsInRoot
        assertTrue("Finish under the preview: $finish, $preview", finish.top >= preview.bottom)
    }

    /**
     * A19: the title of the document, white over the preview, stays readable on a light page: a
     * dark shadow under its letters, as the design (`text-shadow` of `.camtop .tt`).
     */
    @Test
    fun theTitleIsReadableOnALightPreview() {
        val activity = compose { Camera() }
        val title = nodes(activity).written("Bail de l’appartement").boundsInRoot
        val shown = drawn(activity)
        var dark = 0
        for (y in title.top.toInt() until title.bottom.toInt()) {
            for (x in title.left.toInt() until title.right.toInt()) {
                val pixel = shown.getPixel(x, y)
                if (android.graphics.Color.red(pixel) < 150) dark++
            }
        }
        assertTrue("no shadow under the title on a light preview", dark > 0)
    }

    /** A20 (design M2 C): the icon of "Page detected" is white, as its text, not of the accent. */
    @Test
    fun theIconOfPageDetectedIsWhite() {
        // A small sheet at the top of the preview: its frame (of the accent) far from the message
        val sheet =
            Quad(Point(100.0, 20.0), Point(200.0, 20.0), Point(200.0, 80.0), Point(100.0, 80.0))
        val activity = compose { Camera(analysis = LiveAnalysisState(ImageSize(300, 400), sheet)) }
        pass(500)
        val text = nodes(activity).written(context.getString(R.string.page_detected)).boundsInRoot
        val density = activity.resources.displayMetrics.density
        // The icon, left of the text in the same pill
        val icon = Rect(text.left - 28 * density, text.top, text.left, text.bottom)
        val shown = drawn(activity)
        assertEquals("pixels of the accent in the icon", 0, count(shown, icon, accent))
        assertTrue("the icon is drawn white", count(shown, icon, ink) > 0)
    }

    /** A20 (design M2 C): the wheel of a page processed in the band is white, not of the accent. */
    @Test
    fun theWheelOfTheBandIsWhite() {
        // The wheel stands still (it would turn for ever)
        Settings.Global.putFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            0f,
        )
        try {
            val activity = compose { Camera(pages = listOf(page("one", processing = true))) }
            val nodes = nodes(activity)
            val preview = nodes.tagged("preview").single().boundsInRoot
            val finish =
                nodes.written(context.getString(R.string.scan_finish_count, 1)).boundsInRoot
            val shown = drawn(activity)
            // The band: between the preview and the button "Finish" (its text, less its margin)
            val density = activity.resources.displayMetrics.density
            val band = Rect(0f, preview.bottom, shown.width.toFloat(), finish.top - 16 * density)
            assertEquals("pixels of the accent in the band", 0, count(shown, band, accent))
            assertTrue("the wheel is drawn white", count(shown, band, ink) > 0)
        } finally {
            Settings.Global.putFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            )
        }
    }

    /** The animations of the phone off: the wheels stand still, [block] run, then on again. */
    private fun stillWheels(block: () -> Unit) {
        Settings.Global.putFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            0f,
        )
        try {
            block()
        } finally {
            Settings.Global.putFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            )
        }
    }

    /**
     * MA3 of 21d (design M2 C, `.ov{background:#0000008c}`): a page processed in the band is under
     * a shade of 55 % (it was 45 %).
     */
    @Test
    fun theShadeOfAPageProcessedInTheBandIsThatOfTheDesign() = stillWheels {
        val white =
            Bitmap.createBitmap(60, 84, Bitmap.Config.ARGB_8888).apply {
                eraseColor(android.graphics.Color.WHITE)
            }
        val activity = compose {
            Camera(
                pages = listOf(page("one", processing = true)),
                bandImage = white.asImageBitmap(),
            )
        }
        val preview = nodes(activity).tagged("preview").single().boundsInRoot
        val density = activity.resources.displayMetrics.density
        val shown = drawn(activity)
        // In the tile of the page (12 dp from the side, 8 dp under the preview), off its wheel
        val pixel = shown.getPixel((22 * density).toInt(), (preview.bottom + 16 * density).toInt())
        val expected = (255 * (1 - 0x8c / 255f)).toInt()
        assertEquals(
            "the white page under the shade",
            expected.toFloat(),
            android.graphics.Color.red(pixel).toFloat(),
            4f,
        )
    }

    /**
     * MA5 of 21d (design M2 C, `.sheet.det::after{box-shadow:0 0 0 2000px #0000002e}`): around a
     * page detected the preview is shaded, the page stands out.
     */
    @Test
    fun aPageDetectedStandsOutOfAShade() {
        val sheet =
            Quad(Point(100.0, 100.0), Point(200.0, 100.0), Point(200.0, 250.0), Point(100.0, 250.0))
        val activity = compose { Camera(analysis = LiveAnalysisState(ImageSize(300, 400), sheet)) }
        pass(500)
        // Frames enough for the frame of the page to be drawn, however slow the machine
        repeat(30) { ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS) }
        val preview = nodes(activity).tagged("preview").single().boundsInRoot
        val density = activity.resources.displayMetrics.density
        val shown = drawn(activity)
        // Left of the page, at its middle height: the preview under the shade
        val outside =
            shown.getPixel(
                (preview.left + 8 * density).toInt(),
                (preview.top + preview.height * 175 / 400).toInt(),
            )
        val expected = (0xE9 * (1 - 0x2e / 255f)).toInt()
        assertEquals(
            "the preview around the page",
            expected.toFloat(),
            android.graphics.Color.red(outside).toFloat(),
            4f,
        )
        // In the page: the preview as it is (under the light tint of the frame)
        val inside =
            shown.getPixel(
                (preview.left + preview.width / 2).toInt(),
                (preview.top + preview.height * 175 / 400).toInt(),
            )
        assertTrue(
            "the page is not shaded: ${android.graphics.Color.red(inside)}",
            android.graphics.Color.red(inside) > 0xE9 - 30,
        )
    }

    /**
     * A34 of 21b (the user: "Finish" and the gallery a bit bigger; before, MA7 of 21d: a small
     * button, `control-sm`): "Finish · N" is a medium button of Ardoise (`control-md`, 40 dp).
     */
    @Test
    fun finishIsAMediumButton() {
        val activity = compose { Camera() }
        val finish = nodes(activity).written(context.getString(R.string.scan_finish_count, 2))
        val text = finish.boundsInRoot
        val density = activity.resources.displayMetrics.density
        val shown = drawn(activity)
        // Above and under the text, in its middle: the rows of the accent
        val x = text.center.x.toInt()
        val accentArgb = accent.toArgb()
        fun isAccent(y: Int): Boolean {
            val pixel = shown.getPixel(x, y)
            return abs(android.graphics.Color.red(pixel) - android.graphics.Color.red(accentArgb)) +
                abs(
                    android.graphics.Color.green(pixel) - android.graphics.Color.green(accentArgb)
                ) +
                abs(android.graphics.Color.blue(pixel) - android.graphics.Color.blue(accentArgb)) <
                24
        }
        var top = text.top.toInt()
        while (top > 0 && isAccent(top - 1)) top--
        var bottom = text.bottom.toInt() - 1
        while (bottom < shown.height - 1 && isAccent(bottom + 1)) bottom++
        assertEquals("the height of Finish in dp", 40f, (bottom - top + 1) / density, 1.5f)
    }

    /**
     * A34 of 21b: the import from the gallery is a round button of the size of a FAB of Ardoise (56
     * dp, `ArdoiseSizes.fab`), not of the other round buttons over the preview (48 dp).
     */
    @Test
    fun theGalleryButtonIsBig() {
        val activity = compose { Camera() }
        val gallery = nodes(activity).said(context.getString(R.string.import_images)).boundsInRoot
        val density = activity.resources.displayMetrics.density
        assertEquals("the width of the gallery button in dp", 56f, gallery.width / density, 0.5f)
        assertEquals("the height of the gallery button in dp", 56f, gallery.height / density, 0.5f)
    }

    /** The node that can be clicked holding the text [text] (a button and its words). */
    private fun List<SemanticsNode>.button(text: String) = first { node ->
        node.config.contains(SemanticsActions.OnClick) &&
            node.all().any { child ->
                child.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true
            }
    }

    /**
     * A5 of 21e (10.3, choice of the user): "Finish" is greyed while no page is taken (it closed
     * the camera); close stays to leave it.
     */
    @Test
    fun finishIsGreyedWithoutAPage() {
        var finished = 0
        val activity = compose { Camera(pages = emptyList(), onFinish = { finished++ }) }
        val nodes = nodes(activity)
        val finish = nodes.button(context.getString(R.string.scan_finish))
        assertTrue(
            "Finish can be pressed without a page",
            finish.config.contains(SemanticsProperties.Disabled),
        )
        val close = nodes.said(context.getString(R.string.close_camera))
        assertFalse("close is greyed", close.config.contains(SemanticsProperties.Disabled))
        // With a page, "Finish · 1" can be pressed
        val withAPage = compose { Camera(pages = listOf(page("one")), onFinish = { finished++ }) }
        val finishOne = nodes(withAPage).button(context.getString(R.string.scan_finish_count, 1))
        assertFalse(finishOne.config.contains(SemanticsProperties.Disabled))
    }

    /**
     * A4 of 21e (10.2, the user: "a short big thumbnail"): the page just processed is shown big
     * over the preview a moment (1.5 s since A2 of 21f), then goes; the shutter takes the next
     * photo meanwhile.
     */
    @Test
    fun aPageProcessedIsShownBigOneAndAHalfSecondsWhileTheShutterStaysReady() {
        // The animations by the clock of the looper, 16 ms a frame, never faster than the real
        // clock
        // ([pass]): else Robolectric goes through them at once
        ShadowChoreographer.setPaused(true)
        try {
            var photos = 0
            var shown = 0
            val activity = compose {
                Camera(
                    onCapture = { photos++ },
                    processedPage = page("one"),
                    processedImage = sheet,
                    onProcessedPageShown = { shown++ },
                )
            }
            val start = processedAskedAt
            pass(500)
            val nodes = nodes(activity)
            val preview = nodes.tagged("preview").single().boundsInRoot
            val big = nodes.tagged(PROCESSED_PAGE_TAG).single().boundsInRoot
            assertTrue(
                "the page is big, over the preview: $big, preview $preview",
                big.height > preview.height / 2 &&
                    big.top >= preview.top &&
                    big.bottom <= preview.bottom,
            )
            // The shutter is there and takes a photo
            val shutter = nodes.said(context.getString(R.string.take_photo))
            assertFalse(shutter.config.contains(SemanticsProperties.Disabled))
            shutter.config[SemanticsActions.OnClick].action!!.invoke()
            assertEquals(1, photos)
            // 1.5 s since A2 of 21f (a second before), its 300 ms coming in included, then 350 ms
            // going into the band: 1.85 s at least (the load of the machine only makes it longer)
            while (shown == 0 && System.nanoTime() - start < 6_000_000_000) pass(16)
            val millis = (System.nanoTime() - start) / 1_000_000
            assertEquals("still shown after 6 s", 1, shown)
            assertTrue("gone after $millis ms", millis >= 1800)
        } finally {
            ShadowChoreographer.setPaused(false)
        }
    }

    /** A white sheet of paper, the image of a page processed. */
    private val sheet: ImageBitmap
        get() =
            Bitmap.createBitmap(210, 297, Bitmap.Config.ARGB_8888)
                .apply { eraseColor(android.graphics.Color.WHITE) }
                .asImageBitmap()

    /** The middle of the page processed shown big: 20 × 20 pixels. */
    private fun middleOfThePage(activity: ComponentActivity): Rect {
        val big = nodes(activity).tagged(PROCESSED_PAGE_TAG).single().boundsInRoot
        return Rect(big.center.x - 10, big.center.y - 10, big.center.x + 10, big.center.y + 10)
    }

    /**
     * A2 of 21f: "passer à 1.5 s et mettre une animation + assombrir la caméra pour faire ressortir
     * le scan". The page comes in (it grows and appears) instead of being there at once. Its 1.5 s:
     * [aPageProcessedIsShownBigOneAndAHalfSecondsWhileTheShutterStaysReady].
     */
    @Test
    fun aPageProcessedComesIn() {
        // The frames of the choreographer only as the clock is moved on (else it goes through the
        // whole animation at once)
        ShadowChoreographer.setPaused(true)
        try {
            var processed by mutableStateOf<TakenPage?>(null)
            val activity = compose { Camera(processedPage = processed, processedImage = sheet) }
            processed = page("one")
            Snapshot.sendApplyNotifications()
            // A few frames: the page there, coming in
            repeat(3) { ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS) }
            assertTrue(
                "no animation: the page is there at once",
                count(drawn(activity), middleOfThePage(activity), Color.White) < 400,
            )
            // Then in
            repeat(30) { ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS) }
            assertEquals(400, count(drawn(activity), middleOfThePage(activity), Color.White))
        } finally {
            ShadowChoreographer.setPaused(false)
        }
    }

    /**
     * A2 of 21f: the preview darkens around the page processed shown big, to make it stand out; the
     * shutter, over the shade, stays ready.
     */
    @Test
    fun thePreviewIsDarkenedAroundAPageProcessedWhileTheShutterStaysReady() {
        // The page in at once
        Settings.Global.putFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            0f,
        )
        var photos = 0
        val activity = compose {
            Camera(
                onCapture = { photos++ },
                processedPage = page("one"),
                processedImage = sheet,
            )
        }
        val nodes = nodes(activity)
        val preview = nodes.tagged("preview").single().boundsInRoot
        val shown = drawn(activity)
        assertEquals(
            "the page is not there",
            400,
            count(shown, middleOfThePage(activity), Color.White),
        )
        // The preview around the page: a strip along its left edge, beside the page
        val strip =
            Rect(preview.left + 2, preview.center.y - 20, preview.left + 12, preview.center.y + 20)
        assertEquals(
            "the preview is not darkened around the page",
            0,
            count(shown, strip, Color(0xFFE9E6DF)),
        )
        // The shutter is there and takes a photo
        val shutter = nodes.said(context.getString(R.string.take_photo))
        assertFalse(shutter.config.contains(SemanticsProperties.Disabled))
        shutter.config[SemanticsActions.OnClick].action!!.invoke()
        assertEquals(1, photos)
    }
}
