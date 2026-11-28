package com.klaver.notes.presentation.activity.note

import android.app.Activity
import android.content.Intent
import android.widget.EditText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.klaver.notes.R
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.FakeFilesAppProvider
import com.klaver.notes.test.context
import com.klaver.notes.test.database
import com.klaver.notes.test.filesAppShare
import com.klaver.notes.test.koinOnThisApplication
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowToast

/**
 * Files shared to a note (Share › Notes, [EditNoteActivity]) from the app Files, which gives the
 * file as the data of the intent too. Native graphics: an image attached is read.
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
class SharedFileNoteTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }
    }

    @Before
    fun setUp() {
        koinOnThisApplication()
        ShadowToast.reset()
    }

    @After
    fun tearDown() {
        runBlocking(Dispatchers.IO) { database.clearAllTables() }
    }

    private fun idle() {
        // The editor saves on Dispatchers.IO, then goes back to the main thread
        repeat(3) {
            ShadowLooper.idleMainLooper()
            Thread.sleep(100)
        }
        ShadowLooper.idleMainLooper()
    }

    /** Destroys the editor: else it keeps its memory until the end of the tests. */
    private fun ActivityController<*>.closeEditor() {
        if (!get().isDestroyed) pause().stop().destroy()
        idle()
    }

    private val Activity.body
        get() = findViewById<EditText>(R.id.EnterBody)

    /**
     * 21b, A15: a file shared from the app Files (Share › Notes), which gives the file as the data
     * of the intent too, besides `EXTRA_STREAM`. An image or a PDF is attached to the new note,
     * whose text stays empty (it was the bytes of the file read as text); a text file is attached
     * and its text is the one of the note, as before.
     */
    @Test
    fun `a file shared from the app Files is attached, and only a text file gives its text`() {
        FakeFilesAppProvider.setUp()
        val folder = FakeFilesAppProvider.folder(context)
        // A real JPEG (an image that can't be read is not attached); the start of a PDF, then
        // bytes of all values
        val binary = ByteArray(512) { it.toByte() }
        val files =
            listOf(
                File(folder, "essai13-quittance.jpg").apply {
                    ImageIO.write(BufferedImage(16, 12, BufferedImage.TYPE_INT_RGB), "jpg", this)
                },
                File(folder, "essai13-texte.pdf").apply {
                    writeBytes("%PDF-1.4\n%".toByteArray() + binary)
                },
                File(folder, "essai21b-texte.txt").apply {
                    writeText("Essai 21b texte partagé\nDeuxième ligne Zanzibar\n")
                },
            )
        val results = files.map { file ->
            val intent = filesAppShare(Intent(context, EditNoteActivity::class.java), file)
            val controller = Robolectric.buildActivity(EditNoteActivity::class.java, intent)
            controller.setup()
            idle()
            val activity = controller.get()
            val attached =
                activity.noteModel.images.value.size + activity.noteModel.files.value.size
            val result =
                "${activity.noteModel.title} | text '${activity.body.text}' | " +
                    "attached $attached | toast '${ShadowToast.getTextOfLatestToast()}'"
            controller.closeEditor()
            ShadowToast.reset()
            result
        }
        folder.deleteRecursively()
        assertEquals(
            listOf(
                "essai13-quittance.jpg | text '' | attached 1 | toast 'null'",
                "essai13-texte.pdf | text '' | attached 1 | toast 'null'",
                "essai21b-texte.txt | text 'Essai 21b texte partagé\nDeuxième ligne Zanzibar\n' | " +
                    "attached 1 | toast 'null'",
            ),
            results,
        )
    }
}
