package com.klaver.notes.utils

import android.app.Application
import android.os.Environment
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.imports.NotesImporter
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.test.FakeAndroidKeyStore
import java.io.File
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
 * BUG-8-04: the working files of backups, exports and imports of notes, each with its own name in
 * the cache, are deleted when the operation ends, but stayed forever when the app was killed during
 * it. Several are plain copies of every note, even when the database is encrypted: the ZIP of an
 * export without password ("export<n>tmp"), the previous backup extracted by a backup on note save
 * ("auto_backup_<uuid>"), the database extracted from a restored backup ("backup/"), the export
 * read by an import of notes ("imports_<uuid>").
 *
 * They are deleted at the start of the app ([deleteOrphanTemporaryFiles]) once a day old: the
 * process of the crash screen can export a backup while the app starts again. Never the working
 * files of an operation running, nor the other files of the cache.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class CacheLeftoversCleanupTest {

    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val now = System.currentTimeMillis()
    private val twoDaysAgo = now - 2 * 24 * 60 * 60 * 1000L
    private val oneHourAgo = now - 60 * 60 * 1000L

    @Before
    fun setUp() {
        FakeAndroidKeyStore.setup
        NotesPreferences.clearInstance()
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
    }

    @After
    fun tearDown() {
        application.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
        NotesPreferences.clearInstance()
    }

    private fun file(parent: File, name: String, modified: Long) =
        File(parent, name).apply {
            parentFile!!.mkdirs()
            writeText("notes in clear: $name")
            setLastModified(modified)
        }

    private fun folder(name: String, modified: Long) =
        File(application.cacheDir, name).apply {
            mkdirs()
            File(this, "new").mkdirs()
            file(File(this, "previous"), "NotallyDatabase", modified)
            File(this, "previous").setLastModified(modified)
            setLastModified(modified)
        }

    @Test
    fun `the working files left in the cache are deleted once a day old, and nothing else`() {
        val cache = application.cacheDir
        val backupDir = File(cache, "backup")
        val left =
            listOf(
                file(cache, "export1234567890tmp", twoDaysAgo),
                file(cache, "copy987654321.zip", twoDaysAgo),
                folder("auto_backup_0f1e2d3c-4b5a-6978-8796-a5b4c3d2e1f0", twoDaysAgo),
                folder(
                    "${NotesImporter.IMPORT_CACHE_FOLDER}_1a2b3c4d-5e6f-7081-92a3-b4c5d6e7f809",
                    twoDaysAgo,
                ),
                file(backupDir, "TEMP.zip", twoDaysAgo),
                file(backupDir, "NotallyDatabase", twoDaysAgo),
                file(backupDir, "NotallyDatabase-decrypted", twoDaysAgo),
                file(cache, "appearance.json", twoDaysAgo),
            )
        val kept =
            listOf(
                // Running, or left an hour ago (the crash screen may still export a backup)
                file(cache, "export1111111111tmp", oneHourAgo),
                folder("auto_backup_9e8d7c6b-5a49-3827-1605-f4e3d2c1b0a9", now + 60_000),
                file(backupDir, "TEMP-running.zip", now + 60_000),
                // Other files of the cache
                file(cache, "exporter.txt", twoDaysAgo),
                file(cache, "copy.zip", twoDaysAgo),
                file(File(cache, "drafts"), "3f2504e0-4f89-11d3-9a0c-0305e82c3301", twoDaysAgo),
                file(cache, "auto_backup_notes.txt", twoDaysAgo),
            )

        val count = application.deleteOrphanTemporaryFiles(now)

        assertEquals(left.size, count)
        left.forEach { assertFalse("${it.path} deleted", it.exists()) }
        kept.forEach { assertTrue("${it.path} kept", it.exists()) }
        assertTrue("the folder of restorations kept", backupDir.isDirectory)
    }
}
