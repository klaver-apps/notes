package com.klaver.notes.test

import android.content.ClipData
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.File
import java.io.FileNotFoundException
import org.robolectric.Robolectric

/**
 * The provider of the app Files (DocumentsUI, `com.android.externalstorage.documents`) for the
 * tests: serves the files of [folder] with their name, size and type, as it does.
 */
class FakeFilesAppProvider : ContentProvider() {

    override fun onCreate() = true

    private fun fileOf(uri: Uri) = File(folder(context!!), uri.lastPathSegment!!)

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val file = fileOf(uri)
        if (!file.exists()) throw FileNotFoundException(uri.toString())
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor {
        val file = fileOf(uri)
        return MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)).apply {
            addRow(arrayOf<Any>(file.name, file.length()))
        }
    }

    override fun getType(uri: Uri) = mimeTypeOf(uri.lastPathSegment!!)

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ) = 0

    companion object {
        const val AUTHORITY = "com.klaver.notes.test.externalstorage.documents"

        fun folder(context: Context) = File(context.cacheDir, "files-app").apply { mkdirs() }

        fun mimeTypeOf(name: String) =
            when (name.substringAfterLast('.').lowercase()) {
                "jpg",
                "jpeg" -> "image/jpeg"
                "png" -> "image/png"
                "pdf" -> "application/pdf"
                "txt" -> "text/plain"
                else -> "application/octet-stream"
            }

        /** Makes the provider known to the content resolver of the tests (once per test). */
        fun setUp() {
            Robolectric.setupContentProvider(FakeFilesAppProvider::class.java, AUTHORITY)
        }
    }
}

/**
 * [file] (in [FakeFilesAppProvider.folder]) shared from the app Files, as it shares it ("Share" on
 * a file selected, seen on the Pixel 7 with `dumpsys activity activities`): `SEND` with the file in
 * `EXTRA_STREAM`, **and** as the data of the intent, its type, a clip, the right to read it.
 */
fun filesAppShare(target: Intent, file: File): Intent {
    val uri = Uri.parse("content://${FakeFilesAppProvider.AUTHORITY}/${Uri.encode(file.name)}")
    val type = FakeFilesAppProvider.mimeTypeOf(file.name)
    return target
        .setAction(Intent.ACTION_SEND)
        .setDataAndType(uri, type)
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        .apply { clipData = ClipData.newRawUri(null, uri) }
}
