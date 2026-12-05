package com.klaver.notes.presentation.activity.note

import android.content.ClipData
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.core.os.BundleCompat
import com.klaver.commons.compose.theme.AppTheme
import com.klaver.notes.R
import com.klaver.notes.data.document.imports.PdfBoxReader
import com.klaver.notes.data.document.imports.PdfPageRenderer
import com.klaver.notes.data.document.imports.UnreadablePdfException
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.databinding.ActivityViewPdfBinding
import com.klaver.notes.presentation.activity.LockedActivity
import com.klaver.notes.presentation.setEnabledSecureFlag
import com.klaver.notes.presentation.view.note.document.AttachedPdf
import com.klaver.notes.presentation.view.note.document.PdfAttachmentViewer
import com.klaver.notes.presentation.view.note.document.PdfPageCache
import com.klaver.notes.presentation.view.note.document.attachedPdfImages
import com.klaver.notes.presentation.view.note.document.showGoToPageDialog
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.utils.getUriForFile
import com.klaver.notes.utils.wrapWithChooser
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.android.ext.android.inject

/**
 * The viewer of Notes for a PDF attached to a note or a list (A26 of 21b, asked by the user: it
 * opened in another app). Its pages drawn as those of a PDF imported into a document, its name and
 * "Page 1 of N" in its top bar, with "Share" and "Open with another app". The PDF of a hidden note
 * is shown once unlocked, never in the recent apps nor in captures.
 */
class ViewPdfActivity : LockedActivity<ActivityViewPdfBinding>() {

    private val renderer: PdfPageRenderer by inject()

    private var hidden = false

    /** The pages drawn, kept while the viewer is on screen (A29 of 21b). */
    private val pdfPages = PdfPageCache()

    override fun showsHiddenNotes() = hidden

    override val hiddenNotesPromptTitle = R.string.unlock_hidden_note

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityViewPdfBinding.inflate(layoutInflater)
        setContentView(binding.root)
        hidden = intent.getBooleanExtra(EXTRA_HIDDEN, false)
        setEnabledSecureFlag(preferences.secureFlag.value || hidden)
        val attachment =
            intent.extras?.let {
                BundleCompat.getParcelable(it, EXTRA_ATTACHMENT, FileAttachment::class.java)
            }
        val path = intent.getStringExtra(EXTRA_FILE)
        if (attachment == null || path == null) {
            finish()
            return
        }
        val file = File(path)
        val noteFile = NoteFile(attachment.localName, attachment.originalName, attachment.mimeType)
        val images = attachedPdfImages(file, renderer, pdfPages)
        binding.Viewer.setContent {
            AppTheme {
                val pdf by
                    produceState<AttachedPdf>(AttachedPdf.Reading) {
                        value = withContext(Dispatchers.IO) { read(file) }
                    }
                PdfAttachmentViewer(
                    file = noteFile,
                    pdf = pdf,
                    images = images,
                    onBack = ::finish,
                    onShare = { share(file, attachment) },
                    onOpenWith = { openWith(file, attachment) },
                    onGoToPage = { shown, count, onGo -> showGoToPageDialog(shown, count, onGo) },
                )
            }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // Left (another app, the screen off) or the memory short: the pages are forgotten, those
        // of a hidden note too
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) pdfPages.clear()
    }

    override fun onDestroy() {
        pdfPages.clear()
        super.onDestroy()
    }

    private fun read(file: File): AttachedPdf =
        if (!file.exists()) AttachedPdf.Unreadable
        else
            try {
                val count = PdfBoxReader(applicationContext).pageCount(file)
                if (count > 0) AttachedPdf.Pages(count) else AttachedPdf.Unreadable
            } catch (e: UnreadablePdfException) {
                AttachedPdf.Unreadable
            }

    /** "Open with another app": what touching a PDF attached did before A26. */
    private fun openWith(file: File, attachment: FileAttachment) {
        if (!file.exists()) return
        val intent =
            Intent(Intent.ACTION_VIEW)
                .apply {
                    setDataAndType(getUriForFile(file), attachment.mimeType)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                .wrapWithChooser(this)
        startActivity(intent)
    }

    private fun share(file: File, attachment: FileAttachment) {
        if (!file.exists()) return
        val uri = getUriForFile(file)
        val intent =
            Intent(Intent.ACTION_SEND)
                .apply {
                    type = attachment.mimeType
                    putExtra(Intent.EXTRA_STREAM, uri)
                    // The name and the preview of the file in the sheet of the system
                    clipData = ClipData.newRawUri(attachment.originalName, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                .wrapWithChooser(this)
        startActivity(intent)
    }

    companion object {
        const val EXTRA_FILE = "com.klaver.notes.intent.extra.PDF_FILE"
        const val EXTRA_ATTACHMENT = "com.klaver.notes.intent.extra.PDF_ATTACHMENT"
        const val EXTRA_HIDDEN = "com.klaver.notes.intent.extra.PDF_OF_HIDDEN_NOTE"

        /** Whether [attachment] is a PDF, shown by this viewer rather than another app. */
        fun shows(attachment: FileAttachment): Boolean =
            attachment.mimeType.equals("application/pdf", ignoreCase = true) ||
                attachment.originalName.endsWith(".pdf", ignoreCase = true)

        /** The viewer of [file], the PDF [attachment] of a note ([hidden]: a hidden note). */
        fun intent(context: Context, file: File, attachment: FileAttachment, hidden: Boolean) =
            Intent(context, ViewPdfActivity::class.java)
                .putExtra(EXTRA_FILE, file.absolutePath)
                .putExtra(EXTRA_ATTACHMENT, attachment)
                .putExtra(EXTRA_HIDDEN, hidden)
    }
}
