package com.klaver.notes.presentation.activity

import android.app.Activity
import android.app.KeyguardManager
import android.content.Intent
import android.database.sqlite.SQLiteBlobTooBigException
import android.os.Bundle
import android.view.View.INVISIBLE
import android.view.View.VISIBLE
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.viewbinding.ViewBinding
import com.klaver.commons.activities.BaseSimpleActivity
import com.klaver.notes.NotesApplication
import com.klaver.notes.R
import com.klaver.notes.presentation.setupProgressDialog
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.presentation.viewmodel.progress.MigrationProgress
import com.klaver.notes.utils.log
import com.klaver.notes.utils.secondsBetween
import com.klaver.notes.utils.security.AuthenticatorProvider
import com.klaver.notes.utils.security.HiddenNotes
import com.klaver.notes.utils.splitOversizedNotes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.koin.android.ext.android.inject

/**
 * Base of the screens of Notes: the foundation of Commons ([BaseSimpleActivity]: Ardoise overlays
 * for contrast and accent, recreation when one of them changes, edge-to-edge, Ctrl+F, permissions),
 * plus the biometric lock of Notes, the only one able to protect the key of the encrypted database.
 * `AppLockActivity` of Commons stays inactive.
 */
abstract class LockedActivity<T : ViewBinding> : BaseSimpleActivity() {

    init {
        // Transition: the theme comes from the manifest (AppTheme of Notes), Commons only adds its
        // overlays to it
        useDynamicTheme = false
    }

    private lateinit var notesApplication: NotesApplication
    private lateinit var biometricAuthenticationActivityResultLauncher:
        ActivityResultLauncher<Intent>

    val migrationProgress: StateFlow<MigrationProgress?>
        field = MutableStateFlow<MigrationProgress?>(null)

    protected fun setMigrationProgress(progress: MigrationProgress?) {
        migrationProgress.value = progress
    }

    internal lateinit var binding: T
    internal val preferences: NotesPreferences by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setupGlobalExceptionHandler()
        initViewModel()
        notesApplication = (application as NotesApplication)
        biometricAuthenticationActivityResultLauncher =
            registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                if (result.resultCode == Activity.RESULT_OK) {
                    unlock()
                } else {
                    finish()
                }
            }
    }

    open fun initViewModel() {}

    private fun setupGlobalExceptionHandler() {
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            if (
                throwable is SQLiteBlobTooBigException ||
                    throwable.cause is SQLiteBlobTooBigException
            ) {
                lifecycleScope.launch {
                    EXCEPTION_HANDLER_MUTEX.withLock {
                        val time = System.currentTimeMillis()
                        if (!isExceptionAlreadyBeingHandled(time)) {
                            EXCEPTION_HANDLER_MUTEX_LAST_TIMESTAMP = time
                            migrationProgress.setupProgressDialog(this@LockedActivity)
                            setMigrationProgress(
                                MigrationProgress(
                                    R.string.migration_splitting_notes,
                                    indeterminate = true,
                                )
                            )
                            log(
                                TAG,
                                msg =
                                    "SQLiteBlobTooBigException occurred, trying to fix broken notes...",
                            )
                            withContext(Dispatchers.IO) { application.splitOversizedNotes() }
                            setMigrationProgress(
                                MigrationProgress(R.string.migrating_data, inProgress = false)
                            )
                        }
                    }
                }
            } else {
                previousHandler?.uncaughtException(thread, throwable)
            }
        }
    }

    private fun isExceptionAlreadyBeingHandled(time: Long): Boolean =
        EXCEPTION_HANDLER_MUTEX_LAST_TIMESTAMP?.let { it.secondsBetween(time) < 20 } ?: false

    override fun onResume() {
        if (preferences.isLockEnabled) {
            if (hasToAuthenticateWithBiometric()) {
                hide()
                showLockScreen()
            } else {
                show()
            }
        }
        super.onResume()
        checkHiddenNotesLock()
    }

    /**
     * Whether this screen displays hidden notes: they are shown once unlocked, see [HiddenNotes].
     */
    protected open fun showsHiddenNotes(): Boolean = false

    /** Title of the prompt that unlocks the hidden notes of this screen. */
    protected open val hiddenNotesPromptTitle: Int = R.string.unlock_hidden_notes

    /** The user did not unlock the hidden notes displayed by this screen: it is closed. */
    protected open fun onHiddenNotesNotUnlocked() {
        finish()
    }

    /**
     * The hidden notes of this screen are hidden, the prompt of the system asks for the screen lock
     * of the phone: the user may close the app instead of unlocking them, what they changed must be
     * saved now.
     */
    protected open fun onHiddenNotesLocked() {}

    /** Set while the prompt of the hidden notes is displayed, it is asked once. */
    private var isHiddenNotesPromptShown = false

    /**
     * The hidden notes displayed by this screen ([showsHiddenNotes]) are hidden as long as they are
     * locked, the prompt of the system asks for the screen lock of the phone. Called when the
     * screen is resumed, and when it starts displaying hidden notes.
     */
    protected fun checkHiddenNotesLock() {
        if (!showsHiddenNotes() || !HiddenNotes.locked.value) return
        hide()
        onHiddenNotesLocked()
        // The lock of the app asks first, its unlock opens the hidden notes too, see unlock()
        if (preferences.isLockEnabled && hasToAuthenticateWithBiometric()) return
        if (isHiddenNotesPromptShown) return
        isHiddenNotesPromptShown = true
        HiddenNotes.unlock(
            this,
            hiddenNotesPromptTitle,
            onUnlocked = {
                isHiddenNotesPromptShown = false
                show()
            },
            onCancelled = {
                isHiddenNotesPromptShown = false
                onHiddenNotesNotUnlocked()
            },
        )
    }

    override fun onPause() {
        super.onPause()
        if (preferences.isLockEnabled && notesApplication.locked.value) {
            hide()
        }
    }

    open fun showLockScreen() {
        AuthenticatorProvider.instance.authenticate(
            this,
            preferences.iv.value,
            isForDecrypt = true,
            onSuccess = { unlock() },
            onError = { finish() },
        )
    }

    private fun unlock() {
        notesApplication.locked.value = false
        // The same screen lock of the phone: the hidden notes of this screen are not asked again
        if (showsHiddenNotes()) HiddenNotes.onAuthenticated()
        show()
    }

    protected fun show() {
        binding.root.visibility = VISIBLE
    }

    protected fun hide() {
        binding.root.visibility = INVISIBLE
    }

    private fun hasToAuthenticateWithBiometric(): Boolean {
        return ContextCompat.getSystemService(this, KeyguardManager::class.java)?.let {
            (it.isDeviceLocked || notesApplication.locked.value)
        } ?: false
    }

    companion object {
        private const val TAG = "LockedActivity"
        private val EXCEPTION_HANDLER_MUTEX = Mutex()
        private var EXCEPTION_HANDLER_MUTEX_LAST_TIMESTAMP: Long? = null
    }
}
