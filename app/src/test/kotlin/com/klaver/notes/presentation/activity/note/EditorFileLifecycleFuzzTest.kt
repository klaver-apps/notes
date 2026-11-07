package com.klaver.notes.presentation.activity.note

import android.app.Activity
import android.content.ContentProvider
import android.content.ContentValues
import android.content.ContextWrapper
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.Looper
import android.os.Parcel
import android.os.ParcelFileDescriptor
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.klaver.commons.R as CommonsR
import com.klaver.notes.R
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.dao.BaseNoteDao.Companion.MAX_BODY_CHAR_LENGTH
import com.klaver.notes.data.model.Label
import com.klaver.notes.data.model.generateBaseNote
import com.klaver.notes.presentation.activity.main.fragment.DisplayLabelFragment.Companion.EXTRA_DISPLAYED_LABEL
import com.klaver.notes.presentation.view.note.action.LabelsBottomSheet
import com.klaver.notes.presentation.viewmodel.preference.EditAction
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.context
import com.klaver.notes.test.database
import java.io.File
import java.io.FileNotFoundException
import java.io.InputStream
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowToast

/**
 * The editors of a file opened with the app (ACTION_VIEW): the text editor, which converts it into
 * a note created in the database at once, and the plain text editor ([EditTextPlainActivity]),
 * which edits the file in place. Files missing or unreadable, recreations of the editor, the
 * process killed in the background, buttons pressed twice; then a fuzz of random lives of a new
 * note (typed, recreated, killed, closed once or twice).
 */
@RunWith(AndroidJUnit4::class)
@Config(
    manifest = Config.NONE,
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class EditorFileLifecycleFuzzTest {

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
        // The editor saves on Dispatchers.IO, then goes back to the main thread
        repeat(3) {
            ShadowLooper.idleMainLooper()
            Thread.sleep(100)
        }
        ShadowLooper.idleMainLooper()
    }

    /**
     * Destroys an editor left open at the end of a test: else it keeps its memory (the themes of
     * Robolectric, several MB per editor) until the end of the tests, which then run out of it.
     */
    private fun ActivityController<*>.close() {
        if (!get().isDestroyed) pause().stop().destroy()
        idle()
    }

    private fun notes() = runBlocking(Dispatchers.IO) { database.getBaseNoteDao().getAll() }

    private fun fileIntent(activity: Class<out Activity>, uri: Uri) =
        Intent(context, activity).apply {
            action = Intent.ACTION_VIEW
            data = uri
        }

    private val Activity.body
        get() = findViewById<EditText>(R.id.EnterBody)

    private fun View.findButton(description: String): ImageButton? =
        when {
            this is ImageButton && contentDescription == description -> this
            this is ViewGroup ->
                (0 until childCount).firstNotNullOfOrNull { getChildAt(it).findButton(description) }
            else -> null
        }

    private fun Activity.button(resId: Int) =
        window.decorView.findButton(getString(resId)) ?: error("no button ${getString(resId)}")

    /**
     * Records the exceptions that reach the handler of the app (set by the editor in onCreate): on
     * a device, the app is then stopped ("Notes keeps stopping").
     */
    private fun recordCrashes(
        crashes: MutableList<Throwable> = mutableListOf()
    ): MutableList<Throwable> {
        val appHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            crashes += throwable
            try {
                appHandler?.uncaughtException(thread, throwable)
            } catch (_: Throwable) {}
        }
        return crashes
    }

    // BUG-5-03

    @Test
    fun `a file that can't be opened does not make the editor fail`() {
        // Deleted since, or a document of a provider that can't give it (offline cloud file)
        val missing = Uri.fromFile(File(context.cacheDir, "missing.txt"))
        val results = mutableListOf<String>()
        for (activity in listOf(EditNoteActivity::class.java, EditTextPlainActivity::class.java)) {
            val controller = Robolectric.buildActivity(activity, fileIntent(activity, missing))
            // The plain text editor reads the file in onCreate, the text editor once its note is
            // created
            val crashes = recordCrashes()
            controller.create()
            recordCrashes(crashes)
            controller.start().resume().visible()
            idle()

            val crashed = crashes.map { it.toString() }
            // The editor tells why, and closes itself
            val message = ShadowToast.getTextOfLatestToast()
            val closed = controller.get().isFinishing
            controller.get().finish()
            idle()
            controller.pause().stop().destroy()
            // Saved by the handler of the app on the crash, or left by the editor: a note without
            // anything in it
            val left = notes().map { "'${it.title}' '${it.body}'" }
            Thread.setDefaultUncaughtExceptionHandler(handlerBefore)
            results +=
                "${activity.simpleName}: crashes $crashed, notes left $left, " +
                    "message '$message', closed $closed"
            ShadowToast.reset()
        }
        val message = context.getString(R.string.cant_load_file)
        assertEquals(
            listOf(
                "EditNoteActivity: crashes [], notes left [], message '$message', closed true",
                "EditTextPlainActivity: crashes [], notes left [], message '$message', closed true",
            ),
            results.map { it.replace(Regex("/tmp/\\S*/"), "") },
        )
    }

    // BUG-5-04

    @Test
    fun `the plain text editor recreated while choosing where to save writes the file chosen`() {
        val file = File(context.cacheDir, "plain.txt").apply { writeText("Fichier") }
        val target = File(context.cacheDir, "copie.txt").apply { writeText("") }
        val controller =
            Robolectric.buildActivity(
                    EditTextPlainActivity::class.java,
                    fileIntent(EditTextPlainActivity::class.java, Uri.fromFile(file)),
                )
                .setup()
        idle()
        controller.get().body.text.append(" modifié")
        controller.get().button(R.string.save_to_device).performClick()
        val picker = shadowOf(controller.get()).nextStartedActivityForResult
        assertEquals(Intent.ACTION_CREATE_DOCUMENT, picker.intent.action)

        // The picker is another app: the editor is recreated meanwhile (rotation, theme, or the
        // process killed), then gets the file chosen
        controller.recreate()
        idle()
        shadowOf(controller.get())
            .receiveResult(
                picker.intent,
                Activity.RESULT_OK,
                Intent().setData(Uri.fromFile(target)),
            )
        idle()

        assertEquals("Fichier modifié", target.readText())
        controller.close()
    }

    /**
     * Control of BUG-5-04: the labels sheet, recreated with the editor (rotation, death of the
     * app), still changes the labels of its note.
     */
    @Test
    fun `the labels sheet recreated with the editor changes its note`() {
        runBlocking(Dispatchers.IO) { database.getLabelDao().insert(Label("Perso", 0)) }
        val controller =
            Robolectric.buildActivity(
                    EditNoteActivity::class.java,
                    Intent(context, EditNoteActivity::class.java),
                )
                .setup()
        idle()
        val handler =
            EditActivity::class
                .java
                .getDeclaredMethod("getActionHandler")
                .apply { isAccessible = true }
                .invoke(controller.get()) as NoteActionHandler
        handler.handleAction(EditAction.LABELS)
        idle()

        controller.recreate()
        idle()
        val sheet =
            controller.get().supportFragmentManager.findFragmentByTag(LabelsBottomSheet.TAG)
                as LabelsBottomSheet
        val chips = requireNotNull(sheet.dialog).findViewById<ChipGroup>(R.id.Chips)
        val chip = chips.getChildAt(0) as Chip
        assertEquals("Perso", chip.text.toString())
        chip.performClick()
        idle()

        assertEquals(listOf("Perso"), controller.get().noteModel.labels)
        controller.close()
    }

    // BUG-5-05

    @Test
    fun `the plain text editor shows what was typed after the process is killed`() {
        val file = File(context.cacheDir, "plain.txt").apply { writeText("Fichier") }
        val intent = fileIntent(EditTextPlainActivity::class.java, Uri.fromFile(file))
        val first = Robolectric.buildActivity(EditTextPlainActivity::class.java, intent).setup()
        idle()
        first.get().body.text.append(" modifié")
        val state = Bundle()
        first.pause().stop().saveInstanceState(state)
        idle()
        first.destroy()

        val second =
            Robolectric.buildActivity(EditTextPlainActivity::class.java, intent).setup(state)
        idle()

        assertEquals("Fichier modifié", second.get().body.text.toString())
        // Edited in place: still no note
        assertEquals(0, notes().size)
        second.close()
    }

    /**
     * After "Save to device", "Save" writes to the file chosen, also once the process has been
     * killed: the editor keeps which file it edits.
     */
    @Test
    fun `the plain text editor killed after saving to another file still saves to it`() {
        val file = File(context.cacheDir, "plain.txt").apply { writeText("Fichier") }
        val target = File(context.cacheDir, "copie.txt").apply { writeText("") }
        val intent = fileIntent(EditTextPlainActivity::class.java, Uri.fromFile(file))
        val first = Robolectric.buildActivity(EditTextPlainActivity::class.java, intent).setup()
        idle()
        first.get().button(R.string.save_to_device).performClick()
        val picker = shadowOf(first.get()).nextStartedActivityForResult
        shadowOf(first.get())
            .receiveResult(
                picker.intent,
                Activity.RESULT_OK,
                Intent().setData(Uri.fromFile(target)),
            )
        idle()
        val state = Bundle()
        first.pause().stop().saveInstanceState(state)
        idle()
        first.destroy()

        val second =
            Robolectric.buildActivity(EditTextPlainActivity::class.java, intent).setup(state)
        idle()
        second.get().body.text.append(" modifié")
        second.get().button(CommonsR.string.save).performClick()
        idle()

        assertEquals("Fichier" to "Fichier modifié", file.readText() to target.readText())
        second.close()
    }

    /**
     * BUG-5-05 with a text too big for the saved state, which is sent to the system and makes it
     * fail beyond about 1 MB (TransactionTooLargeException): the text is kept in a file of the
     * cache, deleted once the editor is closed.
     */
    @Test
    fun `a big text typed in the plain text editor comes back after the process is killed`() {
        val file = File(context.cacheDir, "plain.txt").apply { writeText("Fichier") }
        val intent = fileIntent(EditTextPlainActivity::class.java, Uri.fromFile(file))
        val first = Robolectric.buildActivity(EditTextPlainActivity::class.java, intent).setup()
        idle()
        val typed = " modifié".repeat(EditTextPlainActivity.MAX_TEXT_IN_SAVED_STATE / 4)
        first.get().body.text.append(typed)
        val state = Bundle()
        first.pause().stop().saveInstanceState(state)
        idle()
        first.destroy()
        val stateSize =
            Parcel.obtain().run {
                state.writeToParcel(this, 0)
                dataSize().also { recycle() }
            }

        val second =
            Robolectric.buildActivity(EditTextPlainActivity::class.java, intent).setup(state)
        idle()
        val shown = second.get().body.text.toString()
        second.get().finish()
        idle()
        second.pause().stop().destroy()
        idle()

        assertEquals("Fichier$typed", shown)
        // The text (80 KB in the saved state) is not in it
        assertTrue(
            "saved state of $stateSize bytes",
            stateSize < EditTextPlainActivity.MAX_TEXT_IN_SAVED_STATE,
        )
        assertEquals(listOf<String>(), File(context.cacheDir, "plain_text_drafts").list()?.toList())
        assertEquals(0, notes().size)
    }

    // BUG-5-06

    @Test
    fun `converting a file into a note twice in a row creates one note`() {
        val file = File(context.cacheDir, "plain.txt").apply { writeText("Fichier") }
        val controller =
            Robolectric.buildActivity(
                    EditTextPlainActivity::class.java,
                    fileIntent(EditTextPlainActivity::class.java, Uri.fromFile(file)),
                )
                .setup()
        idle()
        val convert = controller.get().button(R.string.convert_to_text_note)

        // A double tap: the second tap comes before the first conversion is saved
        convert.performClick()
        convert.performClick()
        idle()

        assertEquals(listOf("Fichier"), notes().map { it.body })
        controller.close()
    }

    /**
     * BUG-5-06, at its root: the note of the plain text editor is not in the database before it is
     * saved. Saved again (a second conversion, the handler of a crash after it), it is the same
     * note.
     */
    @Test
    fun `the note of the plain text editor saved twice is one note`() {
        val file = File(context.cacheDir, "plain.txt").apply { writeText("Fichier") }
        val controller =
            Robolectric.buildActivity(
                    EditTextPlainActivity::class.java,
                    fileIntent(EditTextPlainActivity::class.java, Uri.fromFile(file)),
                )
                .setup()
        idle()

        val first = runBlocking { controller.get().saveNote(checkAutoSave = false) }
        controller.get().body.text.append(" modifié")
        val second = runBlocking { controller.get().saveNote(checkAutoSave = false) }

        assertEquals(first, second)
        assertEquals(listOf("Fichier modifié"), notes().map { it.body })
        controller.close()
    }

    @Test
    fun `converting a file into a note once creates one note and opens it`() {
        val file = File(context.cacheDir, "plain.txt").apply { writeText("Fichier") }
        val controller =
            Robolectric.buildActivity(
                    EditTextPlainActivity::class.java,
                    fileIntent(EditTextPlainActivity::class.java, Uri.fromFile(file)),
                )
                .setup()
        idle()
        controller.get().button(R.string.convert_to_text_note).performClick()
        idle()

        val notes = notes()
        assertEquals(listOf("Fichier"), notes.map { it.body })
        val opened = shadowOf(controller.get()).nextStartedActivity
        assertEquals(
            notes.single().id,
            opened.getLongExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, -1L),
        )
        controller.close()
    }

    @Test
    fun `files empty, binary or opened twice give one note each, and never fail`() {
        val files =
            listOf(
                File(context.cacheDir, "vide.txt").apply { writeBytes(ByteArray(0)) },
                File(context.cacheDir, "binaire.txt").apply {
                    writeBytes(Random(1).nextBytes(4096) + byteArrayOf(0, 0, -1, -2))
                },
                File(context.cacheDir, "texte.txt").apply { writeText("Texte\n") },
            )
        val crashesByFile = mutableMapOf<String, List<String>>()
        // Each file opened twice: two notes, the file is converted each time
        for (file in files + files) {
            val controller =
                Robolectric.buildActivity(
                    EditNoteActivity::class.java,
                    fileIntent(EditNoteActivity::class.java, Uri.fromFile(file)),
                )
            controller.create()
            val crashes = recordCrashes()
            controller.start().resume().visible()
            idle()
            controller.get().finish()
            idle()
            controller.pause().stop().destroy()
            Thread.setDefaultUncaughtExceptionHandler(handlerBefore)
            if (crashes.isNotEmpty()) crashesByFile[file.name] = crashes.map { it.toString() }
        }
        assertEquals(mapOf<String, List<String>>(), crashesByFile)
        val notes = notes()
        assertEquals(
            listOf("binaire.txt", "binaire.txt", "texte.txt", "texte.txt", "vide.txt", "vide.txt"),
            notes.map { it.title }.sorted(),
        )
        assertEquals(
            listOf("Texte\n", "Texte\n"),
            notes.filter { it.title == "texte.txt" }.map { it.body },
        )
    }

    // BUG-5-09 (suspicion 2 of the report of the iteration 5)

    /**
     * A provider that writes a file without truncating it when opened in mode "w", as the
     * documentation of [android.content.ContentResolver.openOutputStream] allows ("wt" truncates):
     * the files of the storage of the device behave so since Android 10. Under an authority ending
     * with ".nowt", it does not know mode "wt", as some providers.
     */
    class NonTruncatingProvider : ContentProvider() {
        override fun onCreate() = true

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
            if (mode == "wt" && uri.authority!!.endsWith(".nowt")) {
                throw FileNotFoundException("Unsupported mode: $mode")
            }
            val file = File(context!!.cacheDir, uri.lastPathSegment!!)
            val fileMode =
                if (mode == "w")
                    ParcelFileDescriptor.MODE_WRITE_ONLY or ParcelFileDescriptor.MODE_CREATE
                else ParcelFileDescriptor.parseMode(mode)
            return ParcelFileDescriptor.open(file, fileMode)
        }

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?,
        ): Cursor? = null

        override fun getType(uri: Uri) = "text/plain"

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
    fun `the plain text editor saving a shorter text leaves nothing of the former one`() {
        val written = mutableMapOf<String, String>()
        for (authority in
            listOf(
                "com.klaver.notes.test.nontruncating",
                "com.klaver.notes.test.nontruncating.nowt",
            )) {
            Robolectric.setupContentProvider(NonTruncatingProvider::class.java, authority)
            val file = File(context.cacheDir, "long.txt").apply { writeText("Un texte assez long") }
            val uri = Uri.parse("content://$authority/long.txt")
            val controller =
                Robolectric.buildActivity(
                        EditTextPlainActivity::class.java,
                        fileIntent(EditTextPlainActivity::class.java, uri),
                    )
                    .setup()
            idle()
            assertEquals("Un texte assez long", controller.get().body.text.toString())

            controller.get().body.text.let { it.replace(0, it.length, "Court") }
            controller.get().button(CommonsR.string.save).performClick()
            idle()
            controller.pause().stop().destroy()

            written[authority] = file.readText()
        }
        assertEquals(
            mapOf(
                "com.klaver.notes.test.nontruncating" to "Court",
                "com.klaver.notes.test.nontruncating.nowt" to "Court",
            ),
            written,
        )
    }

    // BUG-5-11 (suspicion 4 of the report of the iteration 5)

    /** A stream of [size] letters a, counting what is read, and on which thread it is opened. */
    private class CountingFile(private val size: Long) {
        var read = 0L
        var openedOnMainThread: Boolean? = null

        fun open(): InputStream {
            openedOnMainThread = Looper.myLooper() == Looper.getMainLooper()
            return object : InputStream() {
                override fun read(): Int = if (read < size) 'a'.code.also { read++ } else -1

                override fun read(b: ByteArray, off: Int, len: Int): Int {
                    if (read >= size) return -1
                    val count = minOf(len.toLong(), size - read).toInt()
                    b.fill('a'.code.toByte(), off, off + count)
                    read += count
                    return count
                }
            }
        }
    }

    /**
     * A file far bigger than a note: only what a note can hold is read (a file of hundreds of MB
     * read whole made the app run out of memory). Without the editors: a text of the size of a note
     * shown in one takes a lot of the memory of the tests.
     */
    @Test
    fun `a huge file is read up to the limit of a note`() {
        val uri = Uri.parse("content://com.klaver.notes.test.huge/huge.txt")
        val file = CountingFile(4L * MAX_BODY_CHAR_LENGTH + 1_000_000)
        shadowOf(context.contentResolver).registerInputStreamSupplier(uri) { file.open() }

        val note = Intent(Intent.ACTION_VIEW).setData(uri).generateBaseNote(ContextWrapper(context))

        assertEquals(MAX_BODY_CHAR_LENGTH, note.text.length)
        assertTrue(note.truncated)
        assertTrue("${file.read} bytes read", file.read <= MAX_BODY_CHAR_LENGTH + 65_536)
    }

    /** The file opened is read off the main thread (it can be big, or be downloaded first). */
    @Test
    fun `a file opened is read off the main thread`() {
        val results = mutableListOf<String>()
        for (activity in listOf(EditNoteActivity::class.java, EditTextPlainActivity::class.java)) {
            val uri = Uri.parse("content://com.klaver.notes.test.small/${activity.simpleName}.txt")
            val file = CountingFile(10)
            shadowOf(context.contentResolver).registerInputStreamSupplier(uri) { file.open() }
            val controller = Robolectric.buildActivity(activity, fileIntent(activity, uri)).setup()
            idle()
            val shown = controller.get().body.text.toString()
            controller.get().finish()
            idle()
            controller.pause().stop().destroy()
            results +=
                "${activity.simpleName}: main thread ${file.openedOnMainThread}, shown $shown"
        }
        assertEquals(
            listOf(
                "EditNoteActivity: main thread false, shown aaaaaaaaaa",
                "EditTextPlainActivity: main thread false, shown aaaaaaaaaa",
            ),
            results,
        )
    }

    // BUG-5-12

    /**
     * A file longer than a note opened in the plain text editor is shown cut: "Save" would write
     * the text cut over the file, and its end would be lost. The editor refuses, and says to save
     * to another file.
     */
    @Test
    fun `the plain text editor does not save a file opened cut over it`() {
        val content = "a".repeat(MAX_BODY_CHAR_LENGTH) + " et sa fin"
        val file = File(context.cacheDir, "long.txt").apply { writeText(content) }
        val controller =
            Robolectric.buildActivity(
                    EditTextPlainActivity::class.java,
                    fileIntent(EditTextPlainActivity::class.java, Uri.fromFile(file)),
                )
                .setup()
        idle()
        assertEquals(MAX_BODY_CHAR_LENGTH, controller.get().body.text.length)

        controller.get().button(CommonsR.string.save).performClick()
        idle()

        assertEquals(content, file.readText())
        val dialog = ShadowDialog.getLatestDialog()
        assertEquals(
            context.getString(R.string.file_too_long_to_save),
            dialog?.findViewById<TextView>(android.R.id.message)?.text?.toString(),
        )
        controller.close()
    }

    // Fuzzing of the life of a new note

    private enum class Origin {
        NEW,
        SHARED,
        FILE,
        LABEL,
    }

    private fun intentOf(origin: Origin, random: Random): Pair<Intent, String> =
        when (origin) {
            Origin.NEW -> Intent(context, EditNoteActivity::class.java) to ""
            Origin.SHARED -> {
                val text = "Partagé ${random.nextInt(1000)}"
                Intent(context, EditNoteActivity::class.java).apply {
                    action = Intent.ACTION_SEND
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, text)
                } to text
            }
            Origin.FILE -> {
                val text = "Fichier ${random.nextInt(1000)}"
                val file = File(context.cacheDir, "f${random.nextInt(1000)}.txt")
                file.writeText(text)
                fileIntent(EditNoteActivity::class.java, Uri.fromFile(file)) to text
            }
            Origin.LABEL ->
                Intent(context, EditNoteActivity::class.java).apply {
                    putExtra(EXTRA_DISPLAYED_LABEL, "Travail")
                } to ""
        }

    /**
     * Fuzz: a new note (new, shared, from a file, from a label), then random steps: text typed or
     * deleted, recreations (rotation), the process killed in the background and the editor
     * restored, then closed with one or two presses on back. The database then holds this note as
     * it was last shown, once, or none if it was left empty (a note from a file keeps its title).
     */
    @Test
    fun `random lives of a new note leave it saved once as last shown`() {
        val failures = mutableListOf<String>()
        for (seed in 0 until 24) {
            val random = Random(seed)
            val origin = Origin.entries[seed % Origin.entries.size]
            val (intent, initial) = intentOf(origin, random)
            val steps = mutableListOf<String>()
            var controller: ActivityController<EditNoteActivity> =
                Robolectric.buildActivity(EditNoteActivity::class.java, intent).setup()
            idle()
            var shown = controller.get().body.text.toString()
            assertEquals("seed $seed: initial", initial, shown)
            repeat(1 + random.nextInt(5)) {
                when (random.nextInt(5)) {
                    0,
                    1 -> {
                        val body = controller.get().body
                        val at = random.nextInt(body.text.length + 1)
                        val typed = "t${random.nextInt(100)} "
                        body.text.insert(at, typed)
                        body.setSelection(random.nextInt(body.text.length + 1))
                        steps += "type at $at"
                    }
                    2 -> {
                        controller.get().body.text.clear()
                        steps += "clear"
                    }
                    3 -> {
                        controller.recreate()
                        steps += "recreate"
                    }
                    else -> {
                        val state = Bundle()
                        controller.pause().stop().saveInstanceState(state)
                        idle()
                        controller.destroy()
                        controller =
                            Robolectric.buildActivity(EditNoteActivity::class.java, intent)
                                .setup(state)
                        steps += "kill"
                    }
                }
                idle()
                val now = controller.get().body.text.toString()
                if (steps.last() in listOf("recreate", "kill") && now != shown) {
                    failures += "seed $seed $origin $steps: shown '$now' instead of '$shown'"
                }
                shown = now
            }
            val backs = 1 + random.nextInt(2)
            repeat(backs) { controller.get().finish() }
            steps += "back x$backs"
            idle()
            controller.pause().stop().destroy()
            val notes = notes()
            val emptyNote = shown.isEmpty() && origin != Origin.FILE
            val expected = if (emptyNote) listOf() else listOf(shown)
            if (notes.map { it.body } != expected) {
                failures +=
                    "seed $seed $origin $steps: notes ${notes.map { it.body }}, expected $expected"
            }
            runBlocking(Dispatchers.IO) { database.clearAllTables() }
        }
        assertEquals(failures.joinToString("\n"), 0, failures.size)
    }
}
