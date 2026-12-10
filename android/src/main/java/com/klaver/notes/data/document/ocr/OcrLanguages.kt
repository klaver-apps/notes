/*
 * Copyright 2025-2026 The FairScan authors
 *
 * This program is free software: you can redistribute it and/or modify it
 * under the terms of the GNU General Public License as published by the Free
 * Software Foundation, either version 3 of the License, or (at your option)
 * any later version.
 * This program is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or
 * FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License for
 * more details.
 * You should have received a copy of the GNU General Public License along with
 * this program. If not, see <https://www.gnu.org/licenses/>.
 */

// Taken from FairScan v2.4.0 (commit 1f0fce5), app/…/data/OcrLanguageRepository.kt, for Notes
// (archive/document-scanning, sous-étapes 12 and 16): no DataStore and no choice of the languages
// (design M7 A: every language here is read), the languages embedded in the APK (D12: French and
// English, assets/tessdata/, D30) copied once out of the APK, since Tesseract reads files; the
// download itself is in OcrLanguageDownloader.

package com.klaver.notes.data.document.ocr

import android.content.Context
import android.content.pm.PackageManager
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The languages the text of the pages is read in (codes of Tesseract: `fra`, `eng`…), as files of
 * Tesseract in [tessdataDir]: among the files of the app, out of the attachments (never in a backup
 * nor in the synchronisation) and out of the backup of the system (`noBackupFilesDir`).
 *
 * The languages embedded in the APK ([EMBEDDED]) are copied there at their first use, and again
 * when the app is updated (a new version may carry other files). The languages downloaded on demand
 * (sous-étape 16, [OcrLanguageCatalog]) are put in the same folder once checked ([install]), and
 * deleted by the user ([delete]); the embedded ones are never deleted. Every language here is read
 * ([active], design M7 A).
 *
 * @param openEmbedded the file of the embedded language of this code (the assets of the APK)
 * @param appVersion what tells that the app was updated since the languages were copied
 */
class OcrLanguages(
    private val dataDirectory: File,
    private val openEmbedded: (code: String) -> InputStream,
    private val appVersion: () -> String,
) {
    constructor(
        context: Context
    ) : this(
        File(context.noBackupFilesDir, DATA_DIRECTORY),
        { code -> context.assets.open("$ASSETS/$code$EXTENSION") },
        { appVersionOf(context) },
    )

    /** The folder given to Tesseract: the one that holds [tessdataDir]. */
    val dataPath: File
        get() = dataDirectory

    /** The files of the languages (`<code>.traineddata`). */
    val tessdataDir: File
        get() = File(dataDirectory, TESSDATA)

    private val copying = Mutex()

    /** Where a download is written before it is checked ([OcrLanguageDownloader]). */
    val downloadsDir: File
        get() = File(dataDirectory, DOWNLOADS)

    /**
     * The languages whose files are here, the embedded ones copied out of the APK first; only the
     * languages the app knows (a file of another name is never read).
     */
    suspend fun installed(): Set<String> =
        withContext(Dispatchers.IO) {
            copyEmbedded()
            tessdataDir
                .listFiles { _, name -> name.endsWith(EXTENSION) }
                ?.map { it.name.removeSuffix(EXTENSION) }
                ?.filter { it in EMBEDDED || OcrLanguageCatalog.of(it) != null }
                ?.toSet()
                .orEmpty()
        }

    /** The languages downloaded (not embedded), by their codes. */
    suspend fun downloaded(): Set<String> = installed() - EMBEDDED.toSet()

    /**
     * Puts the file [checked] of the language [code] in place, once its download was checked: one
     * renaming, so that Tesseract never sees a part of a file.
     */
    internal suspend fun install(code: String, checked: File) =
        withContext(Dispatchers.IO) {
            require(OcrLanguageCatalog.of(code) != null) { "Unknown language $code" }
            copying.withLock {
                tessdataDir.mkdirs()
                if (!checked.renameTo(File(tessdataDir, "$code$EXTENSION"))) {
                    throw IOException("The language $code could not be put in place")
                }
            }
        }

    /**
     * Deletes the language [code] downloaded; `false` for an embedded language (never deleted) or
     * one not here. The pages already read keep their text.
     */
    suspend fun delete(code: String): Boolean =
        withContext(Dispatchers.IO) {
            if (code in EMBEDDED || OcrLanguageCatalog.of(code) == null) return@withContext false
            copying.withLock { File(tessdataDir, "$code$EXTENSION").delete() }
        }

    /**
     * The languages the text is read in, the main one first: every language installed, the one of
     * the phone first (Tesseract prefers its first language when two read a word differently), then
     * the others by their codes. Empty when none is here.
     */
    suspend fun active(locale: Locale = Locale.getDefault()): List<String> {
        val installed = installed()
        val own =
            try {
                locale.isO3Language
            } catch (_: java.util.MissingResourceException) {
                ""
            }
        return installed.sortedWith(compareBy({ it != own }, { it }))
    }

    /** Copies the embedded languages out of the APK, unless they are here for this version. */
    private suspend fun copyEmbedded() = copying.withLock {
        val stamp = File(tessdataDir, STAMP)
        val version = appVersion()
        val here = EMBEDDED.all { File(tessdataDir, "$it$EXTENSION").isFile }
        if (here && stamp.isFile && stamp.readText() == version) return@withLock
        tessdataDir.mkdirs()
        for (code in EMBEDDED) {
            val target = File(tessdataDir, "$code$EXTENSION")
            val temporary = File(tessdataDir, "$code$TEMPORARY")
            try {
                openEmbedded(code).use { input ->
                    temporary.outputStream().use { input.copyTo(it) }
                }
                if (!temporary.renameTo(target)) {
                    throw IOException("The language $code could not be put in place")
                }
            } finally {
                temporary.delete()
            }
        }
        stamp.writeText(version)
    }

    companion object {
        /** The languages the APK carries (D12), downloaded at the build (D30). */
        val EMBEDDED = listOf("fra", "eng")

        private const val DATA_DIRECTORY = "ocr"
        private const val TESSDATA = "tessdata"
        private const val DOWNLOADS = "downloads"
        private const val ASSETS = "tessdata"
        private const val EXTENSION = ".traineddata"
        private const val TEMPORARY = ".copy"
        private const val STAMP = "embedded-version"

        /** The languages as Tesseract takes them: `fra+eng`. */
        fun tesseractString(languages: List<String>): String = languages.joinToString("+")

        private fun appVersionOf(context: Context): String =
            try {
                val info = context.packageManager.getPackageInfo(context.packageName, 0)
                "${info.longVersionCode}:${info.lastUpdateTime}"
            } catch (_: PackageManager.NameNotFoundException) {
                ""
            }
    }
}
