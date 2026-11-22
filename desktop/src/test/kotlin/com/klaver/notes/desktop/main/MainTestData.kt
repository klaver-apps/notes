package com.klaver.notes.desktop.main

import com.klaver.notes.desktop.data.KeyStorePreference
import com.klaver.notes.desktop.data.NotesStorage
import com.klaver.notes.desktop.data.SampleData
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.runBlocking

/**
 * A data folder of a test of the main screen, filled with the sample notes (always the same notes,
 * identities and dates) unless [empty]; deleted by [close].
 */
internal class MainTestData(empty: Boolean = false) : AutoCloseable {
    private val dir: File = Files.createTempDirectory("notes-main-test").toFile()

    /** The clock of the model and of the database: the "now" of the sample notes. */
    var now = SampleData.NOW

    val storage: NotesStorage =
        NotesStorage.open(dir, KeyStorePreference.FILE, clock = { now }).also {
            if (!empty) SampleData.fill(it)
        }

    val database
        get() = storage.database

    /** The thumbnails of the cards, every image of the set already read (stable images). */
    fun thumbnails(): Thumbnails =
        Thumbnails(storage.attachments).also { thumbnails ->
            runBlocking {
                listOf(
                        SampleData.IMAGE_BEACH,
                        SampleData.IMAGE_MAP,
                        SampleData.IMAGE_PHOTO,
                        SampleData.IMAGE_HIDDEN,
                        // The first pages of the documents (sous-étape 17)
                        SampleData.PAGE_LEASE_1_DONE,
                        SampleData.PAGE_INSURANCE_DONE,
                        Thumbnails.pdfKey(SampleData.PDF_INSURANCE),
                    )
                    .forEach { thumbnails.load(it) }
            }
        }

    override fun close() {
        storage.close()
        check(dir.deleteRecursively())
    }

    companion object {
        /** The notes of the set, by title. */
        fun id(title: String): String = SampleData.notes().first { it.second.title == title }.first
    }
}
