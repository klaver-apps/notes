package com.klaver.notes.utils

import android.content.Context
import android.content.ContextWrapper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.ListenableWorker
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.document.ocr.PageTextWorker
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.sync.SyncWorker
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.test.createBaseNote
import com.klaver.notes.utils.backup.AutoBackupWorker
import com.klaver.notes.utils.backup.CleanupMissingAttachmentsWorker
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The workers of the app are created by WorkManager as the app really starts on the phone (content
 * providers of the manifest, then `NotesApplication.onCreate`): with the factory of Koin, which
 * knows [AutoRemoveDeletedNotesWorker] (three parameters) and the class names NotallyX stored for
 * the works enqueued before the package was renamed. Sous-étape 16b; the same check without a
 * phone: `WorkerFactoryTest` (Robolectric).
 */
@RunWith(AndroidJUnit4::class)
class WorkersCreatedByWorkManagerTest {

    private val context: Context =
        InstrumentationRegistry.getInstrumentation().targetContext.applicationContext

    @Test
    fun everyWorkerIsCreatedUnderItsCurrentAndLegacyNames() {
        val factory = WorkManager.getInstance(context).configuration.workerFactory
        val parameters = workerParameters()
        val expected =
            mapOf(
                AutoRemoveDeletedNotesWorker::class.java.name to
                    AutoRemoveDeletedNotesWorker::class.java,
                AutoBackupWorker::class.java.name to AutoBackupWorker::class.java,
                CleanupMissingAttachmentsWorker::class.java.name to
                    CleanupMissingAttachmentsWorker::class.java,
                SyncWorker::class.java.name to SyncWorker::class.java,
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
                    factory.createWorkerWithDefaultFallback(context, className, parameters)
                } catch (e: Throwable) {
                    null
                }
            if (workerClass.isInstance(worker)) null else "$className -> ${worker?.javaClass?.name}"
        }
        assertEquals("Workers WorkManager can't create", emptyList<String>(), failures)
    }

    /**
     * The job of WorkManager empties the trash of the notes deleted for longer than the setting.
     */
    @Test
    fun trashIsEmptiedByTheWorkerOfWorkManager() {
        val app = context as ContextWrapper
        val preferences = NotesPreferences.getInstance(app)
        preferences.autoRemoveDeletedNotesAfterDays.save(1)
        val database = NotesDatabase.getDatabase(app).value!!
        val now = System.currentTimeMillis()
        val (old, recent, kept) =
            runBlocking {
                val dao = database.getBaseNoteDao()
                Triple(
                    dao.insert(
                        createBaseNote(
                            title = "Old",
                            folder = Folder.DELETED,
                            modifiedTimestamp = now - 3 * DAY,
                        )
                    ),
                    dao.insert(
                        createBaseNote(
                            title = "Recent",
                            folder = Folder.DELETED,
                            modifiedTimestamp = now - DAY / 2,
                        )
                    ),
                    dao.insert(createBaseNote(title = "Kept", modifiedTimestamp = now - 3 * DAY)),
                )
            }

        val request = OneTimeWorkRequest.Builder(AutoRemoveDeletedNotesWorker::class.java).build()
        val workManager = WorkManager.getInstance(context)
        workManager.enqueue(request).result.get(10, TimeUnit.SECONDS)
        val state = waitUntilFinished(workManager, request)

        assertEquals(WorkInfo.State.SUCCEEDED, state)
        val left = runBlocking { database.getBaseNoteDao().getAll().map { it.id }.toSet() }
        assertEquals(
            "Notes left (old: $old, recent: $recent, kept: $kept)",
            listOf(false, true, true),
            listOf(old in left, recent in left, kept in left),
        )
    }

    private fun waitUntilFinished(workManager: WorkManager, request: OneTimeWorkRequest) = run {
        val end = System.currentTimeMillis() + 30_000
        var state: WorkInfo.State?
        do {
            state = workManager.getWorkInfoById(request.id).get()?.state
            if (state?.isFinished == true) break
            Thread.sleep(200)
        } while (System.currentTimeMillis() < end)
        state
    }

    /** Real parameters of a worker, as WorkManager gives them (caught from the test builder). */
    private fun workerParameters(): WorkerParameters {
        var parameters: WorkerParameters? = null
        TestListenableWorkerBuilder.from(context, SyncWorker::class.java)
            .setWorkerFactory(
                object : WorkerFactory() {
                    override fun createWorker(
                        appContext: Context,
                        workerClassName: String,
                        workerParameters: WorkerParameters,
                    ): ListenableWorker? {
                        parameters = workerParameters
                        return null
                    }
                }
            )
            .build()
        return requireNotNull(parameters)
    }

    private companion object {
        const val LEGACY = "com.philkes.notallyx"
        const val DAY = 24 * 60 * 60 * 1000L
    }
}
