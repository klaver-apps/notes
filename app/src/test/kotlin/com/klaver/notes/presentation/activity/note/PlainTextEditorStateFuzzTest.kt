package com.klaver.notes.presentation.activity.note

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageButton
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.klaver.commons.R as CommonsR
import com.klaver.notes.R
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.context
import com.klaver.notes.test.database
import com.klaver.notes.utils.writeWhole
import java.io.File
import java.io.FileNotFoundException
import java.time.Duration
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
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowSystemClock

/**
 * The plain text editor ([EditTextPlainActivity]) keeps what was typed itself, the file being
 * edited in place without a note: in its saved state up to
 * [EditTextPlainActivity.MAX_TEXT_IN_SAVED_STATE] characters, beyond in a file of the cache. Random
 * lives (typed, grown beyond the limit, shrunk, recreated, killed once or several times, saved to
 * the file), then the writing of the file itself through providers that know mode "wt" or not.
 */
@RunWith(AndroidJUnit4::class)
@Config(
    manifest = Config.NONE,
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class PlainTextEditorStateFuzzTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }
    }

    @After
    fun tearDown() {
        runBlocking(Dispatchers.IO) { database.clearAllTables() }
        drafts().deleteRecursively()
    }

    private fun idle() {
        // The editor reads and writes on Dispatchers.IO, then goes back to the main thread
        repeat(3) {
            ShadowLooper.idleMainLooper()
            Thread.sleep(100)
        }
        ShadowLooper.idleMainLooper()
    }

    private fun drafts() = File(context.cacheDir, "plain_text_drafts")

    private fun draftNames() = drafts().list()?.sorted() ?: listOf()

    private fun notes() = runBlocking(Dispatchers.IO) { database.getBaseNoteDao().getAll() }

    private fun intentOf(file: File) =
        Intent(context, EditTextPlainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = Uri.fromFile(file)
        }

    private val ActivityController<EditTextPlainActivity>.body: EditText
        get() = get().findViewById(R.id.EnterBody)

    private fun View.findButton(description: String): ImageButton? =
        when {
            this is ImageButton && contentDescription == description -> this
            this is ViewGroup ->
                (0 until childCount).firstNotNullOfOrNull { getChildAt(it).findButton(description) }
            else -> null
        }

    private fun ActivityController<EditTextPlainActivity>.save() {
        get().window.decorView.findButton(get().getString(CommonsR.string.save))!!.performClick()
        idle()
    }

    /** The process killed in the background: a new editor from the state saved by this one. */
    private fun ActivityController<EditTextPlainActivity>.killAndRestore(
        intent: Intent
    ): ActivityController<EditTextPlainActivity> {
        val state = Bundle()
        pause().stop().saveInstanceState(state)
        idle()
        destroy()
        idle()
        return Robolectric.buildActivity(EditTextPlainActivity::class.java, intent)
            .setup(state)
            .also { idle() }
    }

    /**
     * Closes the editor as the user does (back), then destroys it. Not named close: the member
     * close() of ActivityController destroys the activity without finishing it.
     */
    private fun ActivityController<EditTextPlainActivity>.finishAndDestroy() {
        if (!get().isDestroyed) {
            get().finish()
            idle()
            pause().stop().destroy()
        }
        idle()
    }

    private val big = " modifié".repeat(EditTextPlainActivity.MAX_TEXT_IN_SAVED_STATE / 4)

    // BUG-6-02

    /**
     * Killed again before the text kept in the cache is read back (the user leaves the app right
     * after coming back to it, or turns the phone): the state saved then has no text, and the
     * editor reads the file again.
     */
    @Test
    fun `the plain text editor killed twice in a row shows what was typed`() {
        assertKilledTwiceShows(big)
    }

    /**
     * Control: the same with a text small enough to be kept in the saved state itself, read back
     * without waiting (the editor is loaded before it can be stopped).
     */
    @Test
    fun `the plain text editor killed twice in a row shows a short text typed`() {
        assertKilledTwiceShows(" modifié")
    }

    private fun assertKilledTwiceShows(typed: String) {
        val file = File(context.cacheDir, "plain.txt").apply { writeText("Fichier") }
        val intent = intentOf(file)
        val first = Robolectric.buildActivity(EditTextPlainActivity::class.java, intent).setup()
        idle()
        first.body.text.append(typed)
        val state = Bundle()
        first.pause().stop().saveInstanceState(state)
        idle()
        first.destroy()
        idle()

        // Restored, then stopped again at once, before the main thread gets the text read
        val second = Robolectric.buildActivity(EditTextPlainActivity::class.java, intent)
        second.create(state).start().postCreate(state).resume()
        val secondState = Bundle()
        second.pause().stop().saveInstanceState(secondState)
        idle()
        second.destroy()
        idle()

        val third =
            Robolectric.buildActivity(EditTextPlainActivity::class.java, intent).setup(secondState)
        idle()
        val shown = third.body.text.toString()
        third.finishAndDestroy()

        assertEquals("Fichier$typed".length, shown.length)
        assertEquals("Fichier$typed", shown)
    }

    // BUG-6-10

    /**
     * The device started an hour ago: under Robolectric, the time since the start
     * (SystemClock.elapsedRealtime) only goes on with the main looper, not with the time of the
     * files written.
     */
    private fun startedAnHourAgo() {
        ShadowSystemClock.advanceBy(Duration.ofHours(1))
    }

    /**
     * The draft of an editor killed and never restored (task removed from the recent apps while the
     * process is dead, app crashed): kept at the start of the app as long as the editor can come
     * back, deleted once it can't (the text typed, in clear in the cache, does not stay there).
     */
    @Test
    fun `the draft of an editor that does not come back is deleted at the start of the app`() {
        startedAnHourAgo()
        val file = File(context.cacheDir, "plain.txt").apply { writeText("Fichier") }
        val editor =
            Robolectric.buildActivity(EditTextPlainActivity::class.java, intentOf(file)).setup()
        idle()
        editor.body.text.append(big)
        editor.pause().stop().saveInstanceState(Bundle())
        idle()
        editor.destroy()
        idle()
        val draft = drafts().listFiles()!!.single()

        // Started again soon after: the editor can still be restored
        runBlocking { EditTextPlainActivity.deleteOrphanDrafts(context).join() }
        val keptSoonAfter = draftNames()
        // Started again a week later
        draft.setLastModified(
            System.currentTimeMillis() - EditTextPlainActivity.ORPHAN_DRAFT_AGE_MS - 60_000
        )
        runBlocking { EditTextPlainActivity.deleteOrphanDrafts(context).join() }

        assertEquals(listOf(draft.name), keptSoonAfter)
        assertEquals(listOf<String>(), draftNames())
    }

    /** A draft written before the device started can't be read again: a saved state is lost. */
    @Test
    fun `a draft written before the device started is deleted, a recent one is kept`() {
        startedAnHourAgo()
        drafts().mkdirs()
        val bootTime = System.currentTimeMillis() - SystemClock.elapsedRealtime()
        File(drafts(), "before").apply {
            writeText("a")
            setLastModified(bootTime - 60_000)
        }
        File(drafts(), "cut.tmp").apply {
            writeText("b")
            setLastModified(bootTime - 60_000)
        }
        File(drafts(), "recent").writeText("c")

        runBlocking { EditTextPlainActivity.deleteOrphanDrafts(context).join() }

        assertEquals(listOf("recent"), draftNames())
    }

    /** The draft of an editor open (restored and not stopped since), old as it is, is kept. */
    @Test
    fun `the draft of an open editor is not deleted`() {
        startedAnHourAgo()
        val file = File(context.cacheDir, "plain.txt").apply { writeText("Fichier") }
        val intent = intentOf(file)
        val first = Robolectric.buildActivity(EditTextPlainActivity::class.java, intent).setup()
        idle()
        first.body.text.append(big)
        val restored = first.killAndRestore(intent)
        val draft = drafts().listFiles()!!.single()
        draft.setLastModified(
            System.currentTimeMillis() - EditTextPlainActivity.ORPHAN_DRAFT_AGE_MS - 60_000
        )

        runBlocking { EditTextPlainActivity.deleteOrphanDrafts(context).join() }
        val kept = draftNames()
        val shown = restored.body.text.toString()
        restored.finishAndDestroy()

        assertEquals(listOf(draft.name), kept)
        assertEquals("Fichier$big", shown)
        // Closed, the editor deletes it
        assertEquals(listOf<String>(), draftNames())
    }

    /**
     * Two plain text editors (two files opened from two apps), each with a text kept in the cache:
     * closing one leaves the text of the other, which comes back after the process is killed.
     */
    @Test
    fun `closing a plain text editor leaves the text kept by another one`() {
        val fileA = File(context.cacheDir, "a.txt").apply { writeText("A") }
        val fileB = File(context.cacheDir, "b.txt").apply { writeText("B") }
        val a =
            Robolectric.buildActivity(EditTextPlainActivity::class.java, intentOf(fileA)).setup()
        val b =
            Robolectric.buildActivity(EditTextPlainActivity::class.java, intentOf(fileB)).setup()
        idle()
        a.body.text.append(big)
        b.body.text.append(big + "b")
        val stateB = Bundle()
        a.pause().stop().saveInstanceState(Bundle())
        b.pause().stop().saveInstanceState(stateB)
        idle()
        assertEquals(2, draftNames().size)

        a.finishAndDestroy()
        b.destroy()
        idle()
        val restored =
            Robolectric.buildActivity(EditTextPlainActivity::class.java, intentOf(fileB))
                .setup(stateB)
        idle()
        val shown = restored.body.text.toString()
        restored.finishAndDestroy()

        assertEquals("B${big}b", shown)
        assertEquals(listOf<String>(), draftNames())
        assertEquals(0, notes().size)
    }

    /**
     * Fuzz: random lives of a file opened in the plain text editor: text typed, grown beyond what
     * the saved state keeps, shrunk below it, the editor recreated (rotation) or killed and
     * restored, the file saved. The text shown is always the last one, the file holds the text of
     * the last saving, no note is created, and once the editor is closed no file of the cache is
     * left.
     */
    @Test
    fun `random lives of the plain text editor keep the text and leave no file in the cache`() {
        val failures = mutableListOf<String>()
        var killsWithDraft = 0
        for (seed in 0 until 10) {
            val random = Random(seed)
            val file = File(context.cacheDir, "plain$seed.txt").apply { writeText("Fichier $seed") }
            val intent = intentOf(file)
            var controller =
                Robolectric.buildActivity(EditTextPlainActivity::class.java, intent).setup()
            idle()
            var expected = "Fichier $seed"
            var savedText = expected
            val steps = mutableListOf<String>()
            for (step in 0 until random.nextInt(2, 7)) {
                // One seed in three starts with a big text, then the process killed: the text is
                // kept in the cache
                val op = if (seed % 3 == 0 && step < 2) listOf(1, 4)[step] else random.nextInt(6)
                when (op) {
                    0 -> {
                        controller.body.text.append(" mot")
                        expected += " mot"
                        steps += "type"
                    }
                    1 -> {
                        controller.body.text.append(big)
                        expected += big
                        steps += "type big"
                    }
                    2 -> {
                        val keep = minOf(expected.length, random.nextInt(1, 40))
                        controller.body.text.delete(keep, controller.body.text.length)
                        expected = expected.take(keep)
                        steps += "shrink to $keep"
                    }
                    3 -> {
                        controller.recreate()
                        idle()
                        steps += "recreate"
                    }
                    4 -> {
                        if (expected.length > EditTextPlainActivity.MAX_TEXT_IN_SAVED_STATE) {
                            killsWithDraft++
                        }
                        controller = controller.killAndRestore(intent)
                        steps += "kill"
                    }
                    else -> {
                        controller.save()
                        savedText = expected
                        steps += "save"
                    }
                }
                val shown = controller.body.text.toString()
                if (shown != expected) {
                    failures +=
                        "seed $seed $steps: shown ${shown.length} characters " +
                            "'${shown.take(30)}', expected ${expected.length} '${expected.take(30)}'"
                    break
                }
            }
            controller.finishAndDestroy()
            val written = file.readText()
            if (written != savedText) {
                failures +=
                    "seed $seed $steps: file of ${written.length}, saved ${savedText.length}"
            }
            if (draftNames().isNotEmpty())
                failures += "seed $seed $steps: drafts left ${draftNames()}"
            if (notes().isNotEmpty()) failures += "seed $seed $steps: ${notes().size} notes"
            drafts().deleteRecursively()
        }
        assertEquals(
            "${failures.size} failures:\n" + failures.take(5).joinToString("\n"),
            0,
            failures.size,
        )
        // The text kept in the cache, not only in the saved state
        assertTrue("$killsWithDraft kills with a big text", killsWithDraft >= 2)
    }

    /**
     * A provider of files: "wt" truncates or is refused (FileNotFoundException,
     * IllegalArgumentException) or ignores its "t", "w" never truncates (as the documentation of
     * ContentResolver.openOutputStream allows), by the authority it is set up for.
     */
    class ModesProvider : ContentProvider() {
        override fun onCreate() = true

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
            val kind = uri.authority!!.substringAfterLast('.')
            if (mode == "wt") {
                when (kind) {
                    "fnfe" -> throw FileNotFoundException("Unsupported mode: $mode")
                    "iae" -> throw IllegalArgumentException("Unsupported mode: $mode")
                }
            }
            val file = File(context!!.cacheDir, uri.lastPathSegment!!)
            val fileMode =
                if (mode == "w" || (mode == "wt" && kind == "ignoret"))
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

    /**
     * Fuzz of the writing of the file (ContentResolver.writeWhole): random texts (empty, multibyte,
     * shorter, longer or as long as the former content) written through each provider: the file
     * holds the text, nothing of the former content after it.
     */
    @Test
    fun `random texts written over a file through any provider leave only the text`() {
        val kinds = listOf("wt", "fnfe", "iae", "ignoret")
        kinds.forEach {
            Robolectric.setupContentProvider(ModesProvider::class.java, "com.klaver.notes.test.$it")
        }
        val failures = mutableListOf<String>()
        val pieces = listOf("a", "é", "😀", "\n", "\r\n", "中", " ", "\u0000")
        for (seed in 0 until 400) {
            val random = Random(seed)
            fun text() = buildString {
                repeat(random.nextInt(0, if (random.nextBoolean()) 20 else 3000)) {
                    append(pieces.random(random))
                }
            }
            val kind = kinds[seed % kinds.size]
            val before = text()
            val file = File(context.cacheDir, "w$seed.txt").apply { writeText(before) }
            val after = text()
            context.contentResolver.writeWhole(
                Uri.parse("content://com.klaver.notes.test.$kind/${file.name}"),
                after.toByteArray(),
            )
            val written = file.readBytes()
            if (!written.contentEquals(after.toByteArray())) {
                failures +=
                    "seed $seed $kind: ${before.toByteArray().size} bytes, then " +
                        "${after.toByteArray().size} written: file of ${written.size}"
            }
            file.delete()
        }
        assertTrue(
            "${failures.size} failures:\n" + failures.take(5).joinToString("\n"),
            failures.isEmpty(),
        )
    }
}
