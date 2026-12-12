package com.klaver.notes.presentation.activity.note

import android.app.Application
import android.content.ContextWrapper
import android.content.Intent
import android.provider.Settings
import android.view.View
import android.widget.EditText
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.klaver.notes.R
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.document.DocumentPages
import com.klaver.notes.data.document.ocr.OcrImage
import com.klaver.notes.data.document.ocr.PageTextReader
import com.klaver.notes.data.document.ocr.TextReading
import com.klaver.notes.data.document.ocr.TextRecognizer
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Type
import com.klaver.notes.data.sync.AndroidSyncStore
import com.klaver.notes.data.sync.NotesBeingEdited
import com.klaver.notes.di.scanModule
import com.klaver.notes.presentation.view.note.document.PageStatus
import com.klaver.notes.presentation.view.note.document.PageText
import com.klaver.notes.presentation.view.note.document.PageTextSearch
import com.klaver.notes.presentation.view.note.document.PageWork
import com.klaver.notes.presentation.view.note.document.firstPageNumbers
import com.klaver.notes.presentation.view.note.document.languageNames
import com.klaver.notes.presentation.view.note.document.pageStatus
import com.klaver.notes.presentation.view.note.document.recognizedLanguages
import com.klaver.notes.presentation.view.note.document.recognizedTexts
import com.klaver.notes.presentation.viewmodel.preference.EditAction
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.PageTextContent
import com.klaver.notes.shared.model.PageTextFile
import com.klaver.notes.shared.model.PageTextOrigin
import com.klaver.notes.shared.model.PageTextRef
import com.klaver.notes.shared.model.PageTextWrite
import com.klaver.notes.shared.model.PageWord
import com.klaver.notes.shared.sync.engine.MemorySyncStore
import com.klaver.notes.shared.sync.engine.Outgoing
import com.klaver.notes.shared.sync.engine.SyncSession
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.FakeBiometricAuthenticator
import com.klaver.notes.test.context
import com.klaver.notes.test.koinOnThisApplication
import com.klaver.notes.test.unstickComposeUiDispatchers
import com.klaver.notes.utils.editor
import com.klaver.notes.utils.getCurrentFilesDirectory
import com.klaver.notes.utils.getCurrentImagesDirectory
import com.klaver.notes.utils.getOpenNoteIntent
import com.klaver.notes.utils.security.AuthenticatorProvider
import com.klaver.notes.utils.security.HiddenNotes
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.koin.core.context.loadKoinModules
import org.koin.dsl.module
import org.robolectric.Robolectric
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowLooper

/**
 * The editor of a document (sous-étape 09, design M5): it opens from every point that opens a
 * document, shows its pages and what changes them, writes the pages at once and merges the save of
 * its text with what was written meanwhile (never over it), and keeps the actions of the notes
 * (archive, bin, hiding, deleting for good). The phone is the real editor over the real database;
 * the computer, when there is one, a device in memory talking message by message.
 */
@RunWith(AndroidJUnit4::class)
@Config(
    manifest = Config.NONE,
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class DocumentEditorTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }

        private const val PHONE = "phone000000000000000000000000001"
        private const val COMPUTER = "computer000000000000000000000002"

        private fun sha256(content: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(content).joinToString("") {
                "%02x".format(it)
            }
    }

    /** The application the editor reads its files with (Koin keeps the first one of the JVM). */
    private val appContext: ContextWrapper
        get() = GlobalContext.getOrNull()?.getOrNull<Application>() ?: context

    private val database: NotesDatabase
        get() = com.klaver.notes.test.database

    private val images
        get() = appContext.getCurrentImagesDirectory()!!

    private val files
        get() = appContext.getCurrentFilesDirectory()!!

    private val documents
        get() = DocumentPages(appContext, database)

    private lateinit var phone: AndroidSyncStore
    private val computer = MemorySyncStore("computer-database", ::sha256)
    private lateinit var onPhone: SyncSession
    private lateinit var onComputer: SyncSession
    private val toComputer = ArrayDeque<Outgoing>()
    private val toPhone = ArrayDeque<Outgoing>()
    private var editor: ActivityController<out EditActivity>? = null
    private val authenticator = FakeBiometricAuthenticator()

    @Before
    fun setUp() {
        // The dispatcher of Compose left waiting by a test before (see ComposeUiDispatcherTest)
        unstickComposeUiDispatchers()
        koinOnThisApplication()
        NotesBeingEdited.clear()
        AuthenticatorProvider.instance = authenticator
        HiddenNotes.lock()
        phone = AndroidSyncStore(context, database)
        phone.prepare()
        onPhone = SyncSession(phone, PHONE, COMPUTER, { 5_000L })
        onComputer = SyncSession(computer, COMPUTER, PHONE, { 5_000L })
        NotesBeingEdited.addListener(givenBack)
    }

    private val givenBack: () -> Unit = { onPhone.localChanged() }

    @After
    fun tearDown() {
        editor?.let { if (!it.get().isDestroyed) it.pause().stop().destroy() }
        idle()
        NotesBeingEdited.removeListener(givenBack)
        AuthenticatorProvider.reset()
        HiddenNotes.lock()
        runBlocking(Dispatchers.IO) { database.clearAllTables() }
        listOf(images, files).forEach { folder -> folder.listFiles()?.forEach { it.delete() } }
    }

    /** Lets the editor run: its reads and saves on Dispatchers.IO, then the main thread. */
    private fun idle(times: Int = 4) {
        repeat(times) {
            ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS)
            Thread.sleep(60)
        }
        ShadowLooper.idleMainLooper()
    }

    private fun deliver(queue: ArrayDeque<Outgoing>, session: SyncSession): Boolean {
        val outgoing = queue.removeFirstOrNull() ?: return false
        session.receive(outgoing.text)
        outgoing.bytes?.let(session::receive)
        return true
    }

    private fun synchronise() {
        onPhone.localChanged()
        onComputer.localChanged()
        var steps = 0
        while (true) {
            var moved = false
            while (true) toComputer.addLast(onPhone.nextOutgoing() ?: break).also { moved = true }
            while (deliver(toComputer, onComputer)) moved = true
            while (true) toPhone.addLast(onComputer.nextOutgoing() ?: break).also { moved = true }
            while (deliver(toPhone, onPhone)) moved = true
            if (!moved) break
            check(++steps < 10_000) { "The devices never stop talking" }
        }
        assertNull(onPhone.failure)
        assertNull(onComputer.failure)
    }

    private fun document(title: String, body: String = "", hidden: Boolean = false) =
        BaseNote(
            id = 0,
            type = Type.DOCUMENT,
            folder = Folder.NOTES,
            color = BaseNote.COLOR_DEFAULT,
            title = title,
            pinned = false,
            timestamp = 1_000,
            modifiedTimestamp = 2_000,
            labels = emptyList(),
            body = body,
            spans = emptyList(),
            items = emptyList(),
            images = emptyList(),
            files = emptyList(),
            audios = emptyList(),
            reminders = emptyList(),
            viewMode = NoteViewMode.EDIT,
            isPinnedToStatus = false,
            hidden = hidden,
        )

    /** A page scanned: its photo and the page made from it, among the images. */
    private fun scan(number: Int): NotePage {
        File(images, "original$number.jpg").writeBytes(ByteArray(3_000) { (it * number).toByte() })
        File(images, "processed$number.jpg").writeBytes(ByteArray(1_000) { (it + number).toByte() })
        return NotePage(
            id = "page$number".padEnd(32, '0'),
            original = NoteFile("original$number.jpg", "IMG_$number.jpg", "image/jpeg"),
            processed = "processed$number.jpg",
        )
    }

    private fun text(words: String, languages: String = "fra") =
        PageTextFile(
            engine = "test",
            languages = languages,
            timestamp = 5,
            pages = listOf(PageTextContent(text = words)),
        )

    private fun create(note: BaseNote, pages: List<NotePage>): Long = runBlocking {
        documents.create(note.copy(pages = pages))
    }

    private fun stored(id: Long) = runBlocking(Dispatchers.IO) { database.getBaseNoteDao().get(id) }

    private fun open(id: Long): EditDocumentActivity {
        val controller =
            Robolectric.buildActivity(
                    EditDocumentActivity::class.java,
                    Intent(context, EditDocumentActivity::class.java)
                        .putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, id),
                )
                .setup()
        editor = controller
        idle()
        return controller.get()
    }

    private fun close() {
        editor!!.get().finish()
        idle()
        editor!!.pause().stop().destroy()
        idle()
    }

    private val EditActivity.body: EditText
        get() = findViewById(R.id.EnterBody)

    private val EditActivity.handler: NoteActionHandler
        get() = this.actionHandler

    private fun EditDocumentActivity.shownPageIds() = noteModel.shownPages.value.map { it.id }

    // ---------------------------------------------------------------------------------------
    // Opening
    // ---------------------------------------------------------------------------------------

    @Test
    fun `a document opens in the editor of the documents, a note and a list in theirs`() {
        assertEquals(EditDocumentActivity::class.java, Type.DOCUMENT.editor)
        assertEquals(EditNoteActivity::class.java, Type.NOTE.editor)
        assertEquals(EditListActivity::class.java, Type.LIST.editor)
        // Notifications of the reminders and of the pin, lock screen of a widget
        assertEquals(
            EditDocumentActivity::class.java.name,
            context.getOpenNoteIntent(7, Type.DOCUMENT).component?.className,
        )
    }

    @Test
    fun `a document opens with its pages, its title and its text`() {
        val pages = listOf(scan(1), scan(2))
        val id = create(document("Bail", "Signé le 3 octobre"), pages)

        val activity = open(id)

        assertEquals(pages.map { it.id }, activity.shownPageIds())
        assertEquals("Signé le 3 octobre", activity.body.text.toString())
        assertEquals("Bail", activity.findViewById<EditText>(R.id.EnterTitle).text.toString())
        assertFalse("nothing to save: not held", id in NotesBeingEdited)
    }

    /** D27: the editor of the documents never makes a document of a note. */
    @Test
    fun `a note opened in the editor of the documents stays a note`() {
        val id =
            runBlocking(Dispatchers.IO) {
                database.getBaseNoteDao().insert(document("Courses").copy(type = Type.NOTE))
            }
        val activity = open(id)
        activity.body.text.insert(0, "Pain")
        close()

        assertEquals(Type.NOTE to "Pain", stored(id)!!.let { it.type to it.body })
    }

    // ---------------------------------------------------------------------------------------
    // The text of the pages read while the editor is open (sous-étape 12, design M10 B)
    // ---------------------------------------------------------------------------------------

    /** Lets the editor run until [condition] holds. */
    private fun until(condition: () -> Boolean) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while (!condition()) {
            check(System.nanoTime() < deadline) { "Timed out" }
            idle(1)
        }
    }

    @Test
    fun `the text of the pages is read while the editor is open, what is typed is kept, Cancel stops it`() {
        val pages = listOf(scan(1), scan(2))
        val id = create(document("Facture"), pages)
        // Tesseract is a fake: each page waits for a permit, then gives its words
        val permits = Channel<Unit>(Channel.UNLIMITED)
        val recognizer =
            object : TextRecognizer {
                override suspend fun recognize(image: OcrImage, languages: List<String>) =
                    permits.receive().let {
                        PageTextContent(text = "Total 120 €", width = 10, height = 14)
                    }
            }
        // The wheel "reading the text" stands still: turning, it would keep the looper busy for
        // ever
        Settings.Global.putFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            0f,
        )
        val reader =
            PageTextReader(
                appContext,
                NotesDatabase.getDatabase(appContext),
                recognizer,
                languages = { listOf("fra") },
                settleMillis = 0,
            )
        loadKoinModules(module { single { reader } })
        try {
            val activity = open(id)
            activity.body.text.insert(0, "Payée")
            idle()
            assertTrue("text not saved yet: held", id in NotesBeingEdited)

            runBlocking { reader.look() }
            until { activity.pageWork.value[pages[0].id] == PageWork.READING }
            assertEquals(TextReading(0, 2), activity.textReading.value)

            permits.trySend(Unit)
            // Written on behalf of the editor while it holds the note, then shown by it
            until { activity.noteModel.shownPages.value[0].text != null }
            until { activity.pageWork.value[pages[1].id] == PageWork.READING }
            assertEquals(TextReading(1, 2), activity.textReading.value)
            assertEquals("Payée", activity.body.text.toString())

            activity.cancelReading()
            runBlocking { withTimeout(10_000) { reader.awaitIdle() } }
            until { activity.textReading.value == null && activity.pageWork.value.isEmpty() }
            close()

            val saved = stored(id)!!
            assertEquals("Payée", saved.body)
            assertEquals("processed1.jpg", saved.pages[0].text?.source)
            assertNull("cancelled: not read", saved.pages[1].text)
        } finally {
            loadKoinModules(scanModule)
            Settings.Global.putFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            )
        }
    }

    // ---------------------------------------------------------------------------------------
    // Pages written at once, the save of the text merged with them
    // ---------------------------------------------------------------------------------------

    @Test
    fun `a page moved or deleted in the editor is written at once, the text not saved is kept`() {
        val pages = listOf(scan(1), scan(2), scan(3))
        val id = create(document("Facture"), pages)
        val activity = open(id)
        activity.body.text.insert(0, "Payée")
        idle()
        assertTrue("text not saved yet: held", id in NotesBeingEdited)

        activity.movePage(pages[2].id, 0)
        idle()
        assertEquals(
            listOf(pages[2], pages[0], pages[1]).map { it.id },
            stored(id)!!.pages.map { it.id },
        )
        assertEquals(listOf(pages[2], pages[0], pages[1]).map { it.id }, activity.shownPageIds())
        assertEquals("Payée", activity.body.text.toString())

        activity.deletePage(pages[0].id)
        idle()
        assertEquals(listOf(pages[2], pages[1]).map { it.id }, stored(id)!!.pages.map { it.id })
        assertFalse(File(images, "processed1.jpg").exists())
        assertFalse(File(images, "original1.jpg").exists())
        assertEquals(listOf(pages[2], pages[1]).map { it.id }, activity.shownPageIds())

        close()
        val saved = stored(id)!!
        assertEquals("Payée", saved.body)
        assertEquals(Type.DOCUMENT, saved.type)
        assertEquals(listOf(pages[2], pages[1]).map { it.id }, saved.pages.map { it.id })
    }

    /**
     * Pages added while the editor has a text not saved yet (the scan of 10 adds them through
     * DocumentPages, as soon as each photo is taken): the save of the editor merges with them, it
     * never writes its own pages over them (NoteModel.write).
     */
    @Test
    fun `the save of the text merges with pages written meanwhile`() {
        val id = create(document("Relevé"), listOf(scan(1)))
        val activity = open(id)
        activity.body.text.insert(0, "Mars")
        idle()

        // Written without the editor knowing: only the database has it
        runBlocking { documents.add(id, listOf(scan(2))) }
        assertEquals(listOf(scan(1).id), activity.noteModel.getBaseNote().pages.map { it.id })
        runBlocking { activity.saveNote() }
        idle()

        val saved = stored(id)!!
        assertEquals("Mars", saved.body)
        assertEquals(listOf(scan(1).id, scan(2).id), saved.pages.map { it.id })
        // And the editor shows them
        assertEquals(listOf(scan(1).id, scan(2).id), activity.shownPageIds())
    }

    /** Closed at once after a page was added: never taken for an empty document, never deleted. */
    @Test
    fun `a new document closed just after its first page was added is kept with it`() {
        val controller =
            Robolectric.buildActivity(
                    EditDocumentActivity::class.java,
                    Intent(context, EditDocumentActivity::class.java),
                )
                .setup()
        editor = controller
        idle()
        val activity = controller.get()
        val id = activity.noteModel.id
        assertEquals(Type.DOCUMENT, stored(id)!!.type)

        runBlocking { documents.add(id, listOf(scan(1))) }
        activity.finish()
        idle()

        assertEquals(listOf(scan(1).id), stored(id)?.pages?.map { it.id })
    }

    @Test
    fun `a new document left empty is not kept`() {
        val controller =
            Robolectric.buildActivity(
                    EditDocumentActivity::class.java,
                    Intent(context, EditDocumentActivity::class.java),
                )
                .setup()
        editor = controller
        idle()
        controller.get().finish()
        idle()

        assertEquals(0, runBlocking(Dispatchers.IO) { database.getBaseNoteDao().getAll() }.size)
    }

    // ---------------------------------------------------------------------------------------
    // What changes the document while it is open
    // ---------------------------------------------------------------------------------------

    @Test
    fun `a version received from the computer is shown at once, its pages included`() {
        val pages = listOf(scan(1), scan(2))
        val id = create(document("Assurance", "Contrat"), pages)
        synchronise()
        val identity = runBlocking { database.getSyncDao().getNoteSync(id)!!.syncId }
        val activity = open(id)

        // The computer removes the first page and renames the document
        val held = computer.note(identity)!!
        computer.put(
            identity,
            held.copy(
                title = "Assurance habitation",
                pages = held.pages.drop(1),
                modifiedTimestamp = 30_000,
            ),
        )
        synchronise()
        idle()

        assertEquals(listOf(pages[1].id), activity.shownPageIds())
        assertEquals(
            "Assurance habitation",
            activity.findViewById<EditText>(R.id.EnterTitle).text.toString(),
        )
        assertEquals("Contrat", activity.body.text.toString())
        assertFalse(id in NotesBeingEdited)
    }

    /**
     * Received while the editor has a text not saved yet: the version waits (the editor holds the
     * note), then is merged when the editor saves; both are kept, on both devices.
     */
    @Test
    fun `a version received while the text is being written is merged with it`() {
        val pages = listOf(scan(1), scan(2))
        val id = create(document("Assurance"), pages)
        synchronise()
        val identity = runBlocking { database.getSyncDao().getNoteSync(id)!!.syncId }
        val activity = open(id)
        activity.body.text.insert(0, "Résilié")
        idle()

        val held = computer.note(identity)!!
        computer.put(identity, held.copy(pages = held.pages.reversed(), modifiedTimestamp = 30_000))
        synchronise()
        idle()
        // Held: not written yet, the editor shows its own
        assertEquals(pages.map { it.id }, stored(id)!!.pages.map { it.id })

        close()
        synchronise()
        idle()

        val saved = stored(id)!!
        assertEquals("Résilié", saved.body)
        assertEquals(pages.reversed().map { it.id }, saved.pages.map { it.id })
        assertEquals("Résilié", computer.note(identity)!!.body)
        assertEquals(pages.reversed().map { it.id }, computer.note(identity)!!.pages.map { it.id })
    }

    /** The text read in the background (OCR of 12) shows up in the open editor. */
    @Test
    fun `a text read from a page in the background is shown by the open editor`() {
        val page = scan(1)
        val id = create(document("Facture"), listOf(page))
        val activity = open(id)

        val written = runBlocking {
            documents.writeText(id, page.id, page.fingerprint, text("Électricité"))
        }
        assertEquals(PageTextWrite.WRITTEN, written)
        idle()

        val shown = activity.noteModel.shownPages.value.single()
        assertEquals(page.fingerprint, shown.text?.source)
        assertFalse(shown.needsText)
    }

    /**
     * A2 of 21b (Q3 answered: yes): the search of the bar of a document counts and highlights the
     * text read from its pages too, unfolded, after the results of its text.
     */
    @Test
    fun `the search of a document finds the text read from its pages`() {
        val first = scan(1)
        val second = scan(2)
        val id = create(document("Bail", "Bail de location"), listOf(first, second))
        runBlocking {
            documents.writeText(id, first.id, first.fingerprint, text("Location meublée"))
            documents.writeText(id, second.id, second.fingerprint, text("Pamplemousse, location"))
        }
        val activity = open(id)
        until { activity.pageTexts.value.size == 2 }
        assertFalse(activity.recognizedTextUnfolded.value)

        activity.startSearch()
        activity.findViewById<EditText>(R.id.EnterSearchKeyword).setText("location")
        idle()

        assertEquals("1/3", activity.findViewById<TextView>(R.id.SearchResults).text.toString())
        assertTrue(activity.recognizedTextUnfolded.value)
        // The first result is in the text of the document
        assertEquals(PageTextSearch("location", selected = null), activity.pageTextSearch.value)
        // The two next ones in the text read from the pages, in their order
        activity.selectSearchResult(1)
        assertEquals(0, activity.pageTextSearch.value?.selected)
        activity.selectSearchResult(2)
        assertEquals(1, activity.pageTextSearch.value?.selected)

        // A word only on a page
        activity.findViewById<EditText>(R.id.EnterSearchKeyword).setText("pamplemousse")
        idle()
        assertEquals("1/1", activity.findViewById<TextView>(R.id.SearchResults).text.toString())
        assertEquals(0, activity.pageTextSearch.value?.selected)

        // The search ended: nothing highlighted
        activity.findViewById<EditText>(R.id.EnterSearchKeyword).setText("")
        idle()
        assertNull(activity.pageTextSearch.value)
    }

    /**
     * The text read from the pages shows their readable lines only: a word of a line it hides,
     * found by the search of the bar, shows every line (the results counted and highlighted are
     * those of the whole text). A word of a readable line doesn't.
     */
    @Test
    fun `a word of a hidden line found by the search shows every line of the pages`() {
        val page = scan(1)
        val id = create(document("Physique"), listOf(page))
        runBlocking {
            documents.writeText(
                id,
                page.id,
                page.fingerprint,
                PageTextFile(
                    pages =
                        listOf(
                            PageTextContent(
                                text = "Cours de physique\nat Lidox jee | Ces (c) ~ — =",
                                words =
                                    "Cours de physique at Lidox Ces (c)".split(' ').map {
                                        PageWord(it, 0, 0, 1, 1)
                                    },
                            )
                        )
                ),
            )
        }
        val activity = open(id)
        until { activity.pageTexts.value.size == 1 }
        activity.startSearch()
        activity.findViewById<EditText>(R.id.EnterSearchKeyword).setText("physique")
        idle()
        assertEquals("1/1", activity.findViewById<TextView>(R.id.SearchResults).text.toString())
        assertFalse("a readable line", activity.recognizedTextShowsAll.value)

        activity.findViewById<EditText>(R.id.EnterSearchKeyword).setText("Lidox")
        idle()
        assertEquals("1/1", activity.findViewById<TextView>(R.id.SearchResults).text.toString())
        assertTrue("a hidden line", activity.recognizedTextShowsAll.value)
        assertEquals(0, activity.pageTextSearch.value?.selected)
    }

    /**
     * 21b, A11: opened from a search of the list, the editor scrolls to the result at the very end
     * of the text read from the pages, as far as it can; the keyboard of the search then opens and
     * shrinks the screen: the result, under the keyboard, is scrolled back into view.
     */
    @Test
    fun `opened from a search, the result at the end of the pages stays in view when the keyboard opens`() {
        val first = scan(1)
        val last = scan(2)
        val id = create(document(""), listOf(first, last))
        runBlocking {
            val long = (1..60).joinToString("\n") { "Ligne $it de la page trois, sans le mot." }
            documents.writeText(id, first.id, first.fingerprint, text(long))
            documents.writeText(id, last.id, last.fingerprint, text("Montant 640 euros"))
        }
        val controller =
            Robolectric.buildActivity(
                    EditDocumentActivity::class.java,
                    Intent(context, EditDocumentActivity::class.java)
                        .putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, id)
                        .putExtra(EditActivity.EXTRA_INITIAL_SEARCH_QUERY, "Montant"),
                )
                .setup()
        editor = controller
        val activity = controller.get()
        until { activity.pageTextSearch.value?.selected == 0 }
        idle()
        val scroll = activity.findViewById<View>(R.id.ScrollView)
        assertFalse("at the end before the keyboard", scroll.canScrollVertically(1))

        // The keyboard opens: the bottom bar pads itself with it (as it does with the insets of
        // the window, which Robolectric doesn't give), the content ends above the bar
        activity.findViewById<View>(R.id.BottomAppBarLayout).apply {
            setPadding(paddingLeft, paddingTop, paddingRight, paddingBottom + 900)
        }
        idle()
        assertTrue("the screen shrank", scroll.canScrollVertically(-1))
        assertFalse(
            "the end of the pages, under the keyboard, is scrolled back into view",
            scroll.canScrollVertically(1),
        )

        // The user scrolls back to the top, then the keyboard closes: the editor stays there
        val now = android.os.SystemClock.uptimeMillis()
        activity.dispatchTouchEvent(
            android.view.MotionEvent.obtain(
                now,
                now,
                android.view.MotionEvent.ACTION_DOWN,
                500f,
                900f,
                0,
            )
        )
        activity.dispatchTouchEvent(
            android.view.MotionEvent.obtain(
                now,
                now + 50,
                android.view.MotionEvent.ACTION_CANCEL,
                500f,
                900f,
                0,
            )
        )
        scroll.scrollTo(0, 0)
        activity.findViewById<View>(R.id.BottomAppBarLayout).apply {
            setPadding(paddingLeft, paddingTop, paddingRight, paddingBottom - 900)
        }
        idle()
        assertEquals("left where the user scrolled", 0, scroll.scrollY)
    }

    // ---------------------------------------------------------------------------------------
    // The actions of the notes
    // ---------------------------------------------------------------------------------------

    private fun act(id: Long, action: EditAction) {
        val activity = open(id)
        activity.handler.handleAction(action)
        idle()
        editor!!.pause().stop().destroy()
        idle()
    }

    @Test
    fun `a document archived from its editor keeps its pages`() {
        val id = create(document("Bail"), listOf(scan(1)))
        act(id, EditAction.ARCHIVE)
        val saved = stored(id)!!
        assertEquals(Folder.ARCHIVED to Type.DOCUMENT, saved.folder to saved.type)
        assertEquals(listOf(scan(1).id), saved.pages.map { it.id })
    }

    @Test
    fun `a document put in the bin from its editor keeps its pages and their files`() {
        val id = create(document("Bail"), listOf(scan(1)))
        act(id, EditAction.DELETE)
        val saved = stored(id)!!
        assertEquals(Folder.DELETED to Type.DOCUMENT, saved.folder to saved.type)
        assertEquals(listOf(scan(1).id), saved.pages.map { it.id })
        assertTrue(File(images, "processed1.jpg").exists())
    }

    @Test
    fun `a document hidden from its editor keeps its pages`() {
        val id = create(document("Relevé"), listOf(scan(1)))
        act(id, EditAction.HIDE)
        val saved = stored(id)!!
        assertTrue(saved.hidden)
        assertEquals(Type.DOCUMENT, saved.type)
        assertEquals(listOf(scan(1).id), saved.pages.map { it.id })
    }

    @Test
    fun `a hidden document opens with the screen lock`() {
        val id = create(document("Relevé", hidden = true), listOf(scan(1)))
        val activity = open(id)
        assertFalse(activity.isFinishing)
        assertEquals(listOf(scan(1).id), activity.shownPageIds())
    }

    /** Found by its test first: deleted for good from its editor, its page files stayed. */
    @Test
    fun `a document deleted for good from its editor takes the files of its pages away`() {
        val page = scan(1)
        val id = create(document("Bail").copy(folder = Folder.DELETED), listOf(page))
        runBlocking { documents.writeText(id, page.id, page.fingerprint, text("Bail")) }
        val textFile = stored(id)!!.pages.single().text!!.file
        val activity = open(id)

        runBlocking { activity.noteModel.deleteBaseNote(checkAutoSave = false) }
        idle()

        assertNull(stored(id))
        assertFalse(File(images, "original1.jpg").exists())
        assertFalse(File(images, "processed1.jpg").exists())
        assertFalse(File(files, textFile).exists())
    }

    // ---------------------------------------------------------------------------------------
    // What the editor says of the pages
    // ---------------------------------------------------------------------------------------

    private val pdf =
        NotePage(
            id = "pdf".padEnd(32, '0'),
            kind = NotePageKind.PDF,
            original = NoteFile("contrat.pdf", "contrat-assurance.pdf", "application/pdf"),
            pageCount = 3,
            text = PageTextRef("pdf.json", "contrat.pdf"),
        )

    @Test
    fun `the pages of a PDF count each in the numbers of the pages`() {
        assertEquals(listOf(1, 2, 5), listOf(scan(1), pdf, scan(4)).firstPageNumbers())
    }

    @Test
    fun `the text read from the pages is in the order of the document, by page number`() {
        val image = scan(1).copy(text = PageTextRef("one.json", "processed1.jpg"))
        val texts =
            mapOf(
                "one.json" to text("Électricité", "fra+eng"),
                "pdf.json" to
                    PageTextFile(
                        pages =
                            listOf(
                                PageTextContent("Article 1", PageTextOrigin.PDF),
                                PageTextContent("", PageTextOrigin.PDF),
                                PageTextContent("Article 3", PageTextOrigin.PDF),
                            )
                    ),
            )
        assertEquals(
            listOf(
                PageText(1, "Électricité", PageTextOrigin.OCR),
                PageText(2, "Article 1", PageTextOrigin.PDF),
                PageText(4, "Article 3", PageTextOrigin.PDF),
            ),
            listOf(image, pdf).recognizedTexts(texts),
        )
        // The languages of the reading, not those of a PDF
        assertEquals(
            listOf("Français", "Anglais"),
            listOf(image, pdf).recognizedLanguages(texts, Locale.FRENCH),
        )
        assertEquals(listOf("French", "xyz"), languageNames("fra+xyz", Locale.ENGLISH))
    }

    @Test
    fun `the line under a page says what the phone does on it, else whether its text is to read again`() {
        val read = scan(1).copy(text = PageTextRef("t.json", "processed1.jpg"))
        val worked = read.copy(processed = "cropped.jpg")
        assertNull(pageStatus(scan(1), null))
        assertNull(pageStatus(read, null))
        assertEquals(PageStatus.TEXT_TO_READ_AGAIN, pageStatus(worked, null))
        assertEquals(PageStatus.READING, pageStatus(worked, PageWork.READING))
        assertEquals(PageStatus.PROCESSING, pageStatus(scan(1), PageWork.PROCESSING))
        // A PDF imported with pages without text (D36): its text is that of the PDF as it is,
        // only those pages are left to the OCR, nothing is to read "again" (sous-étape 13)
        val pdf =
            NotePage(
                id = "pdf".padEnd(32, '0'),
                kind = NotePageKind.PDF,
                original = NoteFile("c.pdf", "c.pdf", "application/pdf"),
                pageCount = 3,
                text = PageTextRef("p.json", "c.pdf", partial = true),
            )
        assertNull(pageStatus(pdf, null))
        assertEquals(PageStatus.READING, pageStatus(pdf, PageWork.READING))
    }
}
