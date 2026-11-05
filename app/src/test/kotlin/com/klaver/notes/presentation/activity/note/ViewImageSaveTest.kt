package com.klaver.notes.presentation.activity.note

import android.app.Activity
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.klaver.notes.R
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.imports.google.GoogleKeepImporterTest.Companion.createBaseNote
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.data.model.Type
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.context
import com.klaver.notes.test.database
import com.klaver.notes.utils.getCurrentImagesDirectory
import java.io.File
import java.io.FileNotFoundException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowToast

/**
 * "Save to device" of an image of a note ([ViewImageActivity]): the image is written to the
 * document chosen. A document that can't be written (deleted since, a provider offline), or written
 * through a pipe (a document of a cloud), must not stop the app.
 */
@RunWith(AndroidJUnit4::class)
@Config(
    manifest = Config.NONE,
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class ViewImageSaveTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }
    }

    private val handlerBefore: Thread.UncaughtExceptionHandler? =
        Thread.getDefaultUncaughtExceptionHandler()

    @After
    fun tearDown() {
        Thread.setDefaultUncaughtExceptionHandler(handlerBefore)
        runBlocking(Dispatchers.IO) { database.clearAllTables() }
    }

    private fun idle() {
        repeat(3) {
            ShadowLooper.idleMainLooper()
            Thread.sleep(100)
        }
        ShadowLooper.idleMainLooper()
    }

    /**
     * A provider whose documents can't be opened for writing (".missing"), or are written through a
     * pipe, read by the provider into a file (".pipe"), as a provider of a cloud does.
     */
    class DocumentsProvider : ContentProvider() {
        override fun onCreate() = true

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
            val file = File(context!!.cacheDir, uri.lastPathSegment!!)
            return when (uri.authority!!.substringAfterLast('.')) {
                "missing" -> throw FileNotFoundException("No document ${uri.lastPathSegment}")
                "pipe" -> {
                    val (read, write) = ParcelFileDescriptor.createPipe()
                    Thread {
                        ParcelFileDescriptor.AutoCloseInputStream(read).use { input ->
                            file.outputStream().use { input.copyTo(it) }
                        }
                    }
                        .start()
                    write
                }
                else ->
                    ParcelFileDescriptor.open(
                        file,
                        ParcelFileDescriptor.MODE_WRITE_ONLY or ParcelFileDescriptor.MODE_CREATE,
                    )
            }
        }

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?,
        ): Cursor? = null

        override fun getType(uri: Uri) = "image/png"

        override fun insert(uri: Uri, values: ContentValues?): Uri? = null

        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0

        override fun update(
            uri: Uri,
            values: ContentValues?,
            selection: String?,
            selectionArgs: Array<out String>?,
        ) = 0
    }

    /** Saves the image of a note to [uri], as the user does: the crashes of the app. */
    private fun saveImageTo(uri: Uri): List<Throwable> {
        val image = FileAttachment("image.png", "image.png", "image/png")
        context
            .getCurrentImagesDirectory()
            .apply { mkdirs() }
            .resolve(image.localName)
            .writeBytes(ByteArray(2048) { it.toByte() })
        val id =
            runBlocking(Dispatchers.IO) {
                database
                    .getBaseNoteDao()
                    .insert(createBaseNote(type = Type.NOTE, images = listOf(image)))
            }
        val controller =
            Robolectric.buildActivity(
                    ViewImageActivity::class.java,
                    Intent(context, ViewImageActivity::class.java)
                        .putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, id),
                )
                .setup()
        idle()
        val crashes = mutableListOf<Throwable>()
        Thread.setDefaultUncaughtExceptionHandler { _, throwable -> crashes += throwable }
        try {
            ViewImageActivity::class
                .java
                .getDeclaredMethod("saveToDevice", FileAttachment::class.java)
                .apply { isAccessible = true }
                .invoke(controller.get(), image)
            val picker = shadowOf(controller.get()).nextStartedActivityForResult
            shadowOf(controller.get())
                .receiveResult(picker.intent, Activity.RESULT_OK, Intent().setData(uri))
            idle()
        } catch (e: Exception) {
            crashes += e
        }
        controller.close()
        idle()
        return crashes
    }

    /** Control: a document of a file is written. */
    @Test
    fun `an image saved to a document gets it`() {
        Robolectric.setupContentProvider(
            DocumentsProvider::class.java,
            "com.klaver.notes.test.file",
        )
        val crashes = saveImageTo(Uri.parse("content://com.klaver.notes.test.file/copy.png"))

        assertEquals(listOf<String>(), crashes.map { it.toString() })
        assertEquals(2048, File(context.cacheDir, "copy.png").length())
        assertEquals(
            context.getString(R.string.saved_to_device),
            ShadowToast.getTextOfLatestToast(),
        )
    }

    /** Saved over a bigger file, written by a provider that does not truncate it: nothing left. */
    @Test
    fun `an image saved over a bigger file leaves nothing of it`() {
        Robolectric.setupContentProvider(
            DocumentsProvider::class.java,
            "com.klaver.notes.test.file",
        )
        File(context.cacheDir, "copy.png").writeBytes(ByteArray(8192))
        val crashes = saveImageTo(Uri.parse("content://com.klaver.notes.test.file/copy.png"))

        assertEquals(listOf<String>(), crashes.map { it.toString() })
        assertEquals(
            ByteArray(2048) { it.toByte() }.toList(),
            File(context.cacheDir, "copy.png").readBytes().toList(),
        )
    }

    // BUG-6-06

    @Test
    fun `an image saved to a document that can't be written does not stop the app`() {
        Robolectric.setupContentProvider(
            DocumentsProvider::class.java,
            "com.klaver.notes.test.missing",
        )
        val crashes = saveImageTo(Uri.parse("content://com.klaver.notes.test.missing/copy.png"))

        assertEquals(listOf<String>(), crashes.map { it.toString() })
        // A message says it failed, not that it was saved
        assertEquals(
            context.getString(R.string.something_went_wrong),
            ShadowToast.getTextOfLatestToast(),
        )
    }

    /**
     * Control: a document written through a pipe gets the image. On a device, truncating a pipe
     * (FileChannel.truncate, called first) fails: not reproduced under Robolectric.
     */
    @Test
    fun `an image saved to a document written through a pipe gets it`() {
        Robolectric.setupContentProvider(
            DocumentsProvider::class.java,
            "com.klaver.notes.test.pipe",
        )
        val crashes = saveImageTo(Uri.parse("content://com.klaver.notes.test.pipe/copy.png"))
        // The provider writes what it reads from the pipe on its own thread: up to 5 s on a busy
        // machine (a fixed wait of 200 ms was sometimes too short)
        val copy = File(context.cacheDir, "copy.png")
        val deadline = System.currentTimeMillis() + 5_000
        while (copy.length() < 2048 && System.currentTimeMillis() < deadline) Thread.sleep(20)

        assertEquals(listOf<String>(), crashes.map { it.toString() })
        assertEquals(2048, File(context.cacheDir, "copy.png").length())
    }
}
