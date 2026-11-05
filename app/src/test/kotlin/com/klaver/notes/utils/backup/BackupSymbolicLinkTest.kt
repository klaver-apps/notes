package com.klaver.notes.utils.backup

import android.app.Application
import android.net.Uri
import android.os.Environment
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.utils.SUBFOLDER_IMAGES
import com.klaver.notes.utils.deleteOrphanTemporaryFiles
import com.klaver.notes.utils.getBackupDir
import com.klaver.notes.utils.getExternalBackupsDirectory
import com.klaver.notes.utils.getExternalMediaDirectory
import com.klaver.notes.utils.getPrivateAttachmentsRoot
import com.klaver.notes.utils.getPrivateImagesDirectory
import com.klaver.notes.utils.isSymbolicLink
import com.klaver.notes.utils.migrateAllAttachments
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.attribute.BasicFileAttributeView
import java.nio.file.attribute.FileTime
import java.util.UUID
import kotlinx.coroutines.runBlocking
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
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
        listOf(application.getPrivateAttachmentsRoot(), application.getExternalMediaDirectory())
            .forEach { folder ->
                folder.walkBottomUp().forEach { file ->
                    if (Files.isSymbolicLink(file.toPath())) file.delete()
                }
            }
        application.getPrivateAttachmentsRoot().deleteRecursively()
        application.getExternalMediaDirectory(SUBFOLDER_IMAGES).deleteRecursively()
        work.walkBottomUp().forEach { file ->
            if (Files.isSymbolicLink(file.toPath())) file.delete()
        }
        work.deleteRecursively()
    }

    /** A ZIP whose entry [entryName] is a symbolic link to [target]. */
    private fun zipWithLink(zip: File, entryName: String, target: File) {
        val link = File(work, entryName.substringAfterLast('/'))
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
     * left the link in "cache/backup" (emptied only before the next restore). The cleanup of the
     * cache at the start of the app (BUG-8-04) deleted everything in "cache/backup" with
     * [File.deleteRecursively] once a day old (the date of a link was the one of its target): here
     * every attachment of the private storage.
     *
     * Now the link is not extracted, and "cache/backup" is emptied after a restore that fails.
     */
    @Test
    fun `a restore that failed leaves no link for the cleanup at start`() {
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
        val backupFolder = File(application.cacheDir, "backup")
        assertEquals(
            "nothing left in cache/backup",
            emptyList<String>(),
            backupFolder.list()?.toList() ?: emptyList<String>(),
        )
        assertTrue("attachments kept by the restore", images.all { it.exists() })

        // The next start of the app
        application.deleteOrphanTemporaryFiles(System.currentTimeMillis())

        assertEquals(
            "attachments deleted through the link",
            images.map { it.name },
            images.filter { it.exists() }.map { it.name },
        )
    }

    /**
     * BUG-9-02, a link already left in "cache/backup" by a restore of a version before: the cleanup
     * at start deletes the link once it is a day old (its own date, not the one of its target),
     * never what it names.
     */
    @Test
    fun `a link left by a restore of a version before is not followed by the cleanup at start`() {
        val images = images()
        val attachments = application.getPrivateAttachmentsRoot()
        val twoDaysAgo = System.currentTimeMillis() - 2 * 24 * 60 * 60 * 1000L
        attachments.setLastModified(twoDaysAgo)
        val backupFolder = File(application.cacheDir, "backup").apply { mkdirs() }
        val recent = File(backupFolder, "recent")
        Files.createSymbolicLink(recent.toPath(), attachments.toPath())
        val old = File(backupFolder, NotesDatabase.DATABASE_NAME)
        Files.createSymbolicLink(old.toPath(), attachments.toPath())
        // The date of the link itself
        Files.getFileAttributeView(
                old.toPath(),
                BasicFileAttributeView::class.java,
                LinkOption.NOFOLLOW_LINKS,
            )
            .setTimes(FileTime.fromMillis(twoDaysAgo), null, null)

        application.deleteOrphanTemporaryFiles(System.currentTimeMillis())

        assertEquals(
            "attachments deleted through the link",
            images.map { it.name },
            images.filter { it.exists() }.map { it.name },
        )
        assertTrue("attachments folder kept", attachments.isDirectory)
        assertFalse("old link deleted", Files.exists(old.toPath(), LinkOption.NOFOLLOW_LINKS))
        assertTrue("recent link kept (a day old only)", Files.isSymbolicLink(recent.toPath()))
    }

    /** The contents of the files of [folder], links left out. */
    private fun contents(folder: File): List<String> =
        folder
            .walkTopDown()
            .filter { Files.isRegularFile(it.toPath(), LinkOption.NOFOLLOW_LINKS) }
            .map { it.readText() }
            .toList()

    /**
     * BUG-9-07: a restored attachment whose entry is a link to a private file (here a secret
     * standing for the database) was extracted as a link under the name of the attachment.
     * Switching to the public folder (Settings) then copied the link's target there, readable by
     * any app with access to the media: the data of the app out of its private storage.
     */
    @Test
    fun `an attachment that is a link is neither restored nor copied to the public folder`() {
        val secret = File(application.filesDir, "secret.txt").apply { writeText("secret notes") }
        File(application.getPrivateImagesDirectory(), "photo.jpg").writeText("photo")
        runBlocking {
            database
                .getBaseNoteDao()
                .insert(
                    BaseNote(
                        id = 0,
                        type = Type.NOTE,
                        folder = Folder.NOTES,
                        color = BaseNote.COLOR_DEFAULT,
                        title = "Photo",
                        pinned = false,
                        timestamp = 0,
                        modifiedTimestamp = 0,
                        labels = listOf(),
                        body = "",
                        spans = listOf(),
                        items = listOf(),
                        images = listOf(FileAttachment("photo.jpg", "photo.jpg", "image/jpeg")),
                        files = listOf(),
                        audios = listOf(),
                        reminders = listOf(),
                        viewMode = NoteViewMode.EDIT,
                        isPinnedToStatus = false,
                    )
                )
        }
        val zip = File(work, "backup.zip")
        runBlocking { application.exportAsZip(Uri.fromFile(zip)) }
        ZipFile(zip).removeFile("$SUBFOLDER_IMAGES/photo.jpg")
        zipWithLink(zip, "$SUBFOLDER_IMAGES/photo.jpg", secret)
        assertTrue(ZipFile(zip).getFileHeader("$SUBFOLDER_IMAGES/photo.jpg").isSymbolicLink)

        runBlocking {
            application.importZip(Uri.fromFile(zip), application.getBackupDir(), "", false)
        }

        val images = application.getPrivateImagesDirectory()
        assertEquals(
            "links restored",
            emptyList<String>(),
            images.listFiles()!!.filter { Files.isSymbolicLink(it.toPath()) }.map { it.name },
        )
        // A version before restored the link: switching to the public folder must not copy its
        // target
        Files.createSymbolicLink(File(images, "${UUID.randomUUID()}.jpg").toPath(), secret.toPath())

        application.migrateAllAttachments(toPrivate = false)

        val public = application.getExternalMediaDirectory(SUBFOLDER_IMAGES)
        assertFalse("secret copied to the public folder", "secret notes" in contents(public))
        assertTrue("photo moved", "photo" in contents(public))
        assertEquals("secret notes", secret.readText())
        secret.delete()
    }
}
