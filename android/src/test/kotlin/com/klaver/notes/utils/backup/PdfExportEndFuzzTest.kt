package com.klaver.notes.utils.backup

import android.app.Application
import android.content.Context
import android.print.PdfPrintListener
import android.print.printPdf
import android.webkit.MimeTypeMap
import androidx.documentfile.provider.DocumentFile
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.view.misc.Progress
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.presentation.viewmodel.progress.ExportNotesProgress
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.utils.getExportedPath
import io.mockk.every
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlin.random.Random
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** First seed and number of rounds (raised by the long runs, never committed). */
const val PE_FIRST = 30_000
const val PE_ROUNDS = 200

/**
 * The end of an export to PDF (iteration 9, BUG-9-03, BUG-9-06, BUG-9-08), fuzzed: 1 to 8 notes
 * exported at once to a folder, each printed, failed while printing, failed while writing its file
 * (folder replaced meanwhile), or failed before printing (its file can't be created), the WebView
 * calling back in any order, sometimes twice for a note.
 *
 * Properties, for every combination and every order:
 * - the export ends once, exactly when the last note ends (never before, never again), as a success
 *   iff every note was printed;
 * - the progress counts the notes ended, never goes back, and is never written after the end (the
 *   dialog can't be cancelled);
 * - the folder holds exactly the PDF of each note printed, with its contents, under distinct names,
 *   and no empty or partial file; no temporary file is left in the cache;
 * - exported alone (no progress), a note ends once, its file chosen kept.
 *
 * The print is replaced by what it does ([printPdf] mocked, as in [PdfExportFailureTest]).
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36])
class PdfExportEndFuzzTest {

    private val application = ApplicationProvider.getApplicationContext<Application>()
    private lateinit var outputs: File

    private class Print(val file: DocumentFile, val html: String, val listener: PdfPrintListener)

    private val prints = mutableListOf<Print>()

    @Before
    fun setUp() {
        FakeAndroidKeyStore.setup
        NotesPreferences.clearInstance()
        // As on a device: a PDF file created by its type gets its extension
        shadowOf(MimeTypeMap.getSingleton()).addExtensionMimeTypeMapping("pdf", "application/pdf")
        outputs = File(application.filesDir, "pdf-export-end-fuzz").apply { mkdirs() }
        mockkStatic("android.print.PdfExtensionsKt")
        every { any<Context>().printPdf(any(), any(), any()) } answers
            {
                prints += Print(secondArg(), thirdArg(), arg(3))
            }
    }

    @After
    fun tearDown() {
        unmockkAll()
        outputs.deleteRecursively()
        application.getExportedPath().deleteRecursively()
        NotesPreferences.clearInstance()
    }

    private fun note(title: String, index: Int) =
        BaseNote(
            id = index.toLong(),
            type = Type.NOTE,
            folder = Folder.NOTES,
            color = BaseNote.COLOR_DEFAULT,
            title = title,
            pinned = false,
            timestamp = 0,
            modifiedTimestamp = 0,
            labels = listOf(),
            body = "MARK${index}END",
            spans = listOf(),
            items = listOf(),
            images = listOf(),
            files = listOf(),
            audios = listOf(),
            reminders = listOf(),
            viewMode = NoteViewMode.EDIT,
            isPinnedToStatus = false,
        )

    private val titles =
        listOf(
            "Courses",
            "Courses",
            "",
            "Note",
            "Été 2026",
            "x.pdf",
            "a b",
            "日本",
            "a/b",
            "Courses (1)",
        )

    private enum class Outcome {
        PRINTED,
        PRINT_FAILED,
        WRITE_FAILED,
    }

    private fun Print.index(): Int = Regex("MARK(\\d+)END").find(html)!!.groupValues[1].toInt()

    @Test
    fun `notes exported to a folder end once, at the last one, whatever the order and the failures`() {
        val failures = mutableListOf<String>()
        val seen = mutableMapOf<String, Int>()
        for (round in PE_FIRST until PE_FIRST + PE_ROUNDS) {
            val random = Random(round)
            prints.clear()
            val folder = File(outputs, "folder$round").apply { mkdirs() }
            val count = random.nextInt(1, 9)
            val notes = List(count) { note(titles.random(random), it) }
            val progress = MutableStateFlow<Progress?>(ExportNotesProgress(total = count))
            val counter = AtomicInteger(0)
            val failed = AtomicInteger(0)
            val ends = mutableListOf<String>()
            var exportedAtEnd = -1
            // As NotesFragmentViewModel.exportNotesToFolder
            val listener =
                object : PdfPrintListener {
                    override fun onSuccess(file: DocumentFile) {
                        ends += "success"
                        exportedAtEnd = counter.get()
                        progress.value = ExportNotesProgress(inProgress = false)
                    }

                    override fun onFailure(message: CharSequence?) {
                        ends += "failure"
                        exportedAtEnd = counter.get() - failed.get()
                        progress.value = ExportNotesProgress(inProgress = false)
                    }
                }
            // The file created for each note, found by the new name in the folder
            val outputOf = mutableMapOf<Int, String>()
            for ((index, note) in notes.withIndex()) {
                val before = folder.list()!!.toSet()
                exportPdfFileFolder(
                    application,
                    note,
                    DocumentFile.fromFile(folder),
                    progress = progress,
                    counter = counter,
                    total = count,
                    failed = failed,
                    pdfPrintListener = listener,
                )
                (folder.list()!!.toSet() - before).singleOrNull()?.let { outputOf[index] = it }
            }
            // Notes that could not even start ('/' in the name, refused by a plain folder)
            val notStarted = count - prints.size
            seen["not started"] = (seen["not started"] ?: 0) + notStarted
            var ended = notStarted
            val outcomes = prints.associateWith { Outcome.entries.random(random) }
            val printed = mutableSetOf<Int>()
            var lastCurrent = 0
            // A second call of the WebView (never seen on a device) copies the PDF again: only the
            // end of the export is checked then, not the files
            var calledTwice = false
            fun check(step: String) {
                val endedNow = ends.size
                if (ended < count && endedNow != 0) {
                    failures += "round $round: ended at $step, $ended of $count notes ended"
                }
                if (ended == count && endedNow != 1) {
                    failures += "round $round: $endedNow ends at $step: $ends"
                }
                val value = progress.value
                if (endedNow > 0) {
                    if (value?.inProgress != false) {
                        failures += "round $round: progress written after the end at $step"
                    }
                } else if (ended > 0) {
                    if (
                        value?.current != ended ||
                            value.total != count ||
                            value.current < lastCurrent
                    ) {
                        failures +=
                            "round $round: progress ${value?.current}/${value?.total}, $ended ended"
                    }
                    lastCurrent = value?.current ?: 0
                }
            }
            check("start")
            for (print in prints.shuffled(random)) {
                val outcome = outcomes.getValue(print)
                seen[outcome.name] = (seen[outcome.name] ?: 0) + 1
                val temp = File(print.file.uri.path!!)
                when (outcome) {
                    Outcome.PRINTED -> {
                        temp.writeText("PDF of ${print.index()}")
                        print.listener.onSuccess(print.file)
                        printed += print.index()
                    }
                    Outcome.PRINT_FAILED -> print.listener.onFailure("print failed")
                    Outcome.WRITE_FAILED -> {
                        temp.writeText("PDF of ${print.index()}")
                        // The file chosen is now a folder: it can't be written
                        val name = outputOf[print.index()]
                        if (name != null) {
                            File(folder, name).delete()
                            File(folder, name).mkdir()
                        }
                        print.listener.onSuccess(print.file)
                    }
                }
                ended++
                check("end of note ${print.index()} ($outcome)")
                // The WebView calling back once more: ignored
                if (random.nextInt(25) == 0) {
                    seen["twice"] = (seen["twice"] ?: 0) + 1
                    calledTwice = true
                    if (random.nextBoolean()) print.listener.onFailure("again")
                    else print.listener.onSuccess(print.file)
                    check("second call for note ${print.index()}")
                }
            }

            val failuresExpected = count - printed.size
            if (ends != listOf(if (failuresExpected == 0) "success" else "failure")) {
                failures += "round $round: ends $ends, $failuresExpected failed"
            }
            if (counter.get() != count || failed.get() != failuresExpected) {
                failures += "round $round: counter ${counter.get()}, failed ${failed.get()}"
            }
            if (exportedAtEnd != printed.size) {
                failures += "round $round: told $exportedAtEnd exported, ${printed.size} printed"
            }
            val left =
                folder.listFiles()!!.associate {
                    it.name to (if (it.isFile) it.readText() else "folder")
                }
            val expected = printed.map { "PDF of $it" }.sorted()
            if (!calledTwice && left.values.sorted() != expected) {
                failures +=
                    "round $round: folder holds $left, expected $expected " +
                        "(${outcomes.entries.map { (print, outcome) -> "${print.index()} ${outputOf[print.index()]} $outcome" }}, not started $notStarted)"
            }
            val temporary = application.getExportedPath().list()!!.toList()
            if (temporary.isNotEmpty()) failures += "round $round: temporary files left $temporary"
            if (failures.size > 5) break
        }
        assertEquals(failures.joinToString("\n"), 0, failures.size)
        assertTrue(
            "$seen",
            PE_ROUNDS < 50 ||
                listOf("not started", "PRINTED", "PRINT_FAILED", "WRITE_FAILED", "twice").all {
                    (seen[it] ?: 0) > 0
                },
        )
    }

    @Test
    fun `a note exported alone ends once, its file chosen kept`() {
        val failures = mutableListOf<String>()
        for (round in PE_FIRST until PE_FIRST + PE_ROUNDS) {
            val random = Random(round + 1_000_000)
            prints.clear()
            val output = File(outputs, "chosen$round.pdf").apply { writeText("") }
            val ends = mutableListOf<String>()
            exportPdfFile(
                application,
                note("Chosen", round),
                DocumentFile.fromFile(output),
                pdfPrintListener =
                    object : PdfPrintListener {
                        override fun onSuccess(file: DocumentFile) {
                            ends += "success"
                        }

                        override fun onFailure(message: CharSequence?) {
                            ends += "failure"
                        }
                    },
            )
            val print = prints.single()
            val printedOk = random.nextBoolean()
            if (printedOk) {
                File(print.file.uri.path!!).writeText("PDF $round")
                print.listener.onSuccess(print.file)
            } else {
                print.listener.onFailure("failed")
            }
            repeat(random.nextInt(3)) {
                if (random.nextBoolean()) print.listener.onSuccess(print.file)
                else print.listener.onFailure("again")
            }
            if (ends != listOf(if (printedOk) "success" else "failure")) {
                failures += "round $round: ends $ends"
            }
            if (!output.exists() || (printedOk && output.readText() != "PDF $round")) {
                failures += "round $round: file chosen ${output.exists()}"
            }
            if (application.getExportedPath().list()!!.isNotEmpty()) {
                failures += "round $round: temporary file left"
            }
            if (failures.size > 5) break
        }
        assertEquals(failures.joinToString("\n"), 0, failures.size)
    }
}
