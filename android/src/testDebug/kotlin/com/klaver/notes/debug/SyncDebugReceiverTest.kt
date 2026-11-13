package com.klaver.notes.debug

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The debug receiver only answers adb, and only touches the files of its own folder (review of the
 * sous-étape 20, anomaly 1): any app of the phone could send it a command, and a name such as
 * `../x` went out of `files/sync-debug/` (`backup-export` deleted the file there first).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SyncDebugReceiverTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val folder: File = Files.createTempDirectory("sync-debug").toFile()

    @After
    fun tearDown() {
        folder.parentFile?.let { File(it, "outside.zip").delete() }
        folder.deleteRecursively()
        stopKoin()
    }

    @Test
    fun `only a sender holding DUMP, as the shell of adb, reaches the receiver`() {
        val info =
            context.packageManager.getReceiverInfo(
                ComponentName(context, SyncDebugReceiver::class.java),
                PackageManager.ComponentInfoFlags.of(0),
            )
        assertEquals(Manifest.permission.DUMP, info.permission)
    }

    @Test
    fun `a plain name is a file of the folder`() {
        assertEquals(File(folder, "phone.zip"), SyncDebugFiles.resolve(folder, "phone.zip"))
        assertEquals(File(folder, "notes.txt"), SyncDebugFiles.resolve(folder, "notes.txt"))
        assertEquals(File(folder, "a-b_c.1.png"), SyncDebugFiles.resolve(folder, "a-b_c.1.png"))
    }

    @Test
    fun `a name that leaves the folder or is a path is refused`() {
        for (name in
            listOf(
                "../outside.zip",
                "..",
                ".",
                "",
                "../../databases/NotallyDatabase",
                "a/b.zip",
                "/data/data/com.klaver.notes/databases/NotallyDatabase",
                "a\\..\\b",
                "result.json",
                "result.tmp",
                "x\u0000.zip",
            )) {
            assertThrows("name \"$name\"", IllegalArgumentException::class.java) {
                SyncDebugFiles.resolve(folder, name)
            }
        }
    }

    @Test
    fun `backing up to a name that leaves the folder deletes nothing there`() {
        val outside = File(folder.parentFile, "outside.zip").apply { writeText("kept") }
        assertThrows(IllegalArgumentException::class.java) {
            SyncDebugFiles.resolve(folder, "../outside.zip")
        }
        assertTrue(outside.isFile)
        assertEquals("kept", outside.readText())
        assertFalse(File(folder, "outside.zip").exists())
    }
}
