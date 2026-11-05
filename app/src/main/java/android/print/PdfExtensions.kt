package android.print

import android.content.ContentResolver
import android.content.Context
import android.os.ParcelFileDescriptor
import android.util.Log
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.documentfile.provider.DocumentFile
import com.klaver.notes.utils.nameWithoutExtension
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "PdfExtensions"

/**
 * Needs to be in android.print package to access the package private methods of
 * [PrintDocumentAdapter]
 */
fun Context.printPdf(file: DocumentFile, content: String, pdfPrintListener: PdfPrintListener) {
    val webView = WebView(this)
    // onPageFinished can be called more than once for a page: printed once
    val printing = AtomicBoolean(false)
    webView.loadDataWithBaseURL(null, content, "text/html", "utf-8", null)
    webView.webViewClient =
        object : WebViewClient() {

            override fun onPageFinished(view: WebView?, url: String?) {
                if (!printing.compareAndSet(false, true)) return
                // On the main thread, out of any exception handler: an error thrown out of here
                // would crash the app (BUG-9-03)
                try {
                    val adapter = webView.createPrintDocumentAdapter(file.nameWithoutExtension!!)
                    contentResolver.printPdf(file, adapter, pdfPrintListener)
                } catch (e: Exception) {
                    Log.e(TAG, "Printing the PDF failed", e)
                    pdfPrintListener.onFailure(e.message ?: e.javaClass.name)
                }
            }

            @Suppress("DEPRECATION")
            override fun onReceivedError(
                view: WebView?,
                errorCode: Int,
                description: String?,
                failingUrl: String?,
            ) {
                Log.w(TAG, "PDF WebView load error $errorCode: $description @ $failingUrl")
            }
        }
}

private fun ContentResolver.printPdf(
    file: DocumentFile,
    adapter: PrintDocumentAdapter,
    pdfPrintListener: PdfPrintListener,
) {
    val onLayoutResult =
        object : PrintDocumentAdapter.LayoutResultCallback() {

            override fun onLayoutFailed(error: CharSequence?) {
                pdfPrintListener.onFailure(error)
            }

            override fun onLayoutFinished(info: PrintDocumentInfo?, changed: Boolean) {
                this@printPdf.writeToFile(file, adapter, pdfPrintListener)
            }
        }

    adapter.onLayout(null, createPrintAttributes(), null, onLayoutResult, null)
}

private fun ContentResolver.writeToFile(
    file: DocumentFile,
    adapter: PrintDocumentAdapter,
    pdfPrintListener: PdfPrintListener,
) {
    val pages = arrayOf(PageRange.ALL_PAGES)
    // Called in onLayoutFinished, on the main thread: an error thrown out of here (file deleted,
    // storage removed) would crash the app (BUG-9-03)
    val fileDescriptor =
        try {
            openFileDescriptor(file.uri, "rw") ?: throw IOException("Can not open '${file.uri}'")
        } catch (e: Exception) {
            Log.e(TAG, "Opening the PDF file failed", e)
            pdfPrintListener.onFailure(e.message ?: e.javaClass.name)
            return
        }
    val onWriteResult =
        object : PrintDocumentAdapter.WriteResultCallback() {

            override fun onWriteFailed(error: CharSequence?) {
                fileDescriptor.closeQuietly()
                pdfPrintListener.onFailure(error)
            }

            override fun onWriteFinished(pages: Array<out PageRange>?) {
                // Written: closed before the file is read (one descriptor per exported note)
                fileDescriptor.closeQuietly()
                pdfPrintListener.onSuccess(file)
            }
        }

    adapter.onWrite(pages, fileDescriptor, null, onWriteResult)
}

private fun ParcelFileDescriptor?.closeQuietly() {
    try {
        this?.close()
    } catch (e: IOException) {
        Log.w(TAG, "Closing the PDF file failed", e)
    }
}

private fun createPrintAttributes(): PrintAttributes {
    return with(PrintAttributes.Builder()) {
        setMediaSize(PrintAttributes.MediaSize.ISO_A4)
        setMinMargins(PrintAttributes.Margins.NO_MARGINS)
        setResolution(PrintAttributes.Resolution("Standard", "Standard", 100, 100))
        build()
    }
}

interface PdfPrintListener {

    fun onSuccess(file: DocumentFile)

    fun onFailure(message: CharSequence?)
}
