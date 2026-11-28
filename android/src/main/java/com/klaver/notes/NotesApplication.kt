package com.klaver.notes

import android.app.Activity
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkInfo
import androidx.work.WorkManager
import cat.ereza.customactivityoncrash.config.CaocConfig
import com.klaver.commons.KlaverApp
import com.klaver.commons.credits.CreditsInfo
import com.klaver.commons.credits.CreditsProvider
import com.klaver.notes.NotesApplication.Companion.AUTO_REMOVE_DELETED_NOTES
import com.klaver.notes.NotesApplication.Companion.TAG
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.document.PageTexts
import com.klaver.notes.data.document.ocr.PageTextReader
import com.klaver.notes.data.sync.AttachmentHashes
import com.klaver.notes.data.sync.SyncManager
import com.klaver.notes.data.sync.tellForgottenBy
import com.klaver.notes.di.appModules
import com.klaver.notes.presentation.activity.main.fragment.settings.notesCredits
import com.klaver.notes.presentation.activity.note.EditTextPlainActivity
import com.klaver.notes.presentation.setEnabledSecureFlag
import com.klaver.notes.presentation.viewmodel.preference.BiometricLock
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences.Companion.EMPTY_PATH
import com.klaver.notes.presentation.viewmodel.preference.withPrevious
import com.klaver.notes.presentation.widget.WidgetProvider
import com.klaver.notes.utils.AutoRemoveDeletedNotesWorker
import com.klaver.notes.utils.PidCrashDataCollector
import com.klaver.notes.utils.PinnedNotificationManager
import com.klaver.notes.utils.backup.AUTO_BACKUP_WORK_NAME
import com.klaver.notes.utils.backup.autoBackupOnSave
import com.klaver.notes.utils.backup.autoBackupOnSaveFileExists
import com.klaver.notes.utils.backup.cancelAutoBackup
import com.klaver.notes.utils.backup.containsNonCancelled
import com.klaver.notes.utils.backup.createBackup
import com.klaver.notes.utils.backup.isEqualTo
import com.klaver.notes.utils.backup.modifiedNoteBackupExists
import com.klaver.notes.utils.backup.scheduleAutoBackup
import com.klaver.notes.utils.backup.updateAutoBackup
import com.klaver.notes.utils.deleteOrphanTemporaryFiles
import com.klaver.notes.utils.log
import com.klaver.notes.utils.security.HiddenNotes
import com.klaver.notes.utils.security.UnlockReceiver
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.androidx.workmanager.koin.workManagerFactory
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.core.logger.Level

class NotesApplication : KlaverApp(), Application.ActivityLifecycleCallbacks, CreditsProvider {

    private val applicationScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private lateinit var preferences: NotesPreferences
    private var unlockReceiver: UnlockReceiver? = null

    val locked = MutableStateFlow(true)

    /** Screens of the app started: none, the app is in the background (hidden notes locked). */
    private var startedActivities = 0

    /** The synchronisation with the paired devices, in the process of the app only. */
    private var syncManager: SyncManager? = null

    /** The reading of the text of the pages of the documents, in the process of the app only. */
    private var pageTextReader: PageTextReader? = null

    /** The screen "Credits and licenses" of Commons (Settings, sous-étape 20b). */
    override fun credits(context: Context): CreditsInfo = notesCredits(context)

    override fun onCreate() {
        super.onCreate()
        if (GlobalContext.getOrNull() == null) {
            startKoin {
                androidLogger(Level.DEBUG)
                androidContext(this@NotesApplication)
                workManagerFactory()
                modules(appModules)
            }
        }
        CaocConfig.Builder.create().customCrashDataCollector(PidCrashDataCollector()).apply()
        registerActivityLifecycleCallbacks(this)
        preferences = NotesPreferences.getInstance(this)
        lastNightMode = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        if (isTestRunner()) return
        restorePinnedNotifications()
        // The texts typed in a file that no editor will read again (privacy)
        EditTextPlainActivity.deleteOrphanDrafts(this)
        // The copies of files left by imports and exports cut short. Only in the process of the
        // app (not in the one of the crash screen), the one whose operations use them
        if (getProcessName() == packageName) {
            applicationScope.launch(Dispatchers.IO) {
                try {
                    deleteOrphanTemporaryFiles()
                } catch (e: Exception) {
                    Log.w(TAG, "Deleting the temporary files left failed", e)
                }
                // The fingerprints of the attachments that have none yet (the attachments of
                // before the synchronisation between devices, those added since the last start)
                try {
                    AttachmentHashes.refresh(this@NotesApplication)
                } catch (e: Exception) {
                    Log.w(TAG, "Computing the fingerprints of the attachments failed", e)
                }
                // The text of the pages of the documents the search doesn't know yet (files of
                // texts put in place while the app was stopped), without those of pages deleted
                try {
                    PageTexts.refresh(this@NotesApplication)
                } catch (e: Exception) {
                    Log.w(TAG, "Indexing the text of the pages failed", e)
                }
            }
            // The synchronisation between devices follows the app: live while it is on screen,
            // by jobs without notification otherwise
            val manager = GlobalContext.get().get<SyncManager>().also { it.start() }
            syncManager = manager
            // The text of the pages of the documents is read as they change, in the background
            // of the app, by a job without notification when it is not on screen (D25)
            pageTextReader = GlobalContext.get().get<PageTextReader>().also { it.start() }
            // A paired device has forgotten this phone: said on whatever screen is shown, or on
            // the first one shown next (onActivityStarted) when Notes is not on screen
            applicationScope.launch {
                manager.forgottenBy.collect { if (startedActivities > 0) tellForgottenBy(manager) }
            }
        }

        applicationScope.launch {
            preferences.backupsFolder.flow.withPrevious().collect {
                (backupFolderBefore, backupFolder) ->
                checkUpdatePeriodicBackup(
                    backupFolderBefore,
                    backupFolder,
                    preferences.periodicBackups.value.periodInDays.toLong(),
                    execute = true,
                )
                checkUpdateAutoBackupOnSave(backupFolderBefore, backupFolder)
            }
        }

        applicationScope.launch {
            preferences.periodicBackups.flow.collect { value ->
                val backupFolder = preferences.backupsFolder.value
                checkUpdatePeriodicBackup(backupFolder, backupFolder, value.periodInDays.toLong())
            }
        }

        applicationScope.launch {
            preferences.autoRemoveDeletedNotesAfterDays.flow.collect { value ->
                checkUpdateAutoRemoveOldDeletedNotes(value)
            }
        }

        val filter = IntentFilter().apply { addAction(Intent.ACTION_SCREEN_OFF) }
        // The hidden notes are locked again when the screen turns off, lock of the app or not
        registerReceiver(
            object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent) {
                    if (intent.action == Intent.ACTION_SCREEN_OFF) HiddenNotes.lock()
                }
            },
            filter,
            RECEIVER_NOT_EXPORTED,
        )
        applicationScope.launch {
            preferences.biometricLock.flow.collect { biometricLock ->
                if (biometricLock == BiometricLock.ENABLED) {
                    if (unlockReceiver == null) {
                        unlockReceiver = UnlockReceiver(this@NotesApplication)
                        registerReceiver(unlockReceiver, filter, RECEIVER_NOT_EXPORTED)
                    }
                } else {
                    unlockReceiver?.let { unregisterReceiver(it) }
                    unlockReceiver = null
                    if (locked.value) {
                        locked.value = false
                    }
                }
            }
        }

        applicationScope.launch {
            locked.collect { isLocked ->
                WidgetProvider.updateWidgets(
                    this@NotesApplication,
                    locked = preferences.isLockEnabled && isLocked,
                )
            }
        }

        applicationScope.launch {
            preferences.backupPassword.flow.withPrevious().collect {
                (previousBackupPassword, backupPassword) ->
                if (preferences.backupOnSave.value) {
                    val backupPath = preferences.backupsFolder.value
                    if (backupPath != EMPTY_PATH) {
                        if (
                            !modifiedNoteBackupExists(backupPath) ||
                                (previousBackupPassword != null &&
                                    previousBackupPassword != backupPassword)
                        ) {
                            runOnIODispatcher {
                                autoBackupOnSave(
                                    backupPath,
                                    savedNote = null,
                                    password = backupPassword,
                                    previousPassword = previousBackupPassword ?: backupPassword,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private var lastNightMode: Int? = null

    /**
     * Thème choisi dans Réglages › Apparence (Commons) : le changement de mode clair / sombre
     * arrive ici, les widgets sont redessinés avec le nouveau mode.
     */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val nightMode = newConfig.uiMode and Configuration.UI_MODE_NIGHT_MASK
        if (lastNightMode != null && lastNightMode != nightMode && !isTestRunner()) {
            WidgetProvider.updateWidgets(this, locked = preferences.isLockEnabled && locked.value)
        }
        lastNightMode = nightMode
    }

    private fun folderChanged(folderBefore: String?, folderAfter: String): Boolean {
        if (folderBefore == null || folderAfter == EMPTY_PATH) {
            return false
        }
        return folderBefore != folderAfter
    }

    internal fun restorePinnedNotifications() {
        val database =
            try {
                NotesDatabase.getDatabase(this@NotesApplication)
            } catch (e: Exception) {
                log(
                    TAG,
                    "Could not restore pinned notifications since failed to get database",
                    throwable = e,
                )
                return
            }
        runOnIODispatcher {
            val allPinnedToStatusNotes =
                try {
                    database.value!!.getBaseNoteDao().getAllPinnedToStatusNotes()
                } catch (e: Exception) {
                    log(TAG, "Could not restore pinned notifications", throwable = e)
                    return@runOnIODispatcher
                }
            allPinnedToStatusNotes.forEach { note ->
                if (note.isPinnedToStatus) {
                    PinnedNotificationManager.notify(this@NotesApplication, note)
                }
            }
            Log.d(TAG, "Restored ${allPinnedToStatusNotes.size} pinned notifications")
        }
    }

    private fun checkUpdatePeriodicBackup(
        backupFolderBefore: String?,
        backupFolder: String,
        periodInDays: Long,
        execute: Boolean = false,
    ) {
        val workManager = getWorkManagerSafe() ?: return
        applicationScope.launch {
            val workInfos = workManager.getWorkInfosForUniqueWorkFlow(AUTO_BACKUP_WORK_NAME).first()
            if (backupFolder == EMPTY_PATH || periodInDays < 1) {
                if (workInfos?.containsNonCancelled() == true) {
                    workManager.cancelAutoBackup()
                }
            } else if (
                workInfos.isNullOrEmpty() ||
                    workInfos.all { it.state == WorkInfo.State.CANCELLED } ||
                    folderChanged(backupFolderBefore, backupFolder)
            ) {
                workManager.scheduleAutoBackup(this@NotesApplication, periodInDays)
                if (execute) {
                    runOnIODispatcher { createBackup() }
                }
            } else if (
                workInfos.first().periodicityInfo?.isEqualTo(periodInDays, TimeUnit.DAYS) == false
            ) {
                workManager.updateAutoBackup(workInfos, periodInDays)
                if (execute) {
                    runOnIODispatcher { createBackup() }
                }
            }
        }
    }

    private fun checkUpdateAutoBackupOnSave(backupFolderBefore: String?, backupFolder: String) {
        if (!preferences.backupOnSave.value || backupFolder == EMPTY_PATH) {
            return
        }
        val initialBackupMissing =
            backupFolderBefore == null && !autoBackupOnSaveFileExists(backupFolder)
        if (initialBackupMissing || folderChanged(backupFolderBefore, backupFolder)) {
            runOnIODispatcher {
                autoBackupOnSave(backupFolder, preferences.backupPassword.value, null)
            }
        }
    }

    private fun checkUpdateAutoRemoveOldDeletedNotes(days: Int) {
        val workManager = getWorkManagerSafe() ?: return
        if (days > 0) {
            workManager.scheduleAutoRemoveOldDeletedNotes(this)
        } else {
            workManager.cancelAutoRemoveOldDeletedNotes()
        }
    }

    private fun getWorkManagerSafe(): WorkManager? {
        return try {
            WorkManager.getInstance(this)
        } catch (e: Exception) {
            // TODO: Happens when ErrorActivity is launched
            null
        }
    }

    private fun <T> runOnIODispatcher(block: suspend CoroutineScope.() -> T) {
        MainScope().launch { withContext(Dispatchers.IO, block) }
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
        activity.setEnabledSecureFlag(preferences.secureFlag.value)
    }

    override fun onActivityStarted(activity: Activity) {
        if (startedActivities++ == 0) {
            syncManager?.onForeground()
            pageTextReader?.onForeground()
        }
        syncManager?.let { tellForgottenBy(it) }
    }

    override fun onActivityResumed(activity: Activity) {}

    override fun onActivityPaused(activity: Activity) {}

    override fun onActivityStopped(activity: Activity) {
        startedActivities = (startedActivities - 1).coerceAtLeast(0)
        // A screen recreated (rotation, theme) is started again at once
        if (startedActivities == 0 && !activity.isChangingConfigurations) {
            HiddenNotes.onAppInBackground()
            syncManager?.onBackground()
            pageTextReader?.onBackground()
        }
    }

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}

    override fun onActivityDestroyed(activity: Activity) {}

    companion object {
        const val TAG = "NotesApplication"
        const val AUTO_REMOVE_DELETED_NOTES = "com.philkes.notallyx.AutoRemoveDeletedNotes"

        fun isTestRunner(): Boolean {
            return Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
        }
    }
}

fun WorkManager.scheduleAutoRemoveOldDeletedNotes(context: ContextWrapper) {
    Log.d(TAG, "Scheduling auto removal of old deleted notes")
    val request =
        PeriodicWorkRequest.Builder(AutoRemoveDeletedNotesWorker::class.java, 1, TimeUnit.DAYS)
            .build()
    try {
        enqueueUniquePeriodicWork(
            AUTO_REMOVE_DELETED_NOTES,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    } catch (e: IllegalStateException) {
        // only happens in Unit-Tests
        context.log(TAG, "Scheduling auto removal of old deleted notes failed", throwable = e)
    }
}

fun WorkManager.cancelAutoRemoveOldDeletedNotes() {
    Log.d(TAG, "Cancelling auto removal of old deleted notes")
    cancelUniqueWork(AUTO_REMOVE_DELETED_NOTES)
}
