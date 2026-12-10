package com.klaver.notes.di

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.startup.InitializationProvider
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.impl.WorkManagerImpl
import com.klaver.notes.NotesApplication
import com.klaver.notes.data.document.ocr.PageTextWorker
import com.klaver.notes.data.sync.SyncWorker
import com.klaver.notes.utils.AutoRemoveDeletedNotesWorker
import com.klaver.notes.utils.backup.AutoBackupWorker
import com.klaver.notes.utils.backup.CleanupMissingAttachmentsWorker
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * WorkManager creates every worker of the app, under its current class name and under the class
 * name NotallyX stored for the works enqueued before the package was renamed ([workerModule]), with
 * the factory it really has once the app started as on a phone.
 *
 * On a phone the content providers of the manifest are created before `Application.onCreate`: the
 * one of androidx.startup ([InitializationProvider]) used to set WorkManager up with its default
 * factory before [NotesApplication] started Koin, so Koin's `workManagerFactory()`, which does
 * nothing once WorkManager is set up, was skipped. The default factory only knows the constructor
 * `(Context, WorkerParameters)`: [AutoRemoveDeletedNotesWorker] (three parameters) was never
 * created, the trash was never emptied automatically, and no legacy name could be created either.
 * Robolectric doesn't create the providers of the manifest: the test does, in the order of Android.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WorkerFactoryTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `the startup provider of the manifest no longer sets WorkManager up`() {
        val info =
            context.packageManager.getProviderInfo(
                ComponentName(context, InitializationProvider::class.java),
                PackageManager.GET_META_DATA,
            )
        val initializers = info.metaData?.keySet().orEmpty()
        assertTrue(
            "Initializers of androidx.startup: $initializers",
            WORK_MANAGER_INITIALIZER !in initializers,
        )
    }

    @Test
    fun `WorkManager creates every worker of the app, once started as on a phone`() {
        startAsOnAPhone()

        val factory = WorkManager.getInstance(context).configuration.workerFactory
        val expected =
            mapOf(
                AutoRemoveDeletedNotesWorker::class.java.name to
                    AutoRemoveDeletedNotesWorker::class.java,
                AutoBackupWorker::class.java.name to AutoBackupWorker::class.java,
                CleanupMissingAttachmentsWorker::class.java.name to
                    CleanupMissingAttachmentsWorker::class.java,
                SyncWorker::class.java.name to SyncWorker::class.java,
                // The reading of the text of the pages (archive/document-scanning, sous-étape 12)
                PageTextWorker::class.java.name to PageTextWorker::class.java,
                "$LEGACY.utils.AutoRemoveDeletedNotesWorker" to
                    AutoRemoveDeletedNotesWorker::class.java,
                "$LEGACY.utils.backup.AutoBackupWorker" to AutoBackupWorker::class.java,
                "$LEGACY.utils.backup.CleanupMissingAttachmentsWorker" to
                    CleanupMissingAttachmentsWorker::class.java,
            )
        val failures = expected.mapNotNull { (className, workerClass) ->
            val worker: ListenableWorker? =
                try {
                    factory.createWorkerWithDefaultFallback(context, className, parameters())
                } catch (e: Throwable) {
                    null
                }
            if (workerClass.isInstance(worker)) null else "$className -> ${worker?.javaClass?.name}"
        }
        assertEquals("Workers WorkManager can't create", emptyList<String>(), failures)
    }

    /**
     * Starts the app again as Android does (`ActivityThread.handleBindApplication`): the provider
     * of androidx.startup of the manifest, which runs the initializers its meta-data lists, then
     * `Application.onCreate`. WorkManager and Koin, already set up by Robolectric's start, are
     * forgotten first.
     */
    private fun startAsOnAPhone() {
        stopKoin()
        WorkManagerImpl::class.java.getDeclaredField("sDelegatedInstance").apply {
            isAccessible = true
            set(null, null)
        }
        WorkManagerImpl::class.java.getDeclaredField("sDefaultInstance").apply {
            isAccessible = true
            set(null, null)
        }
        val info =
            context.packageManager.getProviderInfo(
                ComponentName(context, InitializationProvider::class.java),
                PackageManager.GET_META_DATA,
            )
        Robolectric.buildContentProvider(InitializationProvider::class.java).create(info)
        (context as NotesApplication).onCreate()
    }

    private fun parameters(): WorkerParameters = mockk(relaxed = true)

    private companion object {
        const val LEGACY = "com.philkes.notallyx"
        const val WORK_MANAGER_INITIALIZER = "androidx.work.WorkManagerInitializer"
    }
}
