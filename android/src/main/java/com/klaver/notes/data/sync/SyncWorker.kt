package com.klaver.notes.data.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * Synchronises with the paired devices while the app is not on screen, without any notification:
 * every 15 minutes on Wi-Fi, and once as soon as the Wi-Fi is there when the app was left with
 * something to send ([SyncManager]). The widgets follow what is received.
 *
 * It always succeeds: a device that is not there is tried again by the next periodic job.
 */
class SyncWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params), KoinComponent {

    // Taken from Koin here, not given to the constructor: it has no definition in workerModule, so
    // the factory of Koin hands it to the default one, which only knows this constructor
    private val manager: SyncManager by inject()

    override suspend fun doWork(): Result {
        manager.syncOnce(TIMEOUT_MILLIS)
        return Result.success()
    }

    private companion object {
        /** Under the ten minutes a job has, with room for a long file to end its piece. */
        const val TIMEOUT_MILLIS = 8L * 60 * 1000
    }
}
