package com.klaver.notes.utils.security

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.biometric.BiometricManager
import androidx.fragment.app.FragmentActivity
import com.klaver.commons.R as CommonsR
import com.klaver.notes.R
import com.klaver.notes.presentation.alertDialogBuilder
import com.klaver.notes.presentation.setCancelButton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Lock of the hidden notes ([com.klaver.notes.data.model.BaseNote.hidden]): they are only displayed
 * once the user is authenticated with the screen lock of the phone, as the phone asks for it
 * (biometrics, or its PIN, pattern or password when it has no biometrics). No encryption: the
 * hidden notes are in the database with the others.
 *
 * Unlocked while the hidden notes are displayed (their screens, the notes opened from them), locked
 * again when leaving them, when the app goes to the background and when the screen turns off.
 */
object HiddenNotes {

    /** Argument (screen, page, search) or extra (new note) of the hidden notes. */
    const val EXTRA_HIDDEN = "notes.intent.extra.HIDDEN"

    val locked: StateFlow<Boolean>
        field = MutableStateFlow(true)

    /**
     * Set while the prompt of the system is displayed: asking for the PIN, it can stop the screens
     * of the app, which is then not in the background.
     */
    private var authenticating = false

    fun lock() {
        locked.value = true
    }

    /** No screen of the app is displayed anymore, except during the prompt of the system. */
    fun onAppInBackground() {
        if (!authenticating) lock()
    }

    /**
     * The user has just been authenticated with the screen lock of the phone (lock of the app) on a
     * screen of the hidden notes: they are not asked again.
     */
    fun onAuthenticated() {
        locked.value = false
    }

    /** Whether the phone has a screen lock, without which the hidden notes can't be opened. */
    fun canAuthenticate(context: Context): Boolean =
        AuthenticatorProvider.instance.canAuthenticateWithBiometrics(context) ==
            BiometricManager.BIOMETRIC_SUCCESS

    /**
     * Unlocks the hidden notes: the prompt of the system asks for the screen lock of the phone
     * ([titleResId]), then [onUnlocked]. [onCancelled] if the user doesn't authenticate, or if the
     * phone has no screen lock (a dialog says how to set one). Already unlocked: [onUnlocked] at
     * once.
     */
    fun unlock(
        activity: FragmentActivity,
        titleResId: Int,
        onUnlocked: () -> Unit,
        onCancelled: () -> Unit = {},
    ) {
        if (!locked.value) {
            onUnlocked()
            return
        }
        if (!canAuthenticate(activity)) {
            activity.showScreenLockRequiredDialog(onCancelled)
            return
        }
        authenticating = true
        AuthenticatorProvider.instance.authenticateUser(
            activity,
            titleResId,
            onSuccess = {
                authenticating = false
                locked.value = false
                onUnlocked()
            },
            onCancel = {
                authenticating = false
                onCancelled()
            },
        )
    }

    /**
     * Before notes are hidden: [onAllowed] if the phone has a screen lock, else a dialog says how
     * to set one (a hidden note could not be opened again).
     */
    fun checkCanHide(activity: FragmentActivity, onAllowed: () -> Unit) {
        if (canAuthenticate(activity)) onAllowed() else activity.showScreenLockRequiredDialog {}
    }

    /** The phone has no screen lock: a link opens the settings where one is set. */
    private fun FragmentActivity.showScreenLockRequiredDialog(onDismissed: () -> Unit) {
        alertDialogBuilder()
            .setTitle(R.string.screen_lock_required_title)
            .setMessage(R.string.screen_lock_required_message)
            .setPositiveButton(CommonsR.string.open_settings) { _, _ ->
                startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
            }
            .setCancelButton()
            .setOnDismissListener { onDismissed() }
            .show()
    }
}
