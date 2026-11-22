package com.klaver.notes.data.document.ocr

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkManager
import androidx.work.WorkerParameters

/**
 * Reads the text of the pages while the app is not on screen (D25: a page worked again on the
 * computer and received by the periodic synchronisation, the pages of a scan left before they were
 * read), without any notification nor service: a usual job of WorkManager, created by Koin
 * (`workerModule`), that waits until [PageTextReader] read everything, at most [TIMEOUT_MILLIS]
 * (under the ten minutes a job has). What is left then is read by the job once more.
 */
class PageTextWorker(
    context: Context,
    params: WorkerParameters,
    private val reader: PageTextReader,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result =
        if (reader.readAll(TIMEOUT_MILLIS)) Result.success() else Result.retry()

    companion object {
        /** The name of the job (a new name: not one of NotallyX). */
        const val WORK = "com.klaver.notes.PageText"

        private const val TIMEOUT_MILLIS = 9L * 60 * 1000

        /** Has the job run, unless it is queued or running already. */
        fun enqueue(context: Context) {
            val request =
                OneTimeWorkRequest.Builder(PageTextWorker::class.java)
                    // Reading pages is long: not when the battery is low
                    .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
                    .build()
            try {
                WorkManager.getInstance(context)
                    .enqueueUniqueWork(WORK, ExistingWorkPolicy.KEEP, request)
            } catch (_: IllegalStateException) {
                // Not initialised (the screen shown after a crash, some tests)
            }
        }
    }
}
