package com.klaver.notes.utils.backup

import android.app.Application
import android.net.Uri
import android.os.Environment
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.utils.deleteOrphanTemporaryFiles
import com.klaver.notes.utils.getBackupDir
import com.klaver.notes.utils.getExternalBackupsDirectory
import com.klaver.notes.utils.getPrivateAttachmentsRoot
import com.klaver.notes.utils.getPrivateImagesDirectory
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Ignore
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowEnvironment

/**
 * A ZIP can hold symbolic links (an entry with the Unix attributes of a link, its target as its
 * content), and zip4j extracts them as links by default ([net.lingala.zip4j.model.UnzipParameters]
 * `extractSymbolicLinks`, true). Kotlin's [File.deleteRecursively] follows a link to a folder: it
 * deletes what the folder holds, wherever it is, before deleting the link.
 *
 * No backup written by the app holds a link (zip4j adds the file linked, not the link), so only a
 * file made for it does: a backup put in the folder of the backups, or a backup given to restore.
 * The target is a folder of the app's own data, here the private attachments.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class BackupSymbolicLinkTest {

    private lateinit var application: Application
    private lateinit var preferences: NotesPreferences
    private lateinit var database: NotesDatabase
    private lateinit var work: File

    @Before
    fun setUp() {
        FakeAndroidKeyStore.setup
        application = ApplicationProvider.getApplicationContext()
        NotesPreferences.clearInstance()
        preferences = NotesPreferences.getInstance(application)
        NotesDatabase.clearInstance()
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        database =
            Room.databaseBuilder(
                    application,
                    NotesDatabase::class.java,
                    NotesDatabase.DATABASE_NAME,
                )
                .allowMainThreadQueries()
                .build()
                .also { NotesDatabase.postInstance(it) }
        work = Files.createTempDirectory("symlink_zip_").toFile()
    }

    @After
    fun tearDown() {
        database.close()
        NotesDatabase.clearInstance()
        NotesPreferences.clearInstance()
        application.deleteDatabase(NotesDatabase.DATABASE_NAME)
        // Links first, by File.delete (which never follows them)
        application.cacheDir.walkBottomUp().forEach { file ->
            if (Files.isSymbolicLink(file.toPath())) file.delete()
        }
        application.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
        application.getExternalBackupsDirectory().listFiles()?.forEach { it.deleteRecursively() }
        application.getPrivateAttachmentsRoot().deleteRecursively()
        work.walkBottomUp().forEach { file ->
            if (Files.isSymbolicLink(file.toPath())) file.delete()
        }
        work.deleteRecursively()
    }

    /** A ZIP whose entry [entryName] is a symbolic link to [target]. */
    private fun zipWithLink(zip: File, entryName: String, target: File) {
        val link = File(work, entryName)
        Files.createSymbolicLink(link.toPath(), target.toPath())
        ZipFile(zip)
            .addFile(
                link,
                ZipParameters().apply {
                    symbolicLinkAction = ZipParameters.SymbolicLinkAction.INCLUDE_LINK_ONLY
                    fileNameInZip = entryName
                },
            )
        link.delete()
    }

    /** The images of the notes, in the private storage. */
    private fun images(): List<File> =
        List(3) { index ->
            File(application.getPrivateImagesDirectory(), "image$index.jpg").apply {
                writeText("photo $index")
            }
        }

    /**
     * BUG-9-01: the backup on note save extracts the previous backup ("NotallyX_AutoBackup.zip" in
     * the folder of the backups) into its working folder of the cache, then deletes that folder
     * with [File.deleteRecursively]. A link to a folder in that ZIP makes it delete what the folder
     * holds: here every image of the notes, as soon as a note is saved.
     */
    @Ignore(
        "BUG-9-01: la sauvegarde à l'enregistrement extrait les liens symboliques de la sauvegarde" +
            " précédente, puis supprime son dossier de travail en les suivant"
    )
    @Test
    fun `a link in the previous backup on save deletes nothing outside of the backup`() {
        preferences.backupOnSave.save(true)
        val images = images()
        val folder = preferences.backupsFolder.value
        zipWithLink(
            File(application.getExternalBackupsDirectory(), "$ON_SAVE_BACKUP_FILE.zip"),
            "link",
            application.getPrivateImagesDirectory(),
        )

        runBlocking { application.autoBackupOnSave(folder, "", null) }

        assertEquals(
            "images deleted through the link",
            images.map { it.name },
            images.filter { it.exists() }.map { it.name },
        )
    }

    /**
     * BUG-9-02: a restore whose database entry is a link to a folder fails (not a database) and
     * leaves the link in "cache/backup" (emptied only before the next restore). The cleanup of the
     * cache at the start of the app (BUG-8-04) deletes everything in "cache/backup" with
     * [File.deleteRecursively] once a day old (the date of a link is the one of its target): here
     * every attachment of the private storage.
     */
    @Ignore(
        "BUG-9-02: le nettoyage du cache au démarrage suit un lien symbolique laissé dans" +
            " cache/backup par une restauration qui a échoué"
    )
    @Test
    fun `a link left by a restore that failed is not followed by the cleanup at start`() {
        val images = images()
        val attachments = application.getPrivateAttachmentsRoot()
        // No attachment folder created nor deleted since two days
        attachments.setLastModified(System.currentTimeMillis() - 2 * 24 * 60 * 60 * 1000L)
        val zip = File(work, "backup.zip")
        zipWithLink(zip, NotesDatabase.DATABASE_NAME, attachments)

        val restore = runCatching {
            runBlocking {
                application.importZip(Uri.fromFile(zip), application.getBackupDir(), "", false)
            }
        }
        assertTrue("the restore fails", restore.isFailure)
        val left = File(File(application.cacheDir, "backup"), NotesDatabase.DATABASE_NAME)
        assertTrue("link left in cache/backup", Files.isSymbolicLink(left.toPath()))
        assertTrue("attachments kept by the restore", images.all { it.exists() })

        // The next start of the app
        application.deleteOrphanTemporaryFiles(System.currentTimeMillis())

        assertEquals(
            "attachments deleted through the link",
            images.map { it.name },
            images.filter { it.exists() }.map { it.name },
        )
    }
}
