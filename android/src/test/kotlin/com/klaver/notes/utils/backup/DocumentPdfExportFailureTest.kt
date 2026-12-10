package com.klaver.notes.utils.backup

import android.app.Application
import android.net.Uri
import android.view.ContextThemeWrapper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.android.material.R as MaterialR
import com.klaver.notes.R
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.imports.google.GoogleKeepImporterTest.Companion.createBaseNote
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.getQuantityString
import com.klaver.notes.presentation.viewmodel.ExportMimeType
import com.klaver.notes.presentation.viewmodel.edit.EditActivityViewModel
import com.klaver.notes.presentation.viewmodel.main.fragment.NotesFragmentViewModel
import com.klaver.notes.presentation.viewmodel.preference.DocumentExportQuality
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.utils.getCurrentFilesDirectory
import com.klaver.notes.utils.getCurrentImagesDirectory
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowToast

/**
 * Anomaly A7 of sous-étape 21b (`archive/document-scanning`): the PDF of a document with a page
 * that can't be read (an imported PDF damaged), exported by the menu of its editor (⋮, Export…,
 * PDF) or by the selection of the list (Export, PDF), said "Something went wrong" and left an empty
 * file in the folder chosen. As the screen "Export" of the document: the user is told that a page
 * could not be read, and nothing is left.
 */
@RunWith(AndroidJUnit4::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class DocumentPdfExportFailureTest {

    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val fixtures = File("../scan-core/src/pdfboxTest/assets/documentpdf")
    private val store = ViewModelStore()
    private lateinit var preferences: NotesPreferences
    private lateinit var database: NotesDatabase
    private lateinit var output: File

    @Before
    fun setUp() {
        FakeAndroidKeyStore.setup
        NotesPreferences.clearInstance()
        NotesDatabase.clearInstance()
        preferences = NotesPreferences.getInstance(application)
        // No OpenCV under Robolectric: the high quality takes the pages as they are, without it
        preferences.documentExportQuality.save(DocumentExportQuality.HIGH)
        database =
            Room.inMemoryDatabaseBuilder(application, NotesDatabase::class.java)
                .allowMainThreadQueries()
                .build()
                .also { NotesDatabase.postInstance(it) }
        output = File(application.filesDir, "document-pdf-failure").apply { mkdirs() }
        ShadowToast.reset()
    }

    @After
    fun tearDown() {
        store.clear()
        database.close()
        NotesDatabase.clearInstance()
        NotesPreferences.clearInstance()
        output.deleteRecursively()
        listOf(application.getCurrentImagesDirectory(), application.getCurrentFilesDirectory())
            .forEach { it.listFiles()?.forEach(File::delete) }
    }

    /** A page of a photo, then an imported PDF whose file is not a PDF. */
    private fun documentWithAnUnreadablePage(): BaseNote {
        File(fixtures, "page-color.jpg")
            .copyTo(File(application.getCurrentImagesDirectory(), "page.jpg"), true)
        File(application.getCurrentFilesDirectory(), "broken.pdf").writeText("not a PDF at all")
        return createBaseNote(type = Type.DOCUMENT, title = "Essai 21b B")
            .copy(
                pages =
                    listOf(
                        NotePage(
                            id = "page".padEnd(32, '0'),
                            original = NoteFile("photo.jpg"),
                            processed = "page.jpg",
                        ),
                        NotePage(
                            id = "pdf".padEnd(32, '0'),
                            kind = NotePageKind.PDF,
                            original = NoteFile("broken.pdf", "import.pdf", "application/pdf"),
                            pageCount = 4,
                        ),
                    )
            )
    }

    /** The document created by the picker of the system, empty, as the picker leaves it. */
    private fun created(name: String) = File(output, name).apply { createNewFile() }

    @Test
    fun theMenuOfTheEditorSaysAPageCantBeReadAndLeavesNoFile() {
        val document = created("Essai 21b B.pdf")
        val model = EditActivityViewModel(application, preferences, SavedStateHandle())
        model.selectedExportMimeType = ExportMimeType.PDF

        model.exportNoteToFile(
            Uri.fromFile(document),
            documentWithAnUnreadablePage(),
            View(application),
        )
        waitFor { ShadowToast.getLatestToast() != null }

        assertThat(ShadowToast.getTextOfLatestToast())
            .isEqualTo(application.getString(R.string.export_unreadable_page))
        assertThat(document).doesNotExist()
    }

    @Test
    fun theSelectionOfTheListSaysAPageCantBeReadAndLeavesNoFile() {
        val note = documentWithAnUnreadablePage()
        val id = runBlocking { database.getBaseNoteDao().insert(note) }
        val model = notesModel()
        model.actionMode.add(id, note.copy(id = id))
        model.prepareExport(ExportMimeType.PDF)
        val document = created("Essai 21b B.pdf")

        model.exportSelectedNoteToFile(Uri.fromFile(document), View(application))
        waitFor { ShadowToast.getLatestToast() != null }

        assertThat(ShadowToast.getTextOfLatestToast())
            .isEqualTo(application.getString(R.string.export_unreadable_page))
        assertThat(document).doesNotExist()
    }

    @Test
    fun severalDocumentsToAFolderSayWhichPdfCantBeMade() {
        val broken = documentWithAnUnreadablePage()
        val good = goodDocument()
        val dao = database.getBaseNoteDao()
        val ids = runBlocking { listOf(dao.insert(good), dao.insert(broken)) }
        val model = notesModel()
        model.actionMode.add(ids[0], good.copy(id = ids[0]))
        model.actionMode.add(ids[1], broken.copy(id = ids[1]))
        model.prepareExport(ExportMimeType.PDF)
        val snackbarParent = FrameLayout(ContextThemeWrapper(application, R.style.AppTheme))

        model.exportSelectedNotesToFolder(Uri.fromFile(output), snackbarParent)
        waitFor { snackbarText(snackbarParent) != null || ShadowToast.getLatestToast() != null }

        assertThat(ShadowToast.getTextOfLatestToast()).isNull()
        assertThat(snackbarText(snackbarParent))
            .contains("Exported 1 Note")
            .contains(application.getQuantityString(R.plurals.document_pdfs_not_made, 1))
        assertThat(output.list()!!.toList()).containsExactly("Bail.pdf")
    }

    /**
     * A8 of 21b: the export of a document to Markdown whose PDF can't be made said it by a toast,
     * over the snackbar of the export, and cut: one snackbar says both, none of it cut.
     */
    @Test
    fun theMarkdownOfADocumentWithoutItsPdfSaysBothInOneSnackbar() {
        val model = EditActivityViewModel(application, preferences, SavedStateHandle())
        model.selectedExportMimeType = ExportMimeType.MD
        val snackbarParent = FrameLayout(ContextThemeWrapper(application, R.style.AppTheme))

        model.exportNoteToFolder(
            Uri.fromFile(output),
            documentWithAnUnreadablePage(),
            snackbarParent,
        )
        waitFor { snackbarText(snackbarParent) != null }
        // A toast, if one comes, comes on the main thread next to the snackbar
        ShadowLooper.idleMainLooper()

        assertThat(ShadowToast.getTextOfLatestToast()).isNull()
        val text = snackbarParent.snackbarTextView()!!
        assertThat(text.text.toString())
            .contains("Exported 1 Note")
            .contains(application.getQuantityString(R.plurals.document_pdfs_not_made, 1))
        assertThat(text.maxLines).isGreaterThanOrEqualTo(4)
        assertThat(output.list()!!.toList()).containsExactly("Essai 21b B.md")
    }

    /** A document of one page, whose PDF is made. */
    private fun goodDocument(): BaseNote {
        File(fixtures, "page-color.jpg")
            .copyTo(File(application.getCurrentImagesDirectory(), "good.jpg"), true)
        return createBaseNote(type = Type.DOCUMENT, title = "Bail")
            .copy(
                pages =
                    listOf(
                        NotePage(
                            id = "good".padEnd(32, '0'),
                            original = NoteFile("photo-good.jpg"),
                            processed = "good.jpg",
                        )
                    )
            )
    }

    private fun ViewGroup.snackbarTextView(): TextView? {
        for (index in 0 until childCount) {
            val child = getChildAt(index)
            if (child is TextView && child.id == MaterialR.id.snackbar_text) return child
            if (child is ViewGroup)
                child.snackbarTextView()?.let {
                    return it
                }
        }
        return null
    }

    private fun snackbarText(parent: ViewGroup) = parent.snackbarTextView()?.text?.toString()

    private fun notesModel() =
        ViewModelProvider(
            store,
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T =
                    NotesFragmentViewModel(application, preferences, SavedStateHandle()) as T
            },
        )[NotesFragmentViewModel::class.java]

    /** The PDF of a document is made on another thread, then ends on the main one. */
    private fun waitFor(done: () -> Boolean) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20)
        while (!done() && System.nanoTime() < deadline) {
            ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS)
            Thread.sleep(20)
        }
        ShadowLooper.idleMainLooper()
    }
}
