package com.klaver.notes.presentation.activity.note

import android.app.Application
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.matcher.ViewMatchers.isRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.bumptech.glide.Glide
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.klaver.notes.R
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.imports.google.GoogleKeepImporterTest.Companion.createBaseNote
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.view.misc.ImageDotsView
import com.klaver.notes.presentation.view.note.document.pageCountBadgeColor
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.context
import com.klaver.notes.test.database
import com.klaver.notes.utils.getCurrentImagesDirectory
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowLooper

/**
 * G2 of 21g (the user: "dans une note avec plusieurs images, quand le curseur n'est pas sur l'image
 * on n'a aucune indication sur le fait qu'il y ait plusieurs images"): under the images of a note,
 * a dot per image, the one shown in the accent color, and "2 / 5" in a corner of the image, in the
 * badge of the number of pages of a document. A single image has neither.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    manifest = Config.NONE,
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class NoteImagesIndicatorTest {

    companion object {
        private const val FOLDER = "NoteImagesIndicatorTest"

        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }
    }

    /** The application the editor reads its images with (see DocumentsTabTest). */
    private val appContext: ContextWrapper
        get() = GlobalContext.getOrNull()?.getOrNull<Application>() ?: context

    private val images
        get() = appContext.getCurrentImagesDirectory()

    @Before
    fun setUp() {
        Glide.tearDown()
    }

    @After
    fun tearDown() {
        Glide.tearDown()
        runBlocking(Dispatchers.IO) { database.clearAllTables() }
        images.listFiles()?.forEach { it.delete() }
    }

    /** A photo: a sky over a field, each its own color. */
    private fun image(name: String, sky: Int): FileAttachment {
        val bitmap = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {
            drawColor(sky)
            drawRect(0f, 200f, 400f, 300f, Paint().apply { color = Color.rgb(70, 120, 60) })
        }
        File(images, name).outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        return FileAttachment(name, name, "image/png")
    }

    private fun insert(count: Int): Long {
        val skies =
            listOf(Color.rgb(120, 170, 220), Color.rgb(230, 170, 120), Color.rgb(170, 140, 210))
        val attachments = (0 until count).map { image("photo-$it.png", skies[it % skies.size]) }
        return runBlocking(Dispatchers.IO) {
            database
                .getBaseNoteDao()
                .insert(
                    createBaseNote(
                        type = Type.NOTE,
                        title = "Vacances",
                        body = "Photos du séjour",
                        images = attachments,
                    )
                )
        }
    }

    private fun open(id: Long): ActivityScenario<EditNoteActivity> =
        ActivityScenario.launch<EditNoteActivity>(
                Intent(context, EditNoteActivity::class.java)
                    .putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, id)
            )
            .also { idle() }

    private fun idle() {
        repeat(3) {
            ShadowLooper.idleMainLooper()
            Thread.sleep(100)
        }
        ShadowLooper.idleMainLooper()
    }

    private fun EditNoteActivity.dots() = findViewById<ImageDotsView>(R.id.ImagePreviewDots)

    private fun EditNoteActivity.position() = findViewById<TextView>(R.id.ImagePreviewPosition)

    @Test
    fun `several images show a dot each and their place, in the badge of the pages`() {
        val id = insert(3)
        open(id).use { scenario ->
            scenario.onActivity { activity ->
                val dots = activity.dots()
                assertEquals(View.VISIBLE, dots.visibility)
                assertEquals(3 to 0, dots.count to dots.current)
                val position = activity.position()
                assertEquals(View.VISIBLE, position.visibility)
                assertEquals("1 / 3", position.text.toString())
                // The badge of the number of pages of a document: the dark scrim, white words
                assertEquals(
                    activity.pageCountBadgeColor(),
                    position.backgroundTintList?.defaultColor,
                )
                assertEquals(Color.WHITE, position.currentTextColor)
                activity.findViewById<RecyclerView>(R.id.ImagePreview).scrollToPosition(2)
            }
            idle()
            scenario.onActivity { activity ->
                assertEquals(2, activity.dots().current)
                assertEquals("3 / 3", activity.position().text.toString())
            }
        }
    }

    @Test
    fun `a single image shows neither dots nor its place`() {
        val id = insert(1)
        open(id).use { scenario ->
            scenario.onActivity { activity ->
                assertFalse(activity.dots().visibility == View.VISIBLE)
                assertFalse(activity.position().visibility == View.VISIBLE)
                assertTrue(
                    activity.findViewById<View>(R.id.ImagePreview).visibility == View.VISIBLE
                )
            }
        }
    }

    @Test fun imagesLight() = screenshot("light")

    @Test @Config(qualifiers = "+night") fun imagesDark() = screenshot("dark")

    private fun screenshot(variant: String) {
        val id = insert(3)
        open(id).use { scenario ->
            scenario.onActivity { activity ->
                activity.findViewById<RecyclerView>(R.id.ImagePreview).scrollToPosition(1)
            }
            idle()
            onView(isRoot()).captureRoboImage("$FOLDER/note_images_$variant.png")
        }
    }
}
