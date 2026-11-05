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
import kotlin.random.Random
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
 * Fuzzing of "Save to device" of an image (BUG-6-06): images of random sizes (empty included),
 * saved over a document bigger or smaller, by providers that accept "wt", reject it, can't open the
 * document at all, or refuse it (SecurityException, IllegalArgumentException); the file of the
 * image deleted while the document is chosen. The app never stops, says "Saved to device" exactly
 * when the document has the image, and something went wrong otherwise.
 */
@RunWith(AndroidJUnit4::class)
@Config(
    manifest = Config.NONE,
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class ViewImageSaveFuzzTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }

        private const val AUTHORITY = "com.klaver.notes.test.fuzzdocs"

        /** How the provider behaves, set by the test. */
        @Volatile var mode = "file"
    }

    private val handlerBefore: Thread.UncaughtExceptionHandler? =
        Thread.getDefaultUncaughtExceptionHandler()

    @After
    fun tearDown() {
        Thread.setDefaultUncaughtExceptionHandler(handlerBefore)
        runBlocking(Dispatchers.IO) { database.clearAllTables() }
    }

    private fun idle() {
        repeat(4) {
            ShadowLooper.idleMainLooper()
            Thread.sleep(100)
        }
        ShadowLooper.idleMainLooper()
    }

    class FuzzProvider : ContentProvider() {
        override fun onCreate() = true

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
            val file = File(context!!.cacheDir, uri.lastPathSegment!!)
            return when (Companion.mode) {
                "missing" -> throw FileNotFoundException("No document")
                "security" -> throw SecurityException("Not allowed")
                "illegal" -> throw IllegalArgumentException("Unknown document")
                "no-wt" ->
                    if (mode == "wt") throw FileNotFoundException("Mode wt")
                    else
                        ParcelFileDescriptor.open(
                            file,
                            ParcelFileDescriptor.MODE_WRITE_ONLY or
                                ParcelFileDescriptor.MODE_CREATE,
                        )
                else ->
                    ParcelFileDescriptor.open(
                        file,
                        ParcelFileDescriptor.MODE_WRITE_ONLY or
                            ParcelFileDescriptor.MODE_CREATE or
                            (if (mode.contains('t')) ParcelFileDescriptor.MODE_TRUNCATE else 0),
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

    @Test
    fun `images saved to random documents never stop the app and say what happened`() {
        Robolectric.setupContentProvider(FuzzProvider::class.java, AUTHORITY)
        val failures = mutableListOf<String>()
        for (seed in 0 until 20) {
            val random = Random(seed)
            // Not through a pipe: under Robolectric, ParcelFileDescriptor.createPipe is not a pipe
            // of the system, a reader may see its end before the writing (see the report)
            mode = listOf("file", "no-wt", "missing", "security", "illegal").random(random)
            val bytes = random.nextBytes(listOf(0, 1, 2048, 70_000, 300_000).random(random))
            val imageMissing = random.nextInt(5) == 0
            val target = File(context.cacheDir, "copy$seed.png")
            target.delete()
            if (random.nextBoolean()) target.writeBytes(ByteArray(random.nextInt(1, 400_000)))
            val image = FileAttachment("image$seed.png", "image.png", "image/png")
            val imageFile =
                context.getCurrentImagesDirectory().apply { mkdirs() }.resolve(image.localName)
            imageFile.writeBytes(bytes)
            val id =
                runBlocking(Dispatchers.IO) {
                    database
                        .getBaseNoteDao()
                        .insert(createBaseNote(type = Type.NOTE, images = listOf(image)))
                }
            ShadowToast.reset()
            val controller =
                Robolectric.buildActivity(
                        ViewImageActivity::class.java,
                        Intent(context, ViewImageActivity::class.java)
                            .putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, id),
                    )
                    .setup()
            val crashes = mutableListOf<Throwable>()
            Thread.setDefaultUncaughtExceptionHandler { _, throwable -> crashes += throwable }
            try {
                idle()
                ViewImageActivity::class
                    .java
                    .getDeclaredMethod("saveToDevice", FileAttachment::class.java)
                    .apply { isAccessible = true }
                    .invoke(controller.get(), image)
                val picker = shadowOf(controller.get()).nextStartedActivityForResult
                // The image deleted while the document is chosen (the note emptied meanwhile)
                if (imageMissing) imageFile.delete()
                shadowOf(controller.get())
                    .receiveResult(
                        picker.intent,
                        Activity.RESULT_OK,
                        Intent().setData(Uri.parse("content://$AUTHORITY/${target.name}")),
                    )
                val deadline = System.currentTimeMillis() + 5_000
                do idle() while (
                    ShadowToast.getTextOfLatestToast() == null &&
                        System.currentTimeMillis() < deadline
                )
            } catch (e: Exception) {
                crashes += e
            } finally {
                controller.close()
                idle()
                Thread.setDefaultUncaughtExceptionHandler(handlerBefore)
            }
            val toast = ShadowToast.getTextOfLatestToast()
            val expected =
                when {
                    imageMissing -> context.getString(R.string.cant_load_image)
                    mode in listOf("missing", "security", "illegal") ->
                        context.getString(R.string.something_went_wrong)
                    else -> context.getString(R.string.saved_to_device)
                }
            val case = "seed $seed ($mode, ${bytes.size} bytes, missing image $imageMissing)"
            if (crashes.isNotEmpty()) failures += "$case: crashed ${crashes.map { it.toString() }}"
            if (toast != expected) failures += "$case: message \"$toast\" instead of \"$expected\""
            if (
                expected == context.getString(R.string.saved_to_device) &&
                    !target.readBytes().contentEquals(bytes)
            ) {
                failures += "$case: the document has ${target.length()} bytes"
            }
            target.delete()
            imageFile.delete()
        }
        assertEquals(failures.joinToString("\n"), 0, failures.size)
    }
}
